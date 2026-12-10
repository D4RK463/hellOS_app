// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.ui;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import org.hellos.app.avr.AvrControls;
import org.hellos.app.avr.Channel;
import org.hellos.app.avr.DeviceControl;
import org.hellos.app.avr.DeviceSettings;
import org.hellos.app.avr.QuickSelectNaming;
import org.hellos.app.avr.SoundControl;
import org.hellos.app.avr.SoundSettings;
import org.hellos.app.avr.SpeakerControl;
import org.hellos.app.avr.SpeakerSetup;
import org.hellos.app.heos.OneShot;

import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * State of the device settings screen: which settings the selected device offers (sound,
 * speakers) and their values. All calls to the device run one after another on an own thread;
 * public methods are called on the main thread.
 */
public final class DeviceSettingsViewModel extends ViewModel {

    private static final String TAG = "DeviceSettings";

    enum Status { LOADING, READY, UNSUPPORTED, FAILED }

    /**
     * @param status   what the screen shows
     * @param sound    the sound settings; {@code null} if the device has none
     * @param speakers the speakers; {@code null} if the device has no speaker settings
     * @param canRenameQuickSelects true if the device can rename its quick selects
     * @param device   general device settings; {@code null} if the device has none
     * @param pending  number of changes not answered by the device yet
     * @param error    why loading failed; only for {@link Status#FAILED}
     */
    record State(Status status, @Nullable SoundSettings sound, @Nullable SpeakerSetup speakers,
                 boolean canRenameQuickSelects, @Nullable DeviceSettings device, int pending,
                 @Nullable String error) {

        static final State LOADING = new State(Status.LOADING, null, null, false, null, 0, null);
        static final State UNSUPPORTED = new State(Status.UNSUPPORTED, null, null, false, null, 0, null);

        State withSound(SoundSettings value) {
            return new State(status, value, speakers, canRenameQuickSelects, device, pending, error);
        }

        State withSpeakers(SpeakerSetup value) {
            return new State(status, sound, value, canRenameQuickSelects, device, pending, error);
        }

        State withDevice(DeviceSettings value) {
            return new State(status, sound, speakers, canRenameQuickSelects, value, pending, error);
        }

        State withPending(int value) {
            return new State(status, sound, speakers, canRenameQuickSelects, device, value, error);
        }
    }

    /** A change on the device thread; returns the new value of what it changed. */
    private interface Change<C, T> {
        T apply(C control) throws IOException;
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "hellos-app-settings");
        thread.setDaemon(true);
        return thread;
    });
    private final MutableLiveData<State> state = new MutableLiveData<>(State.LOADING);
    private final MutableLiveData<OneShot<String>> errors = new MutableLiveData<>();

    /** Only used on {@link #io}: the controls of the current device, {@code null} if it has none. */
    @Nullable
    private SpeakerControl speakerControl;
    @Nullable
    private SoundControl soundControl;
    @Nullable
    private QuickSelectNaming quickSelectNaming;
    @Nullable
    private DeviceControl deviceControl;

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
        state.setValue(newHost == null ? State.UNSUPPORTED : State.LOADING);
        io.execute(() -> {
            silence();
            speakerControl = null;
            soundControl = null;
            quickSelectNaming = null;
            deviceControl = null;
            if (newHost == null) {
                return;
            }
            State result;
            try {
                speakerControl = AvrControls.speakers(newHost).orElse(null);
                soundControl = AvrControls.sound(newHost).orElse(null);
                quickSelectNaming = AvrControls.quickSelectNaming(newHost).orElse(null);
                deviceControl = AvrControls.device(newHost).orElse(null);
                SpeakerSetup speakers = speakerControl == null ? null : speakerControl.read();
                SoundSettings sound = soundControl == null ? null : soundControl.read();
                DeviceSettings device = deviceControl == null ? null : deviceControl.read();
                boolean naming = quickSelectNaming != null;
                result = speakers == null && sound == null && device == null && !naming
                        ? State.UNSUPPORTED
                        : new State(Status.READY, sound, speakers, naming, device, 0, null);
            } catch (IOException | RuntimeException e) {
                Log.d(TAG, "No settings from " + newHost + ": " + e);
                speakerControl = null;
                soundControl = null;
                quickSelectNaming = null;
                deviceControl = null;
                result = new State(Status.FAILED, null, null, false, null, 0, message(e));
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

    // ---- sound ---------------------------------------------------------------------------------

    void setNightMode(boolean on) {
        sound(control -> control.setNightMode(on));
    }

    void setDialogueEnhancement(int level) {
        sound(control -> control.setDialogueEnhancement(level));
    }

    void setBassBoost(boolean on) {
        sound(control -> control.setBassBoost(on));
    }

    private void sound(Change<SoundControl, SoundSettings> change) {
        run(() -> soundControl, change, State::withSound);
    }

    // ---- device --------------------------------------------------------------------------------

    /**
     * Sets the volume limit.
     *
     * @param onChanged called with the limit as stored by the device
     */
    void setVolumeLimit(int limit, IntConsumer onChanged) {
        run(() -> deviceControl, control -> control.setVolumeLimit(limit), (state, device) -> {
            device.volumeLimit().ifPresent(onChanged);
            return state.withDevice(device);
        });
    }

    void setStatusLight(int brightness) {
        run(() -> deviceControl, control -> control.setStatusLight(brightness), State::withDevice);
    }

    // ---- quick selects -------------------------------------------------------------------------

    /**
     * Renames a quick select.
     *
     * @param onRenamed called with the name as stored by the device
     */
    void renameQuickSelect(int id, String name, Consumer<String> onRenamed) {
        run(() -> quickSelectNaming, naming -> naming.rename(id, name), (state, stored) -> {
            onRenamed.accept(stored);
            return state;
        });
    }

    // ---- speakers ------------------------------------------------------------------------------

    void setLevel(Channel channel, double levelDb) {
        speakers(control -> control.setLevel(channel, levelDb));
    }

    void setDistance(Channel channel, double distance) {
        speakers(control -> control.setDistance(channel, distance));
    }

    /** Plays the test tone on this speaker, or stops it if it already plays there. */
    void toggleTestTone(Channel channel) {
        SpeakerSetup setup = currentSpeakers();
        boolean playing = setup != null && setup.testToneChannel().filter(c -> c == channel).isPresent();
        speakers(control -> control.setTestTone(playing ? null : channel));
    }

    /** Stops the test tone, e.g. when the screen is left. */
    void stopTestTone() {
        SpeakerSetup setup = currentSpeakers();
        if (setup != null && setup.testToneChannel().isPresent()) {
            speakers(control -> control.setTestTone(null));
        }
    }

    private void speakers(Change<SpeakerControl, SpeakerSetup> change) {
        run(() -> speakerControl, change, State::withSpeakers);
    }

    @Nullable
    private SpeakerSetup currentSpeakers() {
        State current = state.getValue();
        return current == null ? null : current.speakers();
    }

    // ---- running changes -----------------------------------------------------------------------

    /**
     * Runs a change on the device thread and puts its result into the state.
     *
     * @param control the control to use, read on the device thread
     * @param merge   puts the result into the state
     */
    private <C, T> void run(Supplier<C> control, Change<C, T> change,
                            BiFunction<State, T, State> merge) {
        State current = state.getValue();
        if (current == null || current.status() != Status.READY) {
            return;
        }
        int gen = generation;
        pending++;
        state.setValue(current.withPending(pending));
        io.execute(() -> {
            C target = control.get();
            T after = null;
            String error = null;
            if (target != null) {
                try {
                    after = change.apply(target);
                } catch (IOException | RuntimeException e) {
                    Log.w(TAG, "Changing a setting failed", e);
                    error = message(e);
                }
            }
            T result = after;
            String failure = error;
            main.post(() -> {
                if (gen != generation) {
                    return;
                }
                pending = Math.max(0, pending - 1);
                State now = Objects.requireNonNull(state.getValue()).withPending(pending);
                state.setValue(result != null ? merge.apply(now, result) : now);
                if (failure != null) {
                    errors.setValue(new OneShot<>(failure));
                }
            });
        });
    }

    /** Only on {@link #io}: stops a test tone of the current device before it is replaced. */
    private void silence() {
        SpeakerControl old = speakerControl;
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
