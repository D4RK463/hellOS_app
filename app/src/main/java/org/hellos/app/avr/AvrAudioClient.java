// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads and sets the sound mode of a Denon HEOS AVR over its UPnP service
 * {@code urn:schemas-denon-com:service:ACT:1} (actions {@code GetAudioConfig} and
 * {@code SetAudioConfig}, see {@link ActClient}). The original HEOS AVR has no Telnet control
 * (port 23); this service is what the HEOS app uses.
 *
 * <p>Plain Java without Android dependencies. Every call is a short-lived, blocking HTTP request;
 * call it off the main thread. Instances are not thread-safe.
 */
public final class AvrAudioClient {

    private static final Pattern SOUND_MODE = Pattern.compile("<soundMode>([^<]*)</soundMode>");
    private static final Pattern AVAILABLE_MODES = Pattern.compile("<availableSoundModes>([^<]*)</availableSoundModes>");

    private final ActClient act;

    /** @param host IP address or host name of the AVR */
    public AvrAudioClient(String host) {
        this.act = new ActClient(host);
    }

    public String host() {
        return act.host();
    }

    /** Reads the current audio configuration. */
    public AudioConfig audioConfig() throws IOException {
        return parse(act.document("GetAudioConfig", "AudioConfig"));
    }

    /**
     * Sets the sound mode. Reads the current configuration first and sends it back with only the
     * sound mode changed, so no other setting (speakers, crossover, ...) is touched.
     *
     * @return the configuration as reported by the device afterwards
     */
    public AudioConfig setSoundMode(String mode) throws IOException {
        Objects.requireNonNull(mode, "mode");
        if (!mode.matches("[A-Z0-9_]+")) {
            throw new IllegalArgumentException("Invalid sound mode: " + mode);
        }
        AudioConfig current = audioConfig();
        if (!SOUND_MODE.matcher(current.document()).find()) {
            throw new AvrException("The device does not report a sound mode");
        }
        String changed = SOUND_MODE.matcher(current.document())
                .replaceFirst(Matcher.quoteReplacement("<soundMode>" + mode + "</soundMode>"));
        act.send("SetAudioConfig", "AudioConfig", changed);
        return audioConfig();
    }

    static AudioConfig parse(String document) {
        Matcher mode = SOUND_MODE.matcher(document);
        String soundMode = mode.find() ? mode.group(1).trim() : "";
        List<String> available = new ArrayList<>();
        Matcher modes = AVAILABLE_MODES.matcher(document);
        if (modes.find()) {
            for (String part : modes.group(1).split(",")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty() && !available.contains(trimmed)) {
                    available.add(trimmed);
                }
            }
        }
        return new AudioConfig(soundMode, available, document);
    }
}
