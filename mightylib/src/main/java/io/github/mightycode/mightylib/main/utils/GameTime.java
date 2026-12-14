package io.github.mightycode.mightylib.main.utils;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;

import java.util.function.LongSupplier;

/**
 * The time of an engine ({@link Engine#time()}), with two clocks: the real one ({@link #real()}, never paused, for
 * the interface of the engine, menus and debug tools) and the one of the game ({@link #game()}: pause, scale, freeze,
 * its delta capped to {@link #maxGameDelta()}), that the worlds of entities and physics follow. {@link #deltaTime()}
 * and {@link #currentTime()} read the time of the game. Both clocks move at the start of each tick, read from a source
 * of nanoseconds (the machine, or the manual source of the test kit); read on the thread of its engine. The static
 * methods are the same values for the engine of the current thread ({@link Engine#current()}), and throw outside of
 * it.
 */
public final class GameTime {
    private static final float NANO_TO_SEC = 1_000_000_000.0f;
    private static final double NANO_TO_SEC_DOUBLE = 1_000_000_000.0;

    // Source of the time in nanoseconds: the machine by default, a manual source in the tests
    private LongSupplier clock;

    // The clock when the time started (creation, new clock, end of the setup of the engine), in nanoseconds
    private long origin;

    // The clock at the last tick, in nanoseconds
    private long currentTime;

    // Real duration of the last tick, in seconds
    private float realDeltaTime;

    // The time of the game, moved after the real one at each tick
    private final Clock game = new Clock(null);

    // Longest delta of the game for one tick, in seconds (the real time stays exact)
    private float maxGameDelta;

    // The real time, read only
    private final IClock real = new RealClock();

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

        @Override
        public void setMaxGameDelta(GameTime time, float seconds) {
            time.maxGameDelta = seconds;
        }
    }

    private final class RealClock implements IClock {
        @Override
        public float delta() {
            return realDeltaTime;
        }

        @Override
        public double now() {
            return realTime();
        }

        @Override
        public float scale() {
            return 1;
        }

        @Override
        public boolean isPaused() {
            return false;
        }

        @Override
        public boolean isFrozen() {
            return false;
        }
    }

    // The time starts now, from the clock as it is
    private GameTime(LongSupplier clock, float fixedDeltaTime) {
        this.fixedDeltaTime = fixedDeltaTime;
        this.maxGameDelta = 4 * fixedDeltaTime;
        setClock(clock);
    }

    /** The real time: never paused nor scaled, for what keeps moving in a pause (menus, debug camera, console). */
    public IClock real() {
        return real;
    }

    /**
     * The time of the game: to pause, slow down or freeze; followed by the worlds of entities and physics by default.
     */
    public Clock game() {
        return game;
    }

    /** Seconds the game moved at the last tick: 0 in a pause or a freeze, scaled, capped (0 before the first tick). */
    public float deltaTime() {
        return game.delta();
    }

    /** Real duration of the last tick, in seconds (0 before the first tick). */
    public float realDeltaTime() {
        return realDeltaTime;
    }

    /**
     * Longest delta of the game for one tick, in seconds ({@code EngineConfig.setMaxGameDelta}, 4 ticks by default):
     * after a long tick, the game does not jump.
     */
    public float maxGameDelta() {
        return maxGameDelta;
    }

    /** Duration of one tick of the engine, 1 / TPS of its configuration, in seconds. */
    public float fixedDeltaTime() {
        return fixedDeltaTime;
    }

    /** The time of the game at the last tick, in seconds since its start (the end of the setup of the engine). */
    public double currentTime() {
        return game.now();
    }

    /**
     * The real time at the last tick, in seconds since the start of the time of the engine (the end of its setup): 0
     * until its first tick. A {@code double}: precise to the microsecond for decades of play.
     */
    public double realTime() {
        return (currentTime - origin) / NANO_TO_SEC_DOUBLE;
    }

    /** Real time passed since the last tick, in seconds, read from the source now. */
    public float sinceLastTick() {
        return ((float) Math.max(0, clock.getAsLong() - currentTime)) / NANO_TO_SEC;
    }

    // ---- The engine of the current thread ----

    /**
     * Seconds the game of the engine of the current thread moved at its last tick ({@link #deltaTime()}).
     * @throws IllegalStateException outside the thread of an engine
     */
    public static float DeltaTime() {
        return Engine.current().time().deltaTime();
    }

    /**
     * Real duration of the last tick of the engine of the current thread, in seconds.
     * @throws IllegalStateException outside the thread of an engine
     */
    public static float RealDeltaTime() {
        return Engine.current().time().realDeltaTime();
    }

    /**
     * Duration of one tick of the engine of the current thread, in seconds.
     * @throws IllegalStateException outside the thread of an engine
     */
    public static float FixedDeltaTime() {
        return Engine.current().time().fixedDeltaTime();
    }

    /**
     * The time of the game of the engine of the current thread at its last tick, in seconds since its start.
     * @throws IllegalStateException outside the thread of an engine
     */
    public static double CurrentTime() {
        return Engine.current().time().currentTime();
    }

    /**
     * The real time of the engine of the current thread at its last tick, in seconds since the start of its time.
     * @throws IllegalStateException outside the thread of an engine
     */
    public static double RealTime() {
        return Engine.current().time().realTime();
    }

    /**
     * Real time passed since the last tick of the engine of the current thread, in seconds.
     * @throws IllegalStateException outside the thread of an engine
     */
    public static float SinceLastTick() {
        return Engine.current().time().sinceLastTick();
    }

    // ---- Reserved to the engine ----

    // One tick: the real time since the last one becomes the real delta, then the time of the game moves; a source
    // that goes back (a manual one) never moves the real time backward
    private void tick() {
        long passed = Math.max(0, clock.getAsLong() - currentTime);
        realDeltaTime = ((float) passed) / NANO_TO_SEC;
        currentTime += passed;
        game.advance(passed, maxGameDelta, fixedDeltaTime);
    }

    // The time starts again from the clock as it is, at 0: the next tick measures from now, not from what came before
    private void restart() {
        origin = clock.getAsLong();
        currentTime = origin;
        realDeltaTime = 0;
        game.restart();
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
