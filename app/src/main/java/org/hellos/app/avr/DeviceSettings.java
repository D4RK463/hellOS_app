// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import java.util.Objects;
import java.util.OptionalInt;

/**
 * General settings of a device. A setting the device does not offer is empty.
 *
 * @param volumeLimit      the highest volume the device can be set to (0..100 like the HEOS volume)
 * @param volumeLimitRange the limits the app allows to set
 * @param statusLight      brightness of the status light, {@code statusLightRange.min()} = off
 * @param statusLightRange the brightness values of the status light
 */
public record DeviceSettings(OptionalInt volumeLimit, ValueRange volumeLimitRange,
                             OptionalInt statusLight, ValueRange statusLightRange) {

    public DeviceSettings {
        Objects.requireNonNull(volumeLimit, "volumeLimit");
        Objects.requireNonNull(volumeLimitRange, "volumeLimitRange");
        Objects.requireNonNull(statusLight, "statusLight");
        Objects.requireNonNull(statusLightRange, "statusLightRange");
    }

    /** True if the device offers none of the settings. */
    public boolean isEmpty() {
        return volumeLimit.isEmpty() && statusLight.isEmpty();
    }
}
