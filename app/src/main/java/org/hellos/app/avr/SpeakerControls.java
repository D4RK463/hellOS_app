// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** Finds out which {@link SpeakerControl} works with a device. */
public final class SpeakerControls {

    /**
     * The implementations to try, in this order. Newer Denon/Marantz AVRs (Telnet, port 23) get
     * their own implementation, added here; nothing else has to change for them.
     */
    private static final List<Function<String, SpeakerControl>> CANDIDATES = List.of(
            HeosAvrSpeakerControl::new
    );

    private SpeakerControls() {
    }

    /**
     * The first implementation the device answers with at least one speaker.
     *
     * @return empty if the device answers, but offers no speaker settings (no AVR, or none of the
     *         known protocols)
     * @throws IOException if the device could not be reached at all, so it is unknown
     */
    public static Optional<SpeakerControl> detect(String host) throws IOException {
        IOException unreachable = null;
        for (Function<String, SpeakerControl> candidate : CANDIDATES) {
            SpeakerControl control = candidate.apply(host);
            try {
                if (!control.read().speakers().isEmpty()) {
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
