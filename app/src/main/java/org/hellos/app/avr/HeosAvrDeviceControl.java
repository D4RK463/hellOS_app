// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import org.w3c.dom.Element;
import org.w3c.dom.Node;

import java.io.IOException;
import java.util.OptionalInt;

/**
 * General settings of the original Denon HEOS AVR over its UPnP service ({@link ActClient}).
 *
 * <p>Found out on a HEOS AVR:
 * <ul>
 *   <li>{@code GetVolumeLimit} / {@code SetVolumeLimit} take the limit as a plain number,
 *       100 = no limit. The device does not check it: 101 becomes 100, but 150 becomes 0, which
 *       would keep the device silent. The app therefore only sets 10 to 100; below 10 the device
 *       would hardly be audible and could be mistaken for broken. The device does not apply the
 *       limit to the HEOS protocol, so the app keeps to it itself.</li>
 *   <li>{@code GetLEDConfig} has one {@code led} per light, e.g.
 *       {@code <led><name>NETWORK</name><brightness>27</brightness></led>} for the status light
 *       ("Status Light" in the HEOS app, a slider with an off position). A document with only
 *       that {@code led} changes only it. 0 is off; values above 100 become 100, negative ones
 *       are refused.</li>
 * </ul>
 * A setting the device does not answer to is left empty instead of failing the whole read.
 */
public final class HeosAvrDeviceControl implements DeviceControl {

    static final ValueRange VOLUME_LIMIT = new ValueRange(10, 100, 1);
    static final ValueRange STATUS_LIGHT = new ValueRange(0, 100, 1);
    private static final String STATUS_LED = "NETWORK";

    private final ActClient act;

    /** @param host IP address or host name of the AVR */
    public HeosAvrDeviceControl(String host) {
        this.act = new ActClient(host);
    }

    @Override
    public String host() {
        return act.host();
    }

    @Override
    public DeviceSettings read() throws IOException {
        OptionalInt limit;
        try {
            limit = parseLimit(act.document("GetVolumeLimit", "VolumeLimit"));
        } catch (AvrException e) {
            limit = OptionalInt.empty();
        }
        OptionalInt light;
        try {
            light = parseStatusLight(act.document("GetLEDConfig", "LEDConfig"));
        } catch (AvrException e) {
            light = OptionalInt.empty();
        }
        return new DeviceSettings(limit, VOLUME_LIMIT, light, STATUS_LIGHT);
    }

    @Override
    public DeviceSettings setVolumeLimit(int limit) throws IOException {
        int bounded = (int) VOLUME_LIMIT.clamp(limit);
        act.call("SetVolumeLimit", "<VolumeLimit>" + bounded + "</VolumeLimit>");
        return read();
    }

    @Override
    public DeviceSettings setStatusLight(int brightness) throws IOException {
        act.send("SetLEDConfig", "LEDConfig", statusLightUpdate(brightness));
        return read();
    }

    static OptionalInt parseLimit(String text) {
        try {
            int value = Integer.parseInt(text.trim());
            return value >= 0 && value <= 100 ? OptionalInt.of(value) : OptionalInt.empty();
        } catch (NumberFormatException e) {
            return OptionalInt.empty();
        }
    }

    /** The brightness of the status light in a {@code LEDConfig} document. */
    static OptionalInt parseStatusLight(String document) throws AvrException {
        Element root = Xml.root(document, "LEDConfig");
        for (Node node = root.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element led && "led".equals(led.getTagName())
                    && STATUS_LED.equals(Xml.text(Xml.child(led, "name")))) {
                Integer brightness = Xml.number(Xml.child(led, "brightness"));
                return brightness == null ? OptionalInt.empty()
                        : OptionalInt.of((int) STATUS_LIGHT.clamp(brightness));
            }
        }
        return OptionalInt.empty();
    }

    static String statusLightUpdate(int brightness) {
        int bounded = (int) STATUS_LIGHT.clamp(brightness);
        return "<LEDConfig><led><name>" + STATUS_LED + "</name><brightness>" + bounded
                + "</brightness></led></LEDConfig>";
    }
}
