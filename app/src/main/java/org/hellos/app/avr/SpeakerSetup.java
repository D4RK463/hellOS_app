// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The speakers of an AVR and the values their settings accept. Only speakers that are switched
 * on in the AVR are part of it.
 *
 * @param speakers     the active speakers, in the order of the device
 * @param level        allowed levels in dB
 * @param distance     allowed distances, in {@code distanceUnit}
 * @param distanceUnit the unit of {@link Speaker#distance()} and {@code distance}
 * @param displayUnit  the unit the device is set to show distances in
 */
public record SpeakerSetup(List<Speaker> speakers, ValueRange level, ValueRange distance,
                           DistanceUnit distanceUnit, DistanceUnit displayUnit) {

    public SpeakerSetup {
        speakers = List.copyOf(speakers);
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(distance, "distance");
        Objects.requireNonNull(distanceUnit, "distanceUnit");
        Objects.requireNonNull(displayUnit, "displayUnit");
    }

    public Optional<Speaker> speaker(Channel channel) {
        return speakers.stream().filter(s -> s.channel() == channel).findFirst();
    }

    /** The channel that plays the test tone, if any. */
    public Optional<Channel> testToneChannel() {
        return speakers.stream().filter(Speaker::testTone).map(Speaker::channel).findFirst();
    }
}
