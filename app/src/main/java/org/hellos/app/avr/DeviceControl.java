// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import java.io.IOException;

/**
 * General settings of a device: volume limit and status light.
 *
 * <p>One implementation per control protocol, like {@link SpeakerControl}: {@link HeosAvrDeviceControl}
 * for the original HEOS AVR (UPnP); others are added to {@link AvrControls#device}. Blocking
 * network calls; call them off the main thread. Values outside the allowed range are brought into
 * range before they are sent. Every change returns the settings as the device reports them.
 */
public interface DeviceControl {

    /** The device address. */
    String host();

    /** Reads the current settings. */
    DeviceSettings read() throws IOException;

    /** Sets the highest volume the device can be set to. */
    DeviceSettings setVolumeLimit(int limit) throws IOException;

    /** Sets the brightness of the status light, within {@link DeviceSettings#statusLightRange()}. */
    DeviceSettings setStatusLight(int brightness) throws IOException;
}
