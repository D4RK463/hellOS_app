// SPDX-License-Identifier: GPL-3.0-or-later
package org.hellos.app.avr;

/**
 * The values a setting accepts: from {@code min} to {@code max} in steps of {@code step}
 * (counted from {@code min}).
 */
public record ValueRange(double min, double max, double step) {

    public ValueRange {
        if (!(step > 0) || !(max >= min)) {
            throw new IllegalArgumentException("Invalid range " + min + ".." + max + " step " + step);
        }
    }

    /** The nearest allowed value: within the range and on a step. */
    public double clamp(double value) {
        if (Double.isNaN(value)) {
            return min;
        }
        double bounded = Math.max(min, Math.min(max, value));
        double steps = Math.round((bounded - min) / step);
        return Math.min(max, min + steps * step);
    }
}
