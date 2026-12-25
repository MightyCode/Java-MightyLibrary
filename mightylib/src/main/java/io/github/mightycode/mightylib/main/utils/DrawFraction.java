package io.github.mightycode.mightylib.main.utils;

/**
 * Where the frame drawn now is between the start and the end of the last update of something that follows a clock
 * and is drawn between its two last states (a world of entities, particles): whoever updates it calls
 * {@link #updated} at each update, whoever draws it reads {@link #get}.
 */
public final class DrawFraction {
    private double from = Double.NaN;
    private float span;

    /** Forgets the last update (a new clock): {@link #get} gives 1 until the next one. */
    public void reset() {
        from = Double.NaN;
    }

    /**
     * An update of {@code seconds} starts now on this clock.
     *
     * @param clock {@code null} without clock: nothing is kept
     */
    public void updated(IClock clock, float seconds) {
        if (clock == null)
            return;
        from = clock.now();
        span = seconds;
    }

    /**
     * From 0 (the start of the last update) to 1 (its end): the time of the clock since that update plus the time
     * it passed since its advance ({@link IClock#sinceAdvance}), over the seconds of the update, bounded. Fixed in
     * a pause or a freeze; 1 before the first update, after an update of 0 seconds, outside of a frame, when the
     * interpolation is off ({@link GameTime#isInterpolating}), or when the time or the clock is {@code null}.
     */
    public float get(GameTime time, IClock clock) {
        if (time == null || clock == null || !time.isInterpolating() || Double.isNaN(from) || !(span > 0))
            return 1f;
        double fraction = (clock.now() - from + clock.sinceAdvance()) / span;
        return (float) Math.max(0.0, Math.min(1.0, fraction));
    }
}
