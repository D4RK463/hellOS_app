// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Sound settings of an AVR beside the sound mode. A setting the device does not offer is empty.
 *
 * @param nightMode              night mode (compressed dynamics for quiet listening) on or off
 * @param dialogueEnhancement    dialogue enhancement, {@code 0} = off up to {@code dialogueEnhancementMax}
 * @param dialogueEnhancementMax highest level of dialogue enhancement
 * @param bassBoost              bass boost on or off
 */
public record SoundSettings(Optional<Boolean> nightMode, OptionalInt dialogueEnhancement,
                            int dialogueEnhancementMax, Optional<Boolean> bassBoost) {

    public SoundSettings {
        Objects.requireNonNull(nightMode, "nightMode");
        Objects.requireNonNull(dialogueEnhancement, "dialogueEnhancement");
        Objects.requireNonNull(bassBoost, "bassBoost");
    }

    /** True if the device offers none of the settings. */
    public boolean isEmpty() {
        return nightMode.isEmpty() && dialogueEnhancement.isEmpty() && bassBoost.isEmpty();
    }
}
