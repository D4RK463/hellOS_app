// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.ui;

import android.os.Bundle;
import android.text.InputFilter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.LinearLayout;
import android.widget.PopupMenu;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.slider.Slider;
import com.google.android.material.snackbar.Snackbar;

import org.hellos.app.HellosApplication;
import org.hellos.app.R;
import org.hellos.app.avr.Channel;
import org.hellos.app.avr.DeviceSettings;
import org.hellos.app.avr.DistanceUnit;
import org.hellos.app.avr.QuickSelectNaming;
import org.hellos.app.avr.SoundSettings;
import org.hellos.app.avr.Speaker;
import org.hellos.app.avr.SpeakerSetup;
import org.hellos.app.avr.ValueRange;
import org.hellos.app.databinding.DialogTextInputBinding;
import org.hellos.app.databinding.FragmentDeviceSettingsBinding;
import org.hellos.app.databinding.ItemQuickSelectBinding;
import org.hellos.app.databinding.ItemSpeakerSettingBinding;
import org.hellos.app.heos.HeosRepository;
import org.hellos.model.PlayerInfo;
import org.hellos.model.QuickSelect;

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
 * dialogue enhancement, bass boost), quick selects (recall, store, rename) and speakers (level and
 * distance of each speaker, test tone). What the device offers is found out by
 * {@link DeviceSettingsViewModel}, the quick selects come from the HEOS protocol
 * ({@link HeosRepository#quickSelects()}); only those sections are shown, devices without settings
 * get a hint.
 */
public final class DeviceSettingsFragment extends Fragment {

    /** Ids of the dialogue enhancement buttons: base + level. */
    private static final int DIALOGUE_ID_BASE = 0x5eed0;

    @Nullable
    private FragmentDeviceSettingsBinding binding;
    private DeviceSettingsViewModel viewModel;
    private HeosRepository repository;
    /** Quick selects of the selected player, from the HEOS protocol. */
    private List<QuickSelect> quickSelects = List.of();
    /** What the quick select rows were built for, so they are only rebuilt on a change. */
    @Nullable
    private List<QuickSelect> builtQuickSelects;
    private boolean builtCanRename;
    /** True while the finger is on the volume limit slider. */
    private boolean volumeLimitTracking;
    private boolean statusLightTracking;
    @Nullable
    private ValueRange statusLightRange;
    /** The range the volume limit slider was configured for. */
    @Nullable
    private ValueRange volumeLimitRange;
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
        repository = HellosApplication.repository(requireContext());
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
        repository.selectedPlayer().observe(owner, this::onPlayer);
        repository.quickSelects().observe(owner, list -> {
            quickSelects = list;
            render(viewModel.state().getValue());
        });
        viewModel.state().observe(owner, this::render);
        binding.volumeLimit.setLabelFormatter(value -> Integer.toString(Math.round(value)));
        listen(binding.volumeLimit, tracking -> volumeLimitTracking = tracking, () -> volumeLimitTracking,
                value -> setVolumeLimit((int) Math.round(value)));
        binding.statusLight.setLabelFormatter(this::formatStatusLight);
        listen(binding.statusLight, tracking -> statusLightTracking = tracking, () -> statusLightTracking,
                value -> viewModel.setStatusLight((int) Math.round(value)));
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
        builtQuickSelects = null;
        volumeLimitRange = null;
        volumeLimitTracking = false;
        statusLightTracking = false;
        statusLightRange = null;
        binding = null;
    }

    private void onPlayer(@Nullable PlayerInfo player) {
        String host = player == null ? null : player.ipAddress().filter(ip -> !ip.isBlank()).orElse(null);
        viewModel.load(host);
    }

    // ---- rendering -----------------------------------------------------------------------------

    private void render(@Nullable DeviceSettingsViewModel.State state) {
        if (binding == null || state == null) {
            return;
        }
        boolean loading = state.status() == DeviceSettingsViewModel.Status.LOADING || state.pending() > 0;
        binding.loading.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.retry.setVisibility(state.status() == DeviceSettingsViewModel.Status.FAILED ? View.VISIBLE : View.GONE);
        String message = switch (state.status()) {
            case LOADING, READY -> null;
            // quick selects come from the HEOS protocol: with them, the device does have settings
            case UNSUPPORTED -> quickSelects.isEmpty() ? getString(R.string.settings_unsupported) : null;
            case FAILED -> getString(R.string.settings_load_failed, state.error());
        };
        binding.message.setText(message);
        binding.message.setVisibility(message == null ? View.GONE : View.VISIBLE);

        boolean ready = state.status() == DeviceSettingsViewModel.Status.READY;
        rendering = true;
        try {
            renderSound(ready ? state.sound() : null);
            renderQuickSelects(ready && state.canRenameQuickSelects());
            renderSpeakers(ready ? state.speakers() : null);
            renderDevice(ready ? state.device() : null);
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

    // ---- device --------------------------------------------------------------------------------

    private void renderDevice(@Nullable DeviceSettings device) {
        FragmentDeviceSettingsBinding b = binding;
        b.deviceSection.setVisibility(device == null || device.isEmpty() ? View.GONE : View.VISIBLE);
        if (device == null) {
            return;
        }
        b.statusLightGroup.setVisibility(device.statusLight().isPresent() ? View.VISIBLE : View.GONE);
        device.statusLight().ifPresent(brightness -> {
            ValueRange lightRange = device.statusLightRange();
            if (!lightRange.equals(statusLightRange)) {
                configure(b.statusLight, lightRange);
                statusLightRange = lightRange;
            }
            if (!statusLightTracking) {
                b.statusLight.setValue((float) lightRange.clamp(brightness));
            }
            b.statusLightValue.setText(formatStatusLight(brightness));
        });
        b.volumeLimitGroup.setVisibility(device.volumeLimit().isPresent() ? View.VISIBLE : View.GONE);
        if (device.volumeLimit().isEmpty()) {
            return;
        }
        ValueRange range = device.volumeLimitRange();
        if (!range.equals(volumeLimitRange)) {
            configure(b.volumeLimit, range);
            volumeLimitRange = range;
        }
        int limit = device.volumeLimit().getAsInt();
        if (!volumeLimitTracking) {
            b.volumeLimit.setValue((float) range.clamp(limit));
        }
        b.volumeLimitValue.setText(limit >= 100 ? getString(R.string.settings_volume_limit_none) : Integer.toString(limit));
    }

    private String formatStatusLight(float brightness) {
        ValueRange range = statusLightRange;
        boolean off = range != null ? brightness <= range.min() : Math.round(brightness) == 0;
        return off ? getString(R.string.settings_off) : getString(R.string.settings_percent, Math.round(brightness));
    }

    private void setVolumeLimit(int limit) {
        PlayerInfo player = repository.selectedPlayer().getValue();
        if (player != null) {
            long playerId = player.playerId();
            // the app keeps to the limit itself: the AVR does not apply it to the HEOS protocol
            viewModel.setVolumeLimit(limit, stored -> repository.volumeLimitChanged(playerId, stored));
        }
    }

    // ---- quick selects -------------------------------------------------------------------------

    private void renderQuickSelects(boolean canRename) {
        FragmentDeviceSettingsBinding b = binding;
        b.quickSelectSection.setVisibility(quickSelects.isEmpty() ? View.GONE : View.VISIBLE);
        if (quickSelects.equals(builtQuickSelects) && canRename == builtCanRename) {
            return;
        }
        builtQuickSelects = quickSelects;
        builtCanRename = canRename;
        b.quickSelects.removeAllViews();
        LayoutInflater inflater = getLayoutInflater();
        for (QuickSelect quickSelect : quickSelects) {
            ItemQuickSelectBinding item = ItemQuickSelectBinding.inflate(inflater, b.quickSelects, true);
            item.name.setText(quickSelect.name());
            item.number.setText(getString(R.string.quick_select_number, quickSelect.id()));
            item.row.setOnClickListener(v -> repository.playQuickSelect(quickSelect));
            item.more.setOnClickListener(v -> showQuickSelectMenu(v, quickSelect, canRename));
        }
    }

    private void showQuickSelectMenu(View anchor, QuickSelect quickSelect, boolean canRename) {
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        menu.inflate(R.menu.menu_quick_select);
        menu.getMenu().findItem(R.id.action_quick_select_rename).setVisible(canRename);
        menu.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_quick_select_play) {
                repository.playQuickSelect(quickSelect);
            } else if (id == R.id.action_quick_select_store) {
                confirmStore(quickSelect);
            } else if (id == R.id.action_quick_select_rename) {
                showRename(quickSelect);
            }
            return true;
        });
        menu.show();
    }

    /** Storing overwrites what the quick select held, so it is confirmed first. */
    private void confirmStore(QuickSelect quickSelect) {
        PlayerInfo player = repository.selectedPlayer().getValue();
        String playerName = player == null ? "" : player.name();
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.quick_select_store_title)
                .setMessage(getString(R.string.quick_select_store_message, playerName, quickSelect.name()))
                .setPositiveButton(R.string.quick_select_store_confirm, (dialog, which) -> repository.storeQuickSelect(quickSelect))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showRename(QuickSelect quickSelect) {
        PlayerInfo player = repository.selectedPlayer().getValue();
        if (player == null) {
            return;
        }
        long playerId = player.playerId();
        DialogTextInputBinding input = DialogTextInputBinding.inflate(getLayoutInflater());
        input.layout.setHint(R.string.quick_select_name);
        input.layout.setCounterEnabled(true);
        input.layout.setCounterMaxLength(QuickSelectNaming.MAX_NAME_LENGTH);
        input.text.setFilters(new InputFilter[]{new InputFilter.LengthFilter(QuickSelectNaming.MAX_NAME_LENGTH)});
        input.text.setText(quickSelect.name());
        input.text.selectAll();
        var dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.quick_select_rename)
                .setView(input.getRoot())
                .setPositiveButton(R.string.quick_select_rename_confirm, (d, which) -> rename(playerId, quickSelect, input))
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        input.text.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                rename(playerId, quickSelect, input);
                dialog.dismiss();
                return true;
            }
            return false;
        });
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        dialog.show();
        input.text.requestFocus();
    }

    private void rename(long playerId, QuickSelect quickSelect, DialogTextInputBinding input) {
        CharSequence text = input.text.getText();
        String name = text == null ? "" : text.toString().strip();
        if (name.isEmpty() || name.equals(quickSelect.name())) {
            return;
        }
        viewModel.renameQuickSelect(quickSelect.id(), name,
                stored -> repository.quickSelectRenamed(playerId, quickSelect.id(), stored));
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
