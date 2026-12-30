package io.github.mightycode.mightylib.main.utils;

/**
 * A clock read by what moves with time (worlds of entities, physics, schedulers, cooldowns): the real time of an engine, the time of
 * its game ({@link GameTime#game()}), a child of it, or one of the game (replay, network). Read on the thread of its
 * engine. Its delta and time are those of the last tick: a setting changed during a tick ({@link Clock#pause()},
 * {@link Clock#setScale(float)}...) changes them from the next tick on, while the state ({@link #isPaused()},
 * {@link #scale()}...) reads the setting at once. {@link #sinceAdvance()} places the frame drawn between two ticks.
 */
public interface IClock {
    /** Seconds this clock moved at the last tick: 0 when it was paused or frozen, scaled otherwise. */
    float delta();

    /** Seconds this clock moved since its start, at the last tick. */
    double now();

    /** Speed of this clock relative to the one it follows (1 = same speed, 0.5 = half), its own setting. */
    float scale();

    /**
     * Speed of this clock relative to the real time: its scale times those of the clocks it follows, as they are set
     * now, whatever the pauses and the freezes. By default its own scale, for a clock that follows none.
     */
    default float speed() {
        return scale();
    }

    /** Whether this clock, or one it follows, is paused. */
    boolean isPaused();

    /** Whether this clock, or one it follows, is frozen (a short stop, counted in real time). */
    boolean isFrozen();

    /** Neither paused nor frozen. */
    default boolean isRunning() {
        return !isPaused() && !isFrozen();
    }

    /** Whether this clock moved at the last tick ({@link #delta()} above 0): what follows it runs only then. */
    default boolean advanced() {
        return delta() > 0;
    }

    /**
     * Seconds of this clock passed between its last advance and the frame drawn now: the real time the engine kept at
     * the start of the frame ({@link GameTime#isInterpolating()}), times the scales of this clock and those it
     * follows; 0 while paused or frozen, and outside of a frame (during a tick, without window). The same value for
     * the whole frame. What is drawn between two states uses it. By default, for a clock of the game moved once per
     * tick: this time of the engine of the thread at the pace of the last tick ({@link GameTime#ticksMoved}); a clock
     * that knows better (moved by a server) measures it itself. 0 outside of the thread of an engine.
     */
    default float sinceAdvance() {
        return GameTime.SinceAdvance(this);
    }
}
