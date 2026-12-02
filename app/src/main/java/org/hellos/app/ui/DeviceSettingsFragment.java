// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.slider.Slider;
import com.google.android.material.snackbar.Snackbar;

import org.hellos.app.HellosApplication;
import org.hellos.app.R;
import org.hellos.app.avr.Channel;
import org.hellos.app.avr.DistanceUnit;
import org.hellos.app.avr.SoundSettings;
import org.hellos.app.avr.Speaker;
import org.hellos.app.avr.SpeakerSetup;
import org.hellos.app.avr.ValueRange;
import org.hellos.app.databinding.FragmentDeviceSettingsBinding;
import org.hellos.app.databinding.ItemSpeakerSettingBinding;
import org.hellos.model.PlayerInfo;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/**
 * Settings of the selected device, opened from the menu of the toolbar: sound (night mode,
 * dialogue enhancement, bass boost) and speakers (level and distance of each speaker, test tone).
 * What the device offers is found out by {@link DeviceSettingsViewModel}; only those sections are
 * shown, devices without settings get a hint.
 */
public final class DeviceSettingsFragment extends Fragment {

    /** Ids of the dialogue enhancement buttons: base + level. */
    private static final int DIALOGUE_ID_BASE = 0x5eed0;

    @Nullable
    private FragmentDeviceSettingsBinding binding;
    private DeviceSettingsViewModel viewModel;
    /** The rows of the speakers, in the order of the device. */
    private final Map<Channel, Row> rows = new LinkedHashMap<>();
    /** The highest level the dialogue buttons were built for; {@code -1} before they exist. */
    private int dialogueButtonsMax = -1;
    /** True while the state is put into the views, so their listeners do not send it back. */
    private boolean rendering;

    /** The views of one speaker. */
    private static final class Row {
        final ItemSpeakerSettingBinding binding;
        boolean levelTracking;
        boolean distanceTracking;

        Row(ItemSpeakerSettingBinding binding) {
            this.binding = binding;
        }
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentDeviceSettingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        viewModel = new ViewModelProvider(this).get(DeviceSettingsViewModel.class);
        binding.retry.setOnClickListener(v -> viewModel.reload());
        // click, not checked-change: only the user's tap is sent, not the state put into the switch
        binding.nightMode.setOnClickListener(v -> viewModel.setNightMode(binding.nightMode.isChecked()));
        binding.bassBoost.setOnClickListener(v -> viewModel.setBassBoost(binding.bassBoost.isChecked()));
        binding.dialogue.addOnButtonCheckedListener((group, buttonId, isChecked) -> {
            if (isChecked && !rendering) {
                viewModel.setDialogueEnhancement(buttonId - DIALOGUE_ID_BASE);
            }
        });

        var owner = getViewLifecycleOwner();
        HellosApplication.repository(requireContext()).selectedPlayer().observe(owner, this::onPlayer);
        viewModel.state().observe(owner, this::render);
        viewModel.errors().observe(owner, oneShot -> {
            String text = oneShot.take();
            if (text != null && binding != null) {
                Snackbar.make(binding.getRoot(), getString(R.string.settings_error, text), Snackbar.LENGTH_LONG).show();
            }
        });
    }

    @Override
    public void onStop() {
        super.onStop();
        // no tone keeps playing while the app is in the background or the screen is left
        viewModel.stopTestTone();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        rows.clear();
        dialogueButtonsMax = -1;
        binding = null;
    }

    private void onPlayer(@Nullable PlayerInfo player) {
        String host = player == null ? null : player.ipAddress().filter(ip -> !ip.isBlank()).orElse(null);
        viewModel.load(host);
    }

    // ---- rendering -----------------------------------------------------------------------------

    private void render(DeviceSettingsViewModel.State state) {
        if (binding == null) {
            return;
        }
        boolean loading = state.status() == DeviceSettingsViewModel.Status.LOADING || state.pending() > 0;
        binding.loading.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.retry.setVisibility(state.status() == DeviceSettingsViewModel.Status.FAILED ? View.VISIBLE : View.GONE);
        String message = switch (state.status()) {
            case LOADING, READY -> null;
            case UNSUPPORTED -> getString(R.string.settings_unsupported);
            case FAILED -> getString(R.string.settings_load_failed, state.error());
        };
        binding.message.setText(message);
        binding.message.setVisibility(message == null ? View.GONE : View.VISIBLE);

        boolean ready = state.status() == DeviceSettingsViewModel.Status.READY;
        rendering = true;
        try {
            renderSound(ready ? state.sound() : null);
            renderSpeakers(ready ? state.speakers() : null);
        } finally {
            rendering = false;
        }
    }

    // ---- sound ---------------------------------------------------------------------------------

    private void renderSound(@Nullable SoundSettings sound) {
        FragmentDeviceSettingsBinding b = binding;
        b.soundSection.setVisibility(sound == null || sound.isEmpty() ? View.GONE : View.VISIBLE);
        if (sound == null) {
            return;
        }
        b.nightMode.setVisibility(sound.nightMode().isPresent() ? View.VISIBLE : View.GONE);
        b.nightModeHint.setVisibility(sound.nightMode().isPresent() ? View.VISIBLE : View.GONE);
        b.nightMode.setChecked(sound.nightMode().orElse(false));

        boolean dialogue = sound.dialogueEnhancement().isPresent();
        b.dialogueLabel.setVisibility(dialogue ? View.VISIBLE : View.GONE);
        b.dialogue.setVisibility(dialogue ? View.VISIBLE : View.GONE);
        if (dialogue) {
            if (dialogueButtonsMax != sound.dialogueEnhancementMax()) {
                buildDialogueButtons(sound.dialogueEnhancementMax());
            }
            b.dialogue.check(DIALOGUE_ID_BASE + sound.dialogueEnhancement().getAsInt());
        }

        b.bassBoost.setVisibility(sound.bassBoost().isPresent() ? View.VISIBLE : View.GONE);
        b.bassBoost.setChecked(sound.bassBoost().orElse(false));
    }

    private void buildDialogueButtons(int max) {
        FragmentDeviceSettingsBinding b = binding;
        b.dialogue.removeAllViews();
        for (int level = 0; level <= max; level++) {
            MaterialButton button = new MaterialButton(requireContext(), null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            button.setId(DIALOGUE_ID_BASE + level);
            button.setText(dialogueLabel(level, max));
            b.dialogue.addView(button, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        dialogueButtonsMax = max;
    }

    private String dialogueLabel(int level, int max) {
        if (level == 0) {
            return getString(R.string.settings_off);
        }
        if (max == 3) {
            return getString(level == 1 ? R.string.settings_low : level == 2 ? R.string.settings_medium : R.string.settings_high);
        }
        return Integer.toString(level);
    }

    // ---- speakers ------------------------------------------------------------------------------

    private void renderSpeakers(@Nullable SpeakerSetup setup) {
        binding.speakersSection.setVisibility(setup == null ? View.GONE : View.VISIBLE);
        if (setup == null) {
            binding.speakers.removeAllViews();
            rows.clear();
            return;
        }
        List<Channel> channels = new ArrayList<>();
        for (Speaker speaker : setup.speakers()) {
            channels.add(speaker.channel());
        }
        if (!channels.equals(new ArrayList<>(rows.keySet()))) {
            buildRows(setup);
        }
        for (Speaker speaker : setup.speakers()) {
            Row row = rows.get(speaker.channel());
            if (row != null) {
                renderSpeaker(row, speaker, setup);
            }
        }
    }

    private void buildRows(SpeakerSetup setup) {
        FragmentDeviceSettingsBinding b = binding;
        b.speakers.removeAllViews();
        rows.clear();
        LayoutInflater inflater = getLayoutInflater();
        for (Speaker speaker : setup.speakers()) {
            Channel channel = speaker.channel();
            ItemSpeakerSettingBinding item = ItemSpeakerSettingBinding.inflate(inflater, b.speakers, true);
            Row row = new Row(item);
            rows.put(channel, row);

            item.name.setText(channelName(channel));
            item.testTone.setOnClickListener(v -> viewModel.toggleTestTone(channel));

            configure(item.level, setup.level());
            item.level.setLabelFormatter(this::formatLevel);
            item.level.setContentDescription(getString(R.string.settings_level_of, channelName(channel)));
            listen(item.level, tracking -> row.levelTracking = tracking,
                    () -> row.levelTracking, value -> viewModel.setLevel(channel, value));

            configure(item.distance, setup.distance());
            item.distance.setLabelFormatter(value -> formatDistance(value, setup));
            item.distance.setContentDescription(getString(R.string.settings_distance_of, channelName(channel)));
            listen(item.distance, tracking -> row.distanceTracking = tracking,
                    () -> row.distanceTracking, value -> viewModel.setDistance(channel, value));
        }
    }

    private static void configure(Slider slider, ValueRange range) {
        slider.setValueFrom((float) range.min());
        slider.setValueTo((float) range.max());
        slider.setStepSize((float) range.step());
        slider.setValue((float) range.min());
    }

    /**
     * Sends the value when the finger is lifted, not on every step while dragging; changes with
     * the keyboard or accessibility services (no touch) are sent right away.
     */
    private static void listen(Slider slider, Consumer<Boolean> setTracking, BooleanSupplier tracking,
                               DoubleConsumer send) {
        slider.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
            @Override
            public void onStartTrackingTouch(@NonNull Slider s) {
                setTracking.accept(true);
            }

            @Override
            public void onStopTrackingTouch(@NonNull Slider s) {
                setTracking.accept(false);
                send.accept(s.getValue());
            }
        });
        slider.addOnChangeListener((s, value, fromUser) -> {
            if (fromUser && !tracking.getAsBoolean()) {
                send.accept(value);
            }
        });
    }

    private void renderSpeaker(Row row, Speaker speaker, SpeakerSetup setup) {
        ItemSpeakerSettingBinding item = row.binding;
        item.testTone.setChecked(speaker.testTone());
        item.testTone.setText(speaker.testTone() ? R.string.settings_test_tone_stop : R.string.settings_test_tone);

        double level = setup.level().clamp(speaker.levelDb());
        double distance = setup.distance().clamp(speaker.distance());
        if (!row.levelTracking) {
            item.level.setValue((float) level);
        }
        if (!row.distanceTracking) {
            item.distance.setValue((float) distance);
        }
        item.levelValue.setText(formatLevel((float) speaker.levelDb()));
        item.distanceValue.setText(formatDistance((float) speaker.distance(), setup));
    }

    // ---- texts ---------------------------------------------------------------------------------

    private String formatLevel(float db) {
        String number;
        if (Math.abs(db) < 0.05f) {
            number = "0";
        } else if (db == Math.rint(db)) {
            number = String.format(Locale.getDefault(), "%+d", (long) db);
        } else {
            // Telnet AVRs use steps of 0.5 dB
            number = String.format(Locale.getDefault(), "%+.1f", db);
        }
        return getString(R.string.settings_level_db, number);
    }

    private String formatDistance(float value, SpeakerSetup setup) {
        double shown = setup.distanceUnit().convert(value, setup.displayUnit());
        if (setup.displayUnit() == DistanceUnit.FEET) {
            String number = shown == Math.rint(shown)
                    ? String.format(Locale.getDefault(), "%d", (long) shown)
                    : String.format(Locale.getDefault(), "%.1f", shown);
            return getString(R.string.settings_distance_ft, number);
        }
        return getString(R.string.settings_distance_m, String.format(Locale.getDefault(), "%.1f", shown));
    }

    private String channelName(Channel channel) {
        return getString(channelNameRes(channel));
    }

    @StringRes
    private static int channelNameRes(Channel channel) {
        return switch (channel) {
            case FRONT_LEFT -> R.string.channel_front_left;
            case FRONT_RIGHT -> R.string.channel_front_right;
            case CENTER -> R.string.channel_center;
            case SUBWOOFER -> R.string.channel_subwoofer;
            case SURROUND_LEFT -> R.string.channel_surround_left;
            case SURROUND_RIGHT -> R.string.channel_surround_right;
            case SURROUND_BACK_LEFT -> R.string.channel_surround_back_left;
            case SURROUND_BACK_RIGHT -> R.string.channel_surround_back_right;
            case SURROUND_BACK -> R.string.channel_surround_back;
        };
    }
}
