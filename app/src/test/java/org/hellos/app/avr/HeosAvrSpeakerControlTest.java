// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

class HeosAvrSpeakerControlTest {

    /** As sent by a HEOS AVR (unescaped): front, center and rear on; subwoofer and rear back off. */
    private static final String CONFIG = "<SurroundSpeakerConfig>"
            + "<Front><enabled>1</enabled><crossover>80</crossover>"
            + "<Right><distance>8</distance><level>12</level><test_tone>0</test_tone></Right>"
            + "<Left><distance>8</distance><level>12</level><test_tone>0</test_tone></Left></Front>"
            + "<Center><enabled>1</enabled><crossover>80</crossover>"
            + "<Center><distance>8</distance><level>11</level><test_tone>0</test_tone></Center></Center>"
            + "<Subwoofer><enabled>0</enabled><lowpass>80</lowpass><phase>0</phase>"
            + "<Subwoofer><distance>8</distance><level>12</level><test_tone>0</test_tone></Subwoofer></Subwoofer>"
            + "<Rear><enabled>1</enabled><crossover>80</crossover>"
            + "<Right><distance>4</distance><level>14</level><test_tone>1</test_tone></Right>"
            + "<Left><distance>4</distance><level>12</level><test_tone>0</test_tone></Left></Rear>"
            + "<RearBack><enabled>0</enabled><crossover>0</crossover>"
            + "<Right><distance>10</distance><level>12</level><test_tone>0</test_tone></Right>"
            + "<Left><distance>10</distance><level>12</level><test_tone>0</test_tone></Left></RearBack>"
            + "<RearBackMono><enabled>0</enabled><crossover>0</crossover>"
            + "<Mono><distance>10</distance><level>12</level><test_tone>0</test_tone></Mono></RearBackMono>"
            + "<DistUnit>m</DistUnit></SurroundSpeakerConfig>";

    @Test
    void parsesOnlyEnabledSpeakers() throws Exception {
        SpeakerSetup setup = HeosAvrSpeakerControl.parse(CONFIG);

        List<Channel> channels = setup.speakers().stream().map(Speaker::channel).toList();
        assertEquals(List.of(Channel.FRONT_LEFT, Channel.FRONT_RIGHT, Channel.CENTER,
                Channel.SURROUND_LEFT, Channel.SURROUND_RIGHT), channels);
    }

    @Test
    void convertsLevelDistanceAndTestTone() throws Exception {
        SpeakerSetup setup = HeosAvrSpeakerControl.parse(CONFIG);

        assertEquals(new Speaker(Channel.FRONT_LEFT, 0, 8, false), setup.speaker(Channel.FRONT_LEFT).orElseThrow());
        assertEquals(new Speaker(Channel.CENTER, -1, 8, false), setup.speaker(Channel.CENTER).orElseThrow());
        assertEquals(new Speaker(Channel.SURROUND_RIGHT, 2, 4, true), setup.speaker(Channel.SURROUND_RIGHT).orElseThrow());
        assertEquals(Optional.of(Channel.SURROUND_RIGHT), setup.testToneChannel());
        assertEquals(DistanceUnit.FEET, setup.distanceUnit());
        assertEquals(DistanceUnit.METERS, setup.displayUnit());
    }

    @Test
    void updateSendsOnlyTheGroupOfTheSpeaker() throws Exception {
        String update = HeosAvrSpeakerControl.groupUpdate(CONFIG, Channel.FRONT_LEFT, "level", "15");

        assertEquals("<SurroundSpeakerConfig><Front><enabled>1</enabled><crossover>80</crossover>"
                + "<Right><distance>8</distance><level>12</level><test_tone>0</test_tone></Right>"
                + "<Left><distance>8</distance><level>15</level><test_tone>0</test_tone></Left></Front>"
                + "</SurroundSpeakerConfig>", update);
    }

    @Test
    void updateFindsTheSpeakerInsideAGroupOfTheSameName() throws Exception {
        String update = HeosAvrSpeakerControl.groupUpdate(CONFIG, Channel.CENTER, "test_tone", "1");

        assertEquals("<SurroundSpeakerConfig><Center><enabled>1</enabled><crossover>80</crossover>"
                + "<Center><distance>8</distance><level>11</level><test_tone>1</test_tone></Center></Center>"
                + "</SurroundSpeakerConfig>", update);
    }

    @Test
    void updateOfAMissingSpeakerFails() {
        String noRearBack = CONFIG.replaceAll("<RearBackMono>.*</RearBackMono>", "");
        assertThrows(AvrException.class,
                () -> HeosAvrSpeakerControl.groupUpdate(noRearBack, Channel.SURROUND_BACK, "level", "12"));
    }

    @Test
    void rejectsDocumentsWithADtd() {
        String withDtd = "<!DOCTYPE x [<!ENTITY e \"x\">]>" + CONFIG;
        assertThrows(AvrException.class, () -> HeosAvrSpeakerControl.parse(withDtd));
    }

    @Test
    void rangesMatchTheDevice() {
        assertEquals(12, HeosAvrSpeakerControl.LEVEL.clamp(30));
        assertEquals(-12, HeosAvrSpeakerControl.LEVEL.clamp(-13));
        assertEquals(0, HeosAvrSpeakerControl.DISTANCE_FEET.clamp(-1));
        assertEquals(60, HeosAvrSpeakerControl.DISTANCE_FEET.clamp(200));
    }

    @Test
    void valueRangeRoundsToSteps() {
        ValueRange half = new ValueRange(-12, 12, 0.5);
        assertEquals(1.5, half.clamp(1.4));
        assertEquals(-12, half.clamp(Double.NaN));
        assertTrue(new ValueRange(0, 1, 1).clamp(0.4) == 0);
        assertFalse(new ValueRange(0, 1, 1).clamp(0.6) == 0);
    }

    @Test
    void convertsDistanceUnits() {
        assertEquals(2.4384, DistanceUnit.FEET.convert(8, DistanceUnit.METERS), 1e-9);
        assertEquals(8, DistanceUnit.METERS.convert(2.4384, DistanceUnit.FEET), 1e-9);
    }
}
