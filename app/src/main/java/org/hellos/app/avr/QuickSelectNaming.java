// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

import java.io.IOException;
import java.util.List;

/**
 * Renaming the quick selects of an AVR. Showing, recalling and storing them is part of the HEOS
 * protocol (hellOS {@code Player}); renaming is not, so it has its own implementations, found by
 * {@link AvrControls#quickSelectNaming}. Blocking network calls; call them off the main thread.
 */
public interface QuickSelectNaming {

    /** Longest name the device stores. */
    int MAX_NAME_LENGTH = 64;

    /** The device address. */
    String host();

    /** The names in the order of the ids (first = id 1); empty if the device has none. */
    List<String> names() throws IOException;

    /**
     * Renames a quick select and checks that the device stored the name.
     *
     * @param id   the id as reported by the HEOS protocol, from 1
     * @param name the new name; trimmed and cut to {@link #MAX_NAME_LENGTH} characters
     * @return the name as stored by the device
     */
    String rename(int id, String name) throws IOException;
}
