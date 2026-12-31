package io.github.mightycode.mightylib.scheduling;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.utils.internal.Durations;

import java.util.Objects;

/**
 * A time to wait between two uses (a shot, a dash): ready at first, then each use starts the wait. It reads its clock
 * and needs no update: the wait stops while the clock is paused.
 *
 * <pre>{@code
 * private final Cooldown shot = new Cooldown(0.4f);
 * ...
 * if (inputs.isPressed(SHOOT) && shot.tryUse())
 *     shoot();
 * }</pre>
 */
public final class Cooldown {
    private final IClock clock;

    // Seconds of the next waits
    private float duration;

    // The wait going on, in the time of the clock (ready: ends before any time)
    private double startedAt;
    private double endsAt = Double.NEGATIVE_INFINITY;

    /**
     * A cooldown in the time of the game of the engine of the current thread.
     *
     * @param seconds the wait after a use, 0 or more
     * @throws IllegalArgumentException for seconds that are negative or not finite
     * @throws IllegalStateException without engine on this thread
     */
    public Cooldown(float seconds) {
        this(seconds, Engine.current().time().game());
    }

    /**
     * A cooldown in the time of this clock.
     *
     * @param seconds the wait after a use, 0 or more
     * @throws IllegalArgumentException for seconds that are negative or not finite
     */
    public Cooldown(float seconds, IClock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
        setDuration(seconds);
    }

    /** Whether it can be used: the wait of the last use is over. */
    public boolean isReady() {
        return Durations.IsOver(endsAt - clock.now());
    }

    /** Uses it when it is ready: true and the wait starts, else false and nothing changes. */
    public boolean tryUse() {
        if (!isReady())
            return false;
        start();
        return true;
    }

    /** Starts the wait from now, ready or not. */
    public void start() {
        startedAt = clock.now();
        endsAt = startedAt + duration;
    }

    /** Ends the wait: ready at once. */
    public void reset() {
        endsAt = Double.NEGATIVE_INFINITY;
    }

    /**
     * Shortens the wait going on, as if these seconds had just passed: {@link #progress} advances with it, and it is
     * ready at once when less is left. Nothing changes when it is ready, nor for the next waits.
     *
     * @param seconds 0 or more
     * @throws IllegalArgumentException for seconds that are negative or not finite
     */
    public void reduce(float seconds) {
        if (!(seconds >= 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("A cooldown is reduced by 0 seconds or more, got " + seconds);
        // Both ends: the wait keeps its length, the one progress is a part of
        startedAt -= seconds;
        endsAt -= seconds;
    }

    /** Seconds before it is ready, 0 when it is. */
    public float remaining() {
        return isReady() ? 0 : (float) (endsAt - clock.now());
    }

    /** The part of the wait already passed, for a gauge: 0 when it starts, 1 when it is ready. */
    public float progress() {
        if (isReady())
            return 1;
        return (float) ((clock.now() - startedAt) / (endsAt - startedAt));
    }

    /** Seconds of the wait after a use. */
    public float duration() {
        return duration;
    }

    /**
     * Changes the wait of the next uses; the one going on keeps its own.
     *
     * @param seconds 0 or more (0: always ready)
     * @throws IllegalArgumentException for seconds that are negative or not finite
     */
    public void setDuration(float seconds) {
        if (!(seconds >= 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("A cooldown lasts 0 seconds or more, got " + seconds);
        duration = seconds;
    }
}
