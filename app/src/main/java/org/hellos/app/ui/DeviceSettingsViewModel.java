// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.ui;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import org.hellos.app.avr.Channel;
import org.hellos.app.avr.SpeakerControl;
import org.hellos.app.avr.SpeakerControls;
import org.hellos.app.avr.SpeakerSetup;
import org.hellos.app.heos.OneShot;

import java.io.IOException;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * State of the device settings screen: which {@link SpeakerControl} the selected device has, and
 * its speakers. All calls to the device run one after another on an own thread; public methods
 * are called on the main thread.
 */
public final class DeviceSettingsViewModel extends ViewModel {

    private static final String TAG = "DeviceSettings";

    enum Status { LOADING, READY, UNSUPPORTED, FAILED }

    /**
     * @param status  what the screen shows
     * @param setup   the speakers; only for {@link Status#READY}
     * @param pending number of changes not answered by the device yet
     * @param error   why loading failed; only for {@link Status#FAILED}
     */
    record State(Status status, @Nullable SpeakerSetup setup, int pending, @Nullable String error) {

        static final State LOADING = new State(Status.LOADING, null, 0, null);

        State withSetup(SpeakerSetup value, int pendingValue) {
            return new State(Status.READY, value, pendingValue, null);
        }

        State withPending(int value) {
            return new State(status, setup, value, error);
        }
    }

    /** A change of one speaker, run on the device thread. */
    private interface Change {
        SpeakerSetup apply(SpeakerControl control) throws IOException;
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "hellos-app-settings");
        thread.setDaemon(true);
        return thread;
    });
    private final MutableLiveData<State> state = new MutableLiveData<>(State.LOADING);
    private final MutableLiveData<OneShot<String>> errors = new MutableLiveData<>();

    /** Only used on {@link #io}: the control of the current device, {@code null} if it has none. */
    @Nullable
    private SpeakerControl control;

    /** The device shown, main thread. */
    @Nullable
    private String host;
    /** Incremented when the device changes, so answers about the old one are dropped. */
    private int generation;
    private int pending;

    LiveData<State> state() {
        return state;
    }

    /** Errors of single changes, shown once. */
    LiveData<OneShot<String>> errors() {
        return errors;
    }

    /** Shows the settings of a device; does nothing if it is already shown. */
    void load(@Nullable String newHost) {
        if (Objects.equals(host, newHost) && state.getValue() != null
                && state.getValue().status() != Status.FAILED) {
            return;
        }
        host = newHost;
        int gen = ++generation;
        pending = 0;
        state.setValue(newHost == null ? new State(Status.UNSUPPORTED, null, 0, null) : State.LOADING);
        io.execute(() -> {
            silence();
            control = null;
            if (newHost == null) {
                return;
            }
            State result;
            try {
                Optional<SpeakerControl> found = SpeakerControls.detect(newHost);
                if (found.isPresent()) {
                    control = found.get();
                    result = new State(Status.READY, control.read(), 0, null);
                } else {
                    result = new State(Status.UNSUPPORTED, null, 0, null);
                }
            } catch (IOException | RuntimeException e) {
                Log.d(TAG, "No speaker settings from " + newHost + ": " + e);
                result = new State(Status.FAILED, null, 0, message(e));
            }
            State value = result;
            main.post(() -> {
                if (gen == generation) {
                    state.setValue(value);
                }
            });
        });
    }

    /** Loads the current device again, e.g. after an error. */
    void reload() {
        String current = host;
        host = null;
        load(current);
    }

    void setLevel(Channel channel, double levelDb) {
        run(control -> control.setLevel(channel, levelDb));
    }

    void setDistance(Channel channel, double distance) {
        run(control -> control.setDistance(channel, distance));
    }

    /** Plays the test tone on this speaker, or stops it if it already plays there. */
    void toggleTestTone(Channel channel) {
        SpeakerSetup setup = currentSetup();
        boolean playing = setup != null && setup.testToneChannel().filter(c -> c == channel).isPresent();
        run(control -> control.setTestTone(playing ? null : channel));
    }

    /** Stops the test tone, e.g. when the screen is left. */
    void stopTestTone() {
        SpeakerSetup setup = currentSetup();
        if (setup != null && setup.testToneChannel().isPresent()) {
            run(control -> control.setTestTone(null));
        }
    }

    @Nullable
    private SpeakerSetup currentSetup() {
        State current = state.getValue();
        return current == null ? null : current.setup();
    }

    private void run(Change change) {
        State current = state.getValue();
        if (current == null || current.status() != Status.READY) {
            return;
        }
        int gen = generation;
        pending++;
        state.setValue(current.withPending(pending));
        io.execute(() -> {
            SpeakerControl target = control;
            SpeakerSetup after = null;
            String error = null;
            if (target != null) {
                try {
                    after = change.apply(target);
                } catch (IOException | RuntimeException e) {
                    Log.w(TAG, "Changing the speaker settings of " + target.host() + " failed", e);
                    error = message(e);
                }
            }
            SpeakerSetup result = after;
            String failure = error;
            main.post(() -> {
                if (gen != generation) {
                    return;
                }
                pending = Math.max(0, pending - 1);
                State now = Objects.requireNonNull(state.getValue());
                state.setValue(result != null ? now.withSetup(result, pending) : now.withPending(pending));
                if (failure != null) {
                    errors.setValue(new OneShot<>(failure));
                }
            });
        });
    }

    /** Only on {@link #io}: stops a test tone of the current control before it is replaced. */
    private void silence() {
        SpeakerControl old = control;
        if (old == null) {
            return;
        }
        try {
            if (old.read().testToneChannel().isPresent()) {
                old.setTestTone(null);
            }
        } catch (IOException | RuntimeException e) {
            Log.w(TAG, "Could not stop the test tone on " + old.host(), e);
        }
    }

    private static String message(Throwable error) {
        String text = error.getMessage();
        return text == null || text.isBlank() ? error.getClass().getSimpleName() : text;
    }

    @Override
    protected void onCleared() {
        generation++;
        // the screen is gone: no tone must keep playing
        io.execute(this::silence);
        io.shutdown();
    }
}
