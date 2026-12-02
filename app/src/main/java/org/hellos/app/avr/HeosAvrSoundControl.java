// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import static org.hellos.app.avr.Xml.child;
import static org.hellos.app.avr.Xml.number;
import static org.hellos.app.avr.Xml.text;

import org.w3c.dom.Element;

import java.io.IOException;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sound settings of the original Denon HEOS AVR over its UPnP service ({@link ActClient}).
 *
 * <p>Found out on a HEOS AVR:
 * <ul>
 *   <li>Night mode and dialogue enhancement are part of {@code TvConfig}, e.g.
 *       {@code <nightMode>0<level>0</level><enabled>1</enabled></nightMode>}: {@code level} is the
 *       setting (0 = off), the text before it repeats it, {@code enabled} says whether the device
 *       offers it. Night mode only knows 0 and 1; dialogue enhancement is 0 to 3 in the HEOS app
 *       (the device stores higher values too, so they are limited here).</li>
 *   <li>{@code SetTvConfig} rejects the whole document, but accepts one setting, sent as
 *       {@code <TvConfig><nightMode>1<level>1</level></nightMode></TvConfig>}. With
 *       {@code <enabled>} in it, switching off is ignored, so it is left out.</li>
 *   <li>Bass boost is {@code bassBoost} 0 or 1 in {@code AudioConfig}, which is sent back whole
 *       with only that value changed, as for the sound mode.</li>
 * </ul>
 * Not offered on purpose: {@code tilt} (range unknown; negative values come back as unsigned
 * 32-bit numbers) and {@code audioDelay}/{@code syncMode} of {@code TvConfig}, which belong to
 * sending the TV sound to other HEOS devices, not to lip sync.
 */
public final class HeosAvrSoundControl implements SoundControl {

    static final int DIALOGUE_MAX = 3;

    private static final Pattern BASS_BOOST = Pattern.compile("<bassBoost>([^<]*)</bassBoost>");

    private final ActClient act;

    /** @param host IP address or host name of the AVR */
    public HeosAvrSoundControl(String host) {
        this.act = new ActClient(host);
    }

    @Override
    public String host() {
        return act.host();
    }

    @Override
    public SoundSettings read() throws IOException {
        return parse(act.document("GetTvConfig", "TvConfig"), act.document("GetAudioConfig", "AudioConfig"));
    }

    @Override
    public SoundSettings setNightMode(boolean on) throws IOException {
        act.send("SetTvConfig", "TvConfig", levelUpdate("nightMode", on ? 1 : 0));
        return read();
    }

    @Override
    public SoundSettings setDialogueEnhancement(int level) throws IOException {
        int bounded = Math.max(0, Math.min(DIALOGUE_MAX, level));
        act.send("SetTvConfig", "TvConfig", levelUpdate("dialogueEnhance", bounded));
        return read();
    }

    @Override
    public SoundSettings setBassBoost(boolean on) throws IOException {
        String audio = act.document("GetAudioConfig", "AudioConfig");
        act.send("SetAudioConfig", "AudioConfig", bassBoostUpdate(audio, on));
        return read();
    }

    // ---- documents -----------------------------------------------------------------------------

    static SoundSettings parse(String tvConfig, String audioConfig) throws AvrException {
        Element tv = Xml.root(tvConfig, "TvConfig");
        Optional<Integer> night = level(tv, "nightMode");
        Optional<Integer> dialogue = level(tv, "dialogueEnhance");
        Matcher bass = BASS_BOOST.matcher(audioConfig);
        Optional<Boolean> bassBoost = bass.find() ? Optional.of(!"0".equals(bass.group(1).trim())) : Optional.empty();
        return new SoundSettings(
                night.map(level -> level > 0),
                dialogue.map(level -> OptionalInt.of(Math.min(DIALOGUE_MAX, Math.max(0, level)))).orElse(OptionalInt.empty()),
                DIALOGUE_MAX,
                bassBoost);
    }

    /** The level of a setting like {@code nightMode}, if the device offers it. */
    private static Optional<Integer> level(Element tv, String name) {
        Element setting = child(tv, name);
        if (setting == null || !"1".equals(text(child(setting, "enabled")))) {
            return Optional.empty();
        }
        return Optional.ofNullable(number(child(setting, "level")));
    }

    static String levelUpdate(String name, int level) {
        return "<TvConfig><" + name + ">" + level + "<level>" + level + "</level></" + name + "></TvConfig>";
    }

    static String bassBoostUpdate(String audioConfig, boolean on) throws AvrException {
        Matcher matcher = BASS_BOOST.matcher(audioConfig);
        if (!matcher.find()) {
            throw new AvrException("The device does not report bass boost");
        }
        return matcher.replaceFirst(Matcher.quoteReplacement("<bassBoost>" + (on ? 1 : 0) + "</bassBoost>"));
    }
}
