// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Finds out which settings a device offers and over which protocol. Each kind of setting has a
 * list of implementations, tried in order; newer Denon/Marantz AVRs (Telnet, port 23) get their
 * own implementations, added to these lists; nothing else has to change for them.
 */
public final class AvrControls {

    private static final List<Function<String, SpeakerControl>> SPEAKERS = List.of(
            HeosAvrSpeakerControl::new
    );

    private static final List<Function<String, SoundControl>> SOUND = List.of(
            HeosAvrSoundControl::new
    );

    private static final List<Function<String, QuickSelectNaming>> QUICK_SELECT_NAMING = List.of(
            HeosAvrQuickSelectNaming::new
    );

    private static final List<Function<String, DeviceControl>> DEVICE = List.of(
            HeosAvrDeviceControl::new
    );

    /** Asks an implementation whether the device offers anything over it. */
    private interface Probe<T> {
        boolean offers(T control) throws IOException;
    }

    private AvrControls() {
    }

    /**
     * The speaker settings: the first implementation the device answers with at least one speaker.
     *
     * @return empty if the device answers, but offers no speaker settings
     * @throws IOException if the device could not be reached at all, so it is unknown
     */
    public static Optional<SpeakerControl> speakers(String host) throws IOException {
        return first(host, SPEAKERS, control -> !control.read().speakers().isEmpty());
    }

    /**
     * The sound settings: the first implementation the device answers with at least one setting.
     *
     * @return empty if the device answers, but offers no sound settings
     * @throws IOException if the device could not be reached at all, so it is unknown
     */
    public static Optional<SoundControl> sound(String host) throws IOException {
        return first(host, SOUND, control -> !control.read().isEmpty());
    }

    /**
     * Renaming of quick selects (showing, recalling and storing them is part of the HEOS protocol).
     *
     * @return empty if the device answers, but cannot rename quick selects
     * @throws IOException if the device could not be reached at all, so it is unknown
     */
    public static Optional<QuickSelectNaming> quickSelectNaming(String host) throws IOException {
        return first(host, QUICK_SELECT_NAMING, naming -> !naming.names().isEmpty());
    }

    /**
     * General device settings (volume limit): the first implementation the device answers with at
     * least one setting.
     *
     * @return empty if the device answers, but offers none of them
     * @throws IOException if the device could not be reached at all, so it is unknown
     */
    public static Optional<DeviceControl> device(String host) throws IOException {
        return first(host, DEVICE, control -> !control.read().isEmpty());
    }

    private static <T> Optional<T> first(String host, List<Function<String, T>> candidates, Probe<T> probe)
            throws IOException {
        IOException unreachable = null;
        for (Function<String, T> candidate : candidates) {
            T control = candidate.apply(host);
            try {
                if (probe.offers(control)) {
                    return Optional.of(control);
                }
            } catch (AvrException e) {
                // the device answered, but not this protocol: try the next one
            } catch (IOException e) {
                unreachable = e;
            }
        }
        if (unreachable != null) {
            throw unreachable;
        }
        return Optional.empty();
    }
}
