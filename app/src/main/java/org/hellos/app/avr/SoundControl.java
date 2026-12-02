// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import java.io.IOException;

/**
 * Sound settings of an AVR: night mode, dialogue enhancement, bass boost.
 *
 * <p>One implementation per control protocol, like {@link SpeakerControl}: {@link HeosAvrSoundControl}
 * for the original HEOS AVR (UPnP); newer AVRs (Telnet) are added to {@link AvrControls#sound}.
 * Every method is a blocking network call; call it off the main thread. Every change returns the
 * settings as the device reports them afterwards. Only call a setter for a setting the device
 * offers ({@link SoundSettings} not empty for it).
 */
public interface SoundControl {

    /** The device address. */
    String host();

    /** Reads the current settings. */
    SoundSettings read() throws IOException;

    SoundSettings setNightMode(boolean on) throws IOException;

    /** @param level {@code 0} = off up to {@link SoundSettings#dialogueEnhancementMax()} */
    SoundSettings setDialogueEnhancement(int level) throws IOException;

    SoundSettings setBassBoost(boolean on) throws IOException;
}
