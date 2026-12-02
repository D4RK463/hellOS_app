// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import java.util.Objects;

/**
 * One speaker of an AVR.
 *
 * @param channel  the channel it plays
 * @param levelDb  level relative to the other speakers, in dB ({@code 0} = no correction)
 * @param distance distance from the listening position, in the
 *                 {@linkplain SpeakerSetup#distanceUnit() unit of the device}
 * @param testTone true while it plays the test tone
 */
public record Speaker(Channel channel, double levelDb, double distance, boolean testTone) {

    public Speaker {
        Objects.requireNonNull(channel, "channel");
    }
}
