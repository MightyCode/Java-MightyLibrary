package io.github.mightycode.mightylib.utils.internal;

/**
 * The end of a duration counted by the ticks: 50 ticks of 0.02f are 0.99999998 seconds, and a wait of a second must end
 * at the 50th, not at the next one.
 */
public final class Durations {
    /**
     * Seconds under which what is left of a duration is the rounding of its ticks: far above it (a tick is right to
     * 6e-8 of its length, so 1e-4 is reached after 25 minutes), far under a tick.
     */
    public static final double ROUNDING = 1e-4;

    private Durations() {}

    /** Whether a duration is over, by the seconds left (negative: passed). */
    public static boolean IsOver(double secondsLeft) {
        return secondsLeft <= ROUNDING;
    }
}
