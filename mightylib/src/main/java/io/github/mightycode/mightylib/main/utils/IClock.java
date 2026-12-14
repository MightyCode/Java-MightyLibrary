package io.github.mightycode.mightylib.main.utils;

/**
 * A clock read by what moves with time (worlds of entities, physics, timers): the real time of an engine, the time of
 * its game ({@link GameTime#game()}), a child of it, or one of the game (replay, network). Read on the thread of its
 * engine. Its delta and time are those of the last tick: a setting changed during a tick ({@link Clock#pause()},
 * {@link Clock#setScale(float)}...) changes them from the next tick on, while the state ({@link #isPaused()},
 * {@link #scale()}...) reads the setting at once.
 */
public interface IClock {
    /** Seconds this clock moved at the last tick: 0 when it was paused or frozen, scaled otherwise. */
    float delta();

    /** Seconds this clock moved since its start, at the last tick. */
    double now();

    /** Speed of this clock relative to the one it follows (1 = same speed, 0.5 = half), its own setting. */
    float scale();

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
}
