package io.github.mightycode.mightylib.main.utils.internal;

import io.github.mightycode.mightylib.main.utils.EngineStats;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

import java.util.List;
import java.util.function.LongSupplier;

/** The access of the engine to the members of the package main.utils reserved to it (AccessSlot). */
public final class MainUtilsAccess {
    private MainUtilsAccess() {}

    public interface ITimeAccess {
        // The time of a new engine, started now from the clock (nanoseconds)
        GameTime create(LongSupplier clock, float fixedDeltaTime);

        // One tick of the engine: the real time since the last one becomes the real delta, then the game moves
        void tick(GameTime time);

        // One tick of this real duration, whatever the clock says (a replay)
        void tick(GameTime time, long realNanos);

        // Real duration of the last tick, exact (GameTime.realDeltaTime is rounded)
        long lastTickNanos(GameTime time);

        // The clock of the game as it is, to give it back later (without its children, which follow it)
        GameClockState gameState(GameTime time);

        void setGameState(GameTime time, GameClockState state);

        // 1 / TPS of the configuration, set by the setup
        void setFixedDeltaTime(GameTime time, float seconds);

        // At the end of the setup: the first tick measures from there, not from the creation of the engine
        void restart(GameTime time);

        // Longest delta of the game for one tick, in seconds
        void setMaxGameDelta(GameTime time, float seconds);

        // The start of a frame: the real time since the last tick kept for the whole frame, and whether what moves is
        // drawn between its two last states
        void beginFrame(GameTime time, boolean interpolate);

        // The end of the drawing of a frame: back to the state of the tick
        void endFrame(GameTime time);

        // Whether the last frame drew what moves between its two last states (true before the first one), during a
        // tick too
        boolean drawsBetweenTicks(GameTime time);
    }

    /** The time of the game at one moment, for a replay. */
    public static final class GameClockState {
        public final double now;
        public final float delta;
        public final float realDelta;
        public final float scale;
        public final long freezeNanos;
        public final int steps;
        private final List<Identifier> pauses;

        public GameClockState(double now, float delta, float realDelta, float scale, long freezeNanos, int steps,
                              List<Identifier> pauses) {
            this.now = now;
            this.delta = delta;
            this.realDelta = realDelta;
            this.scale = scale;
            this.freezeNanos = freezeNanos;
            this.steps = steps;
            this.pauses = List.copyOf(pauses);
        }

        public List<Identifier> pauses() { return pauses; }
    }

    public interface IStatsAccess {
        // The counters of a new engine
        EngineStats create();

        // After each frame: frameStart is System.nanoTime at its start, workNanos its CPU time before the swap
        void endFrame(EngineStats stats, long frameStart, long workNanos);

        // The buffer swap: waits for the GPU (vsync, uploads still processed by the driver)
        void endSwap(EngineStats stats, long swapNanos);

        // After each tick
        void endTick(EngineStats stats, long workNanos);

        // Once per second: the counters of the second become the values read
        void endSecond(EngineStats stats, int frames, int ticks, long frameNanos, long tickNanos);

        // Around the display of the windows (Engine.displayWindows)
        void countRenderNanos(EngineStats stats, long nanos);

        // After the display of the windows, once a GPU time is known: the last one of every window, added
        void countFrameGpuNanos(EngineStats stats, long nanos);

        // At the start of each frame: the geometries of SVG files built and the nearest levels drawn during the last
        // frame, the bytes of the cache
        void countSVGGeometries(EngineStats stats, int builds, int nearestDraws, long cacheBytes);

        // The rows of the SVG gradient table: held by the cache, capacity of its textures, their bytes
        void countSVGGradients(EngineStats stats, int rows, int capacity, long bytes);

        // The instance geometries of the SVG renderers: ranges and bytes held, builds of the previous frame and their
        // milliseconds
        void countSVGInstances(EngineStats stats, int ranges, long bytes, int rebuilds, double rebuildMs);

        // The regions of the SVG files zoomed deep: held (built, building or failed), published the previous frame
        void countSVGRegions(EngineStats stats, int regions, int builds);

        // At the start of each frame: the players of SVG animations alive, those running, the animations evaluated
        // during the last frame
        void countSVGAnimations(EngineStats stats, int players, int running, int evaluated);

        // At the start of each frame: the SVG images made into textures during the last frame, their pixels, the draws
        // in vector while an image waits; the pages of the atlas and the bytes of its textures
        void countSVGTextures(EngineStats stats, int rasterized, long pixels, int fallbacks, int pages, long gpuBytes);

        // At the start of each frame: the groups of 2D particles and the particles alive; those drawn, not born for
        // want of place and the nanoseconds of the simulation since the last frame
        void countParticles(EngineStats stats, int groups, int alive, int drawn, long refused, long simulationNanos);

        // The shared geometry of the 2D batch: ranges held, bytes used, bytes of its buffers
        void countSharedGeometry(EngineStats stats, int ranges, long usedBytes, long capacityBytes);
    }

    private static final AccessSlot<ITimeAccess> TIME = new AccessSlot<>(GameTime.class);
    private static final AccessSlot<IStatsAccess> STATS = new AccessSlot<>(EngineStats.class);

    public static ITimeAccess time() { return TIME.get(); }

    public static void setTime(ITimeAccess access) { TIME.set(access); }

    public static IStatsAccess stats() { return STATS.get(); }

    public static void setStats(IStatsAccess access) { STATS.set(access); }
}
