package com.akshay.trainerkit.engine;

/**
 * The logic level found on a terminal or net.
 *
 * <ul>
 *   <li>{@link #LOW} / {@link #HIGH}: a normal 0 / 1.</li>
 *   <li>{@link #FLOAT}: nothing drives the net (nothing connected, or only inputs connected).</li>
 *   <li>{@link #CONFLICT}: two drivers disagree, e.g. a switch at 1 wired to a gate output at 0.
 *       On real hardware this is a short circuit.</li>
 * </ul>
 */
public enum Level {
    LOW,
    HIGH,
    FLOAT,
    CONFLICT;

    /** Converts a plain boolean into {@link #HIGH} or {@link #LOW}. */
    public static Level of(boolean value) {
        return value ? HIGH : LOW;
    }

    /**
     * How a TTL (74xx) gate input reads this level.
     *
     * <p>A floating TTL input behaves like a HIGH input, which is why an unconnected
     * input pin counts as 1. A CONFLICT has no sensible value; we read it as LOW and
     * the simulator already reports a warning for the short.
     */
    public boolean readsAsHighTtl() {
        return this == HIGH || this == FLOAT;
    }
}
