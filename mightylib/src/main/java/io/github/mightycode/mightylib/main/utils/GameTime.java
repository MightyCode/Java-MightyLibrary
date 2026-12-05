package io.github.mightycode.mightylib.main.utils;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;

import java.util.function.LongSupplier;

/**
 * The time of an engine ({@link Engine#time()}): the duration of its last tick, the duration of a tick (fixed,
 * 1 / TPS, for deterministic simulations such as physics), read from a clock (real time, or the manual clock of the
 * test kit). Moved by the engine at each tick; read on the thread of its engine. The static methods are the same
 * values for the engine of the current thread ({@link Engine#current()}), and throw outside of it.
 */
public final class GameTime {
    private static final float NANO_TO_SEC = 1_000_000_000.0f;
    private static final double NANO_TO_SEC_DOUBLE = 1_000_000_000.0;

    // Source of the time in nanoseconds: real time by default, a manual clock in the tests
    private LongSupplier clock;

    // The clock when the time started (creation, new clock, end of the setup of the engine), in nanoseconds
    private long origin;

    // The clock at the last tick, in nanoseconds
    private long currentTime;

    // Duration of the last tick, in seconds
    private float deltaTime;

    // Duration of one tick (1 / TPS), to use for deterministic simulations like physics
    private float fixedDeltaTime;

    // The other packages of the engine reach the members reserved to it through MainUtilsAccess
    static {
        MainUtilsAccess.setTime(new Access());
    }

    private static final class Access implements MainUtilsAccess.ITimeAccess {
        @Override
        public GameTime create(LongSupplier clock, float fixedDeltaTime) {
            return new GameTime(clock, fixedDeltaTime);
        }

        @Override
        public void tick(GameTime time) {
            time.tick();
        }

        @Override
        public void setFixedDeltaTime(GameTime time, float seconds) {
            time.fixedDeltaTime = seconds;
        }

        @Override
        public void restart(GameTime time) {
            time.restart();
        }
    }

    // The time starts now, from the clock as it is
    private GameTime(LongSupplier clock, float fixedDeltaTime) {
        this.fixedDeltaTime = fixedDeltaTime;
        setClock(clock);
    }

    /** Duration of the last tick, in seconds (0 before the first tick). */
    public float deltaTime() {
        return deltaTime;
    }

    /** Duration of one tick of the engine, 1 / TPS of its configuration, in seconds. */
    public float fixedDeltaTime() {
        return fixedDeltaTime;
    }

    /**
     * The time at the last tick, in seconds since the start of the time of the engine (the end of its setup): 0 until
     * its first tick. A {@code double}: precise to the microsecond for decades of play.
     */
    public double currentTime() {
        return (currentTime - origin) / NANO_TO_SEC_DOUBLE;
    }

    /** Time passed since the last tick, in seconds, read from the clock now. */
    public float sinceLastTick() {
        return ((float) (clock.getAsLong() - currentTime)) / NANO_TO_SEC;
    }

    // ---- The engine of the current thread ----

    /**
     * Duration of the last tick of the engine of the current thread, in seconds.
     * @throws IllegalStateException outside the thread of an engine
     */
    public static float DeltaTime() {
        return Engine.current().time().deltaTime();
    }

    /**
     * Duration of one tick of the engine of the current thread, in seconds.
     * @throws IllegalStateException outside the thread of an engine
     */
    public static float FixedDeltaTime() {
        return Engine.current().time().fixedDeltaTime();
    }

    /**
     * The time of the engine of the current thread at its last tick, in seconds since the start of its time.
     * @throws IllegalStateException outside the thread of an engine
     */
    public static double CurrentTime() {
        return Engine.current().time().currentTime();
    }

    /**
     * Time passed since the last tick of the engine of the current thread, in seconds.
     * @throws IllegalStateException outside the thread of an engine
     */
    public static float SinceLastTick() {
        return Engine.current().time().sinceLastTick();
    }

    // ---- Reserved to the engine ----

    // One tick: the time since the last one becomes the delta time
    private void tick() {
        long now = clock.getAsLong();
        deltaTime = ((float) (now - currentTime)) / NANO_TO_SEC;
        currentTime = now;
    }

    // The time starts again from the clock as it is, at 0: the next tick measures from now, not from what came before
    private void restart() {
        origin = clock.getAsLong();
        currentTime = origin;
        deltaTime = 0;
    }

    // Test access (package-private): the test kit reaches it through a bridge in this package

    // Replaces the source of the time (nanoseconds) and restarts the time from it
    void setClock(LongSupplier newClock) {
        if (newClock == null)
            throw new IllegalArgumentException("No clock given to the time of the engine");
        clock = newClock;
        restart();
    }
}
