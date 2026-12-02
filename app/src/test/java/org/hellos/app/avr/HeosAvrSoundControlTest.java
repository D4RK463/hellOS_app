// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.OptionalInt;

class HeosAvrSoundControlTest {

    /** Shortened TvConfig of a HEOS AVR: night mode on, dialogue enhancement at 2. */
    private static final String TV = "<TvConfig><input>HDMI-ARC</input><hdmiVolume>-1</hdmiVolume>"
            + "<dialogueEnhance>2<level>2</level><enabled>1</enabled></dialogueEnhance>"
            + "<nightMode>1<level>1</level><enabled>1</enabled></nightMode>"
            + "<audioDelay>0</audioDelay><syncMode>VIDEO</syncMode>"
            + "<dtsDialogControl><level>0</level><enabled>0</enabled><max>6</max></dtsDialogControl></TvConfig>";

    private static final String AUDIO = "<AudioConfig><highpass>0</highpass><lowpass>80</lowpass>"
            + "<soundMode>AUTO</soundMode><bassBoost>0</bassBoost><tilt>0</tilt></AudioConfig>";

    @Test
    void parsesTheSettings() throws Exception {
        SoundSettings settings = HeosAvrSoundControl.parse(TV, AUDIO);

        assertEquals(Optional.of(true), settings.nightMode());
        assertEquals(OptionalInt.of(2), settings.dialogueEnhancement());
        assertEquals(3, settings.dialogueEnhancementMax());
        assertEquals(Optional.of(false), settings.bassBoost());
    }

    @Test
    void settingsTheDeviceDoesNotOfferAreEmpty() throws Exception {
        String tv = TV.replace("<enabled>1</enabled></nightMode>", "<enabled>0</enabled></nightMode>")
                .replaceAll("<dialogueEnhance>.*</dialogueEnhance>", "");
        SoundSettings settings = HeosAvrSoundControl.parse(tv, "<AudioConfig></AudioConfig>");

        assertTrue(settings.isEmpty());
    }

    @Test
    void storedLevelsAboveTheRangeAreLimited() throws Exception {
        String tv = TV.replace("2<level>2</level>", "4<level>4</level>");
        assertEquals(OptionalInt.of(3), HeosAvrSoundControl.parse(tv, AUDIO).dialogueEnhancement());
    }

    @Test
    void levelUpdateLeavesOutEnabled() {
        // with <enabled> in it, the device ignores switching off
        assertEquals("<TvConfig><nightMode>0<level>0</level></nightMode></TvConfig>",
                HeosAvrSoundControl.levelUpdate("nightMode", 0));
    }

    @Test
    void bassBoostUpdateChangesOnlyBassBoost() throws Exception {
        assertEquals(AUDIO.replace("<bassBoost>0</bassBoost>", "<bassBoost>1</bassBoost>"),
                HeosAvrSoundControl.bassBoostUpdate(AUDIO, true));
        assertThrows(AvrException.class, () -> HeosAvrSoundControl.bassBoostUpdate("<AudioConfig></AudioConfig>", true));
    }
}
