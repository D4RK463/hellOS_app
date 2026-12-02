// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import java.io.IOException;

/**
 * Speaker settings of an AVR: level and distance of each speaker, and the test tone.
 *
 * <p>One implementation per control protocol: {@link HeosAvrSpeakerControl} for the original HEOS
 * AVR (UPnP). Newer Denon/Marantz AVRs (Telnet, port 23) get their own implementation, which is
 * then tried by {@link SpeakerControls#detect}; the UI only knows this interface.
 *
 * <p>Every method is a blocking network call; call it off the main thread. Values outside the
 * {@linkplain SpeakerSetup#level() allowed ranges} are brought into range before they are sent,
 * because devices may store any value they get. Every change returns the setup as the device
 * reports it afterwards.
 */
public interface SpeakerControl {

    /** The device address. */
    String host();

    /** Reads the current setup. */
    SpeakerSetup read() throws IOException;

    /** Sets the level of one speaker, in dB. */
    SpeakerSetup setLevel(Channel channel, double levelDb) throws IOException;

    /** Sets the distance of one speaker, in {@link SpeakerSetup#distanceUnit()}. */
    SpeakerSetup setDistance(Channel channel, double distance) throws IOException;

    /**
     * Plays the test tone on one speaker and stops it on all others.
     *
     * @param channel the speaker, or {@code null} to stop the test tone
     */
    SpeakerSetup setTestTone(Channel channel) throws IOException;
}
