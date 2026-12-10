// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.util.OptionalInt;

class HeosAvrDeviceControlTest {

    @Test
    void parsesTheLimit() {
        assertEquals(OptionalInt.of(100), HeosAvrDeviceControl.parseLimit("100"));
        assertEquals(OptionalInt.of(42), HeosAvrDeviceControl.parseLimit(" 42 "));
        assertEquals(OptionalInt.empty(), HeosAvrDeviceControl.parseLimit("abc"));
        assertEquals(OptionalInt.empty(), HeosAvrDeviceControl.parseLimit("150"));
    }

    @Test
    void readsTheStatusLight() throws Exception {
        String config = "<LEDConfig><led><name>NETWORK</name><brightness>27</brightness></led>"
                + "<led><name>TOUCH</name><enable>1</enable><defaults><enable>1</enable></defaults></led></LEDConfig>";
        assertEquals(OptionalInt.of(27), HeosAvrDeviceControl.parseStatusLight(config));
        assertEquals(OptionalInt.empty(), HeosAvrDeviceControl.parseStatusLight("<LEDConfig></LEDConfig>"));
    }

    @Test
    void statusLightUpdateSendsOnlyTheStatusLight() {
        assertEquals("<LEDConfig><led><name>NETWORK</name><brightness>0</brightness></led></LEDConfig>",
                HeosAvrDeviceControl.statusLightUpdate(-3));
        assertEquals("<LEDConfig><led><name>NETWORK</name><brightness>100</brightness></led></LEDConfig>",
                HeosAvrDeviceControl.statusLightUpdate(250));
    }

    @Test
    void limitsNeverReachValuesTheDeviceTurnsIntoZero() {
        // the device stores 150 as 0, which would keep it silent
        assertEquals(100, HeosAvrDeviceControl.VOLUME_LIMIT.clamp(150));
        assertEquals(10, HeosAvrDeviceControl.VOLUME_LIMIT.clamp(0));
        assertEquals(10, HeosAvrDeviceControl.VOLUME_LIMIT.clamp(-5));
    }
}
