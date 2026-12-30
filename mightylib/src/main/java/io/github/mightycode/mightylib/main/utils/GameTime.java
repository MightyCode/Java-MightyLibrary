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
 * it. At the start of each frame, the real time since the last tick is kept for the whole frame
 * ({@link #tickFraction()}, {@link IClock#sinceAdvance()}): what moves at each tick is drawn between its two last
 * states ({@link #isInterpolating()}).
 */
public final class GameTime {
    private static final float NANO_TO_SEC = 1_000_000_000.0f;
    private static final double NANO_TO_SEC_DOUBLE = 1_000_000_000.0;

    // Source of the time in nanoseconds: the machine by default, a manual source in the tests
    private LongSupplier clock;

    // The clock when the time started (creation, new clock, end of the setup of the engine), in nanoseconds
    private long origin;

    // The time at the last tick, in nanoseconds: the clock, or behind and ahead of it after a replay, which gives the
    // durations of its ticks
    private long currentTime;

    // The clock at the last tick, in nanoseconds
    private long clockAtTick;

    // Real duration of the last tick, in nanoseconds
    private long lastTickNanos;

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

    // Real seconds since the last tick kept at the start of the frame drawn, 0 outside of a frame
    private float frameSinceTick;
    // During a frame drawn between two states (EngineConfig.setInterpolation, tweak mightylib:render.interpolation)
    private boolean interpolating;
    // The setting of the last frame, kept during the ticks
    private boolean drawsBetweenTicks = true;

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
        public void tick(GameTime time, long realNanos) {
            time.clockAtTick = Math.max(time.clockAtTick, time.clock.getAsLong());
            time.tick(realNanos);
        }

        @Override
        public long lastTickNanos(GameTime time) {
            return time.lastTickNanos;
        }

        @Override
        public MainUtilsAccess.GameClockState gameState(GameTime time) {
            return time.game.state(time.realDeltaTime);
        }

        @Override
        public void setGameState(GameTime time, MainUtilsAccess.GameClockState state) {
            time.game.setState(state);
            time.realDeltaTime = state.realDelta;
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

        @Override
        public void beginFrame(GameTime time, boolean interpolate) {
            time.beginFrame(interpolate);
        }

        @Override
        public void endFrame(GameTime time) {
            time.endFrame();
        }

        @Override
        public boolean drawsBetweenTicks(GameTime time) {
            return time.drawsBetweenTicks;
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

        @Override
        public float sinceAdvance() {
            return frameSinceTick;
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

    /**
     * The ticks of the game a clock moved at the last tick of this time: its delta over the one of the game at the
     * normal speed (the real delta capped to {@link #maxGameDelta()}). 1 at the normal speed, a long tick capped
     * included; 0.5 at half speed; 0 in a pause or a freeze, the part left at the tick a freeze ends. At a tick
     * without real time (the first one): 1, 0 for a paused or frozen clock. To count in ticks of a world, or to move
     * by {@link #fixedDeltaTime()} at its pace.
     */
    public double ticksMoved(IClock clock) {
        float normal = Math.min(realDeltaTime, maxGameDelta);
        if (!(normal > 0f))
            return clock.isRunning() ? 1.0 : 0.0;
        return clock.delta() / (double) normal;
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
        return ((float) Math.max(0, clock.getAsLong() - clockAtTick)) / NANO_TO_SEC;
    }

    /**
     * Whether the frame drawn now places what moves at each tick between its two last states (the bodies, the
     * entities, the camera that follows): during a frame, unless {@code EngineConfig.setInterpolation(false)} or the
     * tweak {@code mightylib:render.interpolation} turns it off. False during a tick and without a frame: the state
     * of the tick is drawn.
     */
    public boolean isInterpolating() {
        return interpolating;
    }

    /**
     * Where the frame drawn now is between the last tick (0) and a whole tick later (1, {@link #fixedDeltaTime()}),
     * by the real time kept at the start of the frame, bounded; 1 when not interpolating ({@link #isInterpolating()}:
     * the state of the tick). For what moves by a tick at each tick, whatever the clock (the camera that follows).
     */
    public float tickFraction() {
        if (!interpolating)
            return 1f;

        return Math.max(0f, Math.min(1f, frameSinceTick / fixedDeltaTime));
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

    /**
     * Where the frame drawn now by the engine of the current thread is between two of its ticks
     * ({@link #tickFraction()}).
     * @throws IllegalStateException outside the thread of an engine
     */
    public static float TickFraction() {
        return Engine.current().time().tickFraction();
    }

    // The seconds a clock of the game passed since the last tick at the frame drawn, at the pace of that tick
    // (IClock.sinceAdvance by default)
    static float SinceAdvance(IClock clock) {
        Engine engine = Engine.currentOrNull();
        if (engine == null || !clock.isRunning())
            return 0f;
        GameTime time = engine.time();
        return (float) (Math.min(time.frameSinceTick, time.maxGameDelta) * time.ticksMoved(clock));
    }

    // ---- Reserved to the engine ----

    // One tick: the real time since the last one becomes the real delta, then the time of the game moves; a source
    // that goes back (a manual one) never moves the real time backward
    private void tick() {
        long passed = Math.max(0, clock.getAsLong() - clockAtTick);
        clockAtTick += passed;
        tick(passed);
    }

    private void tick(long passed) {
        endFrame();
        lastTickNanos = passed;
        realDeltaTime = ((float) passed) / NANO_TO_SEC;
        currentTime += passed;
        game.advance(passed, maxGameDelta, fixedDeltaTime);
    }

    // The real time since the last tick kept for the frame (the time of the game capped as its delta)
    private void beginFrame(boolean interpolate) {
        frameSinceTick = sinceLastTick();
        interpolating = interpolate;
        drawsBetweenTicks = interpolate;
        game.setFrameSeconds(Math.min(frameSinceTick, maxGameDelta));
    }

    private void endFrame() {
        frameSinceTick = 0;
        interpolating = false;
        game.setFrameSeconds(0);
    }

    // The time starts again from the clock as it is, at 0: the next tick measures from now, not from what came before
    private void restart() {
        origin = clock.getAsLong();
        currentTime = origin;
        clockAtTick = origin;
        lastTickNanos = 0;
        realDeltaTime = 0;
        game.restart();
        endFrame();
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
