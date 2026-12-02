// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import java.util.List;

class HeosAvrQuickSelectNamingTest {

    private static final String NAMES = "<QuickSelectNames><QS1>HDMI 1 - Direct Sound</QS1>"
            + "<QS2>HDMI 2 - Direct Sound</QS2><QS3>Kino &amp; Co</QS3></QuickSelectNames>";

    @Test
    void readsTheNamesInOrder() throws Exception {
        assertEquals(List.of("HDMI 1 - Direct Sound", "HDMI 2 - Direct Sound", "Kino & Co"),
                HeosAvrQuickSelectNaming.names(NAMES));
        assertEquals("Kino & Co", HeosAvrQuickSelectNaming.name(NAMES, 3));
        assertNull(HeosAvrQuickSelectNaming.name(NAMES, 4));
    }

    @Test
    void updateRenamesOnlyOneAndEscapes() {
        assertEquals("<QuickSelectNames><QS6>Film &amp; &lt;Serie&gt;</QS6></QuickSelectNames>",
                HeosAvrQuickSelectNaming.update(6, "  Film & <Serie>  "));
    }

    @Test
    void namesAreCleanedAndCut() {
        assertEquals("a b", HeosAvrQuickSelectNaming.clean("a\nb"));
        assertEquals("ä".repeat(64), HeosAvrQuickSelectNaming.clean("ä".repeat(80)));
    }

    @Test
    void invalidInputIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> HeosAvrQuickSelectNaming.update(0, "x"));
        assertThrows(IllegalArgumentException.class, () -> HeosAvrQuickSelectNaming.update(1, "   "));
    }
}
