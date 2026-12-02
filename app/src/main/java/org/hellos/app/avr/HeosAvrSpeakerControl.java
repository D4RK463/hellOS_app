// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import static org.hellos.app.avr.Xml.child;
import static org.hellos.app.avr.Xml.number;
import static org.hellos.app.avr.Xml.text;

import org.w3c.dom.Element;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Speaker settings of the original Denon HEOS AVR over its UPnP service (actions
 * {@code GetSurroundSpeakerConfig} and {@code SetSurroundSpeakerConfig} of {@link ActClient}).
 *
 * <p>The configuration is a document with one element per speaker group ({@code Front},
 * {@code Center}, {@code Subwoofer}, {@code Rear}, {@code RearBack}, {@code RearBackMono}), each
 * with {@code enabled}, a crossover and one element per speaker with {@code distance},
 * {@code level} and {@code test_tone}. Found out on a HEOS AVR:
 * <ul>
 *   <li>The device rejects the whole document, but accepts a document with a single group. Every
 *       change therefore sends only the group of the changed speaker, with all its other values
 *       as read just before.</li>
 *   <li>{@code level} is 0..24 for -12..+12 dB, {@code 12} is 0 dB, in steps of 1 dB.</li>
 *   <li>{@code distance} is in feet, whatever {@code DistUnit} says; {@code DistUnit} is only the
 *       unit the device shows.</li>
 *   <li>{@code test_tone} 1 plays noise on that speaker.</li>
 *   <li>The device does not check the values; it stores anything, even -1 or 200. The ranges are
 *       therefore enforced here.</li>
 * </ul>
 */
public final class HeosAvrSpeakerControl implements SpeakerControl {

    /** Levels the HEOS app offers: -12..+12 dB in steps of 1 dB. */
    static final ValueRange LEVEL = new ValueRange(-12, 12, 1);
    /** 0 to 60 ft (about 18 m) in steps of 1 ft, the range of Denon AVRs. */
    static final ValueRange DISTANCE_FEET = new ValueRange(0, 60, 1);
    /** The raw {@code level} value of 0 dB. */
    private static final int LEVEL_OFFSET = 12;

    private static final String GET = "GetSurroundSpeakerConfig";
    private static final String SET = "SetSurroundSpeakerConfig";
    private static final String ARGUMENT = "SurroundSpeakerConfig";
    private static final String ROOT = "SurroundSpeakerConfig";

    /** Where a channel is in the document: its group and the element of the speaker within it. */
    private enum Slot {
        FRONT_LEFT("Front", "Left", Channel.FRONT_LEFT),
        FRONT_RIGHT("Front", "Right", Channel.FRONT_RIGHT),
        CENTER("Center", "Center", Channel.CENTER),
        SUBWOOFER("Subwoofer", "Subwoofer", Channel.SUBWOOFER),
        SURROUND_LEFT("Rear", "Left", Channel.SURROUND_LEFT),
        SURROUND_RIGHT("Rear", "Right", Channel.SURROUND_RIGHT),
        SURROUND_BACK_LEFT("RearBack", "Left", Channel.SURROUND_BACK_LEFT),
        SURROUND_BACK_RIGHT("RearBack", "Right", Channel.SURROUND_BACK_RIGHT),
        SURROUND_BACK("RearBackMono", "Mono", Channel.SURROUND_BACK);

        final String group;
        final String element;
        final Channel channel;

        Slot(String group, String element, Channel channel) {
            this.group = group;
            this.element = element;
            this.channel = channel;
        }

        static Slot of(Channel channel) {
            for (Slot slot : values()) {
                if (slot.channel == channel) {
                    return slot;
                }
            }
            throw new IllegalArgumentException("Unknown channel " + channel);
        }
    }

    private final ActClient act;

    /** @param host IP address or host name of the AVR */
    public HeosAvrSpeakerControl(String host) {
        this(new ActClient(host));
    }

    HeosAvrSpeakerControl(ActClient act) {
        this.act = act;
    }

    @Override
    public String host() {
        return act.host();
    }

    @Override
    public SpeakerSetup read() throws IOException {
        return parse(config());
    }

    @Override
    public SpeakerSetup setLevel(Channel channel, double levelDb) throws IOException {
        int raw = (int) Math.round(LEVEL.clamp(levelDb)) + LEVEL_OFFSET;
        return change(channel, "level", Integer.toString(raw));
    }

    @Override
    public SpeakerSetup setDistance(Channel channel, double distance) throws IOException {
        int raw = (int) Math.round(DISTANCE_FEET.clamp(distance));
        return change(channel, "distance", Integer.toString(raw));
    }

    @Override
    public SpeakerSetup setTestTone(Channel channel) throws IOException {
        String document = config();
        SpeakerSetup setup = parse(document);
        // first silence every other speaker, so at most one plays the tone
        for (Speaker speaker : setup.speakers()) {
            if (speaker.testTone() && speaker.channel() != channel) {
                act.send(SET, ARGUMENT, groupUpdate(document, speaker.channel(), "test_tone", "0"));
                document = config();
            }
        }
        if (channel != null && !setup.speaker(channel).map(Speaker::testTone).orElse(false)) {
            act.send(SET, ARGUMENT, groupUpdate(document, channel, "test_tone", "1"));
        }
        return read();
    }

    private SpeakerSetup change(Channel channel, String field, String value) throws IOException {
        act.send(SET, ARGUMENT, groupUpdate(config(), channel, field, value));
        return read();
    }

    private String config() throws IOException {
        return act.document(GET, ARGUMENT);
    }

    // ---- document ------------------------------------------------------------------------------

    /** The setup in a {@code SurroundSpeakerConfig} document. */
    static SpeakerSetup parse(String document) throws AvrException {
        Element root = Xml.root(document, ROOT);
        List<Speaker> speakers = new ArrayList<>();
        for (Slot slot : Slot.values()) {
            Element group = child(root, slot.group);
            if (group == null || !"1".equals(text(child(group, "enabled")))) {
                continue;
            }
            Element element = child(group, slot.element);
            if (element == null) {
                continue;
            }
            Integer level = number(child(element, "level"));
            Integer distance = number(child(element, "distance"));
            if (level == null || distance == null) {
                continue;
            }
            boolean testTone = "1".equals(text(child(element, "test_tone")));
            speakers.add(new Speaker(slot.channel, level - LEVEL_OFFSET, distance, testTone));
        }
        String unit = Optional.ofNullable(text(child(root, "DistUnit"))).orElse("").toLowerCase(Locale.ROOT);
        DistanceUnit display = unit.startsWith("f") ? DistanceUnit.FEET : DistanceUnit.METERS;
        return new SpeakerSetup(speakers, LEVEL, DISTANCE_FEET, DistanceUnit.FEET, display);
    }

    /**
     * The document to send for a change: the group of {@code channel} with {@code field} of the
     * speaker set to {@code value}, everything else as in {@code document}.
     */
    static String groupUpdate(String document, Channel channel, String field, String value) throws AvrException {
        Slot slot = Slot.of(channel);
        Element group = child(Xml.root(document, ROOT), slot.group);
        Element element = group == null ? null : child(group, slot.element);
        Element target = element == null ? null : child(element, field);
        if (target == null) {
            throw new AvrException("The device has no " + field + " for " + slot.group + "/" + slot.element);
        }
        target.setTextContent(value);
        StringBuilder out = new StringBuilder("<").append(ROOT).append('>');
        Xml.write(group, out);
        return out.append("</").append(ROOT).append('>').toString();
    }
}
