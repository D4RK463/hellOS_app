// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

/**
 * A speaker channel of an AVR, independent of the protocol that controls it. Each
 * {@link SpeakerControl} maps these to its own names (e.g. {@code Front/Left} in the UPnP
 * configuration of the HEOS AVR, {@code FL} in the Telnet protocol of newer AVRs).
 */
public enum Channel {
    FRONT_LEFT,
    FRONT_RIGHT,
    CENTER,
    SUBWOOFER,
    SURROUND_LEFT,
    SURROUND_RIGHT,
    SURROUND_BACK_LEFT,
    SURROUND_BACK_RIGHT,
    /** A single surround back speaker. */
    SURROUND_BACK
}
