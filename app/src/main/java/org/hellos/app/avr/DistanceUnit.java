// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

/** Unit of a speaker distance. */
public enum DistanceUnit {
    METERS(1.0),
    FEET(0.3048);

    private final double meters;

    DistanceUnit(double meters) {
        this.meters = meters;
    }

    /** Converts a distance in this unit to {@code target}. */
    public double convert(double value, DistanceUnit target) {
        return target == this ? value : value * meters / target.meters;
    }
}
