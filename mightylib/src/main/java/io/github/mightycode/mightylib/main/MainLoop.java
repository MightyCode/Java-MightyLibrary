package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.graphics.particles.internal.ParticleSystems;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.SharedGeometryBuffers;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGAnimationRegistry;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometryCache;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTextureCache;
import io.github.mightycode.mightylib.graphics.text.internal.TextAccess;
import io.github.mightycode.mightylib.main.internal.FrameEvent;
import io.github.mightycode.mightylib.main.internal.TickEvent;
import io.github.mightycode.mightylib.main.utils.EngineStats;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.replay.internal.ReplaysAccess;
import io.github.mightycode.mightylib.saves.internal.SavesAccess;
import io.github.mightycode.mightylib.scenes.ISceneManager;
import io.github.mightycode.mightylib.tweaks.BoolTweak;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.LogFile;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

/**
 * The entry point of a game: runs the engine with its configuration until the game ends, and returns its exit code
 * (ListError).
 */
public final class MainLoop {
    // Turns off the drawing between two ticks in a game that runs (EngineConfig.setInterpolation), to compare
    private static final BoolTweak INTERPOLATION = Tweaks.boolValue("mightylib:render.interpolation", true)
            .describe("Draws what moves between its two last ticks (off: the state of the tick)");

    // Deadline of the loading queues: the frame deadline under a loading screen, a share of the frame from now otherwise
    static long loadingDeadline(long now, long frameDeadline, double frameTime, float inGameShare, boolean loadingScreen) {
        if (loadingScreen)
            return frameDeadline;

        return Math.min(frameDeadline, now + (long) (frameTime * inGameShare));
    }

    // Nanoseconds of a frame: the frames per second of the configuration, or the refresh rate of the screen
    // (EngineConfig.SCREEN_RATE; the ticks per second when the screen is unknown)
    static double FrameNanos(int fps, int screenRate, int tps) {
        int rate = fps != EngineConfig.SCREEN_RATE ? fps : screenRate > 0 ? screenRate : tps;
        return EngineLoop.NANO_IN_SECOND / rate;
    }

    private static double FrameNanos(Engine engine) {
        EngineConfig config = engine.config();
        return FrameNanos(config.getFps(), engine.screenRate(), config.getTps());
    }

    private MainLoop() {}

    /**
     * Runs the engine until the window is closed or a scene asks to exit, then frees everything. The thread becomes the
     * thread of a loop that runs every engine added to it by {@link #launch}, each at its own TPS and FPS; it returns once
     * the last engine of the loop stopped. An engine with windows runs on the GLFW thread of the process: the thread of
     * the first one.
     * The JVM is not stopped: the application decides what to do with the returned status.
     * When this engine failed, a packaged game tells it to its player before run returns
     * ({@link EngineConfig#setFailureHandler}).
     * An interruption of the thread stops every engine of the loop, as a closing does ({@link ListError#INTERRUPTED});
     * the interrupted status is set again when run returns.
     * The end of the JVM (Ctrl+C, SIGTERM, System.exit called by another thread) stops them too, and waits for the
     * saves of the player. System.exit called by the game on this thread only waits for the saves: a scene asks its
     * scene manager to exit instead.
     *
     * @return ListError.NO_ERROR, a ListError start failure, ListError.UNCAUGHT_EXCEPTION, ListError.INTERRUPTED, or
     * the status given by a scene of this engine (not of the others)
     * @throws IllegalStateException when a loop already runs on this thread: use launch there
     */
    public static int run(EngineConfig config) {
        return run(new Engine(config));
    }

    // An engine prepared before its setup (tests: hidden windows, silent sound)
    static int run(Engine engine) {
        if (EngineLoop.currentOrNull() != null)
            throw new IllegalStateException("A loop already runs on this thread (" + Thread.currentThread().getName()
                    + "): add the engine to it by MainLoop.launch");

        EngineEntry entry = new EngineEntry(engine);
        int status = run(entry);
        // After the loop: no window hides the message, the log file is complete
        if (entry.failure != null)
            Report(engine.config(), entry.failure);
        return status;
    }

    // The failure told to the player, when the configuration asks for it; a handler that fails changes nothing
    private static void Report(EngineConfig config, EngineFailure failure) {
        if (!config.isErrorDialog())
            return;

        try {
            config.getFailureHandler().failed(failure);
        } catch (RuntimeException | Error e) {
            Logger.LogException("The failure handler of " + failure.projectName() + " failed", e);
        }
    }

    // The loop of an entry, stopped by the end of the JVM (tests: an engine without window)
    static int run(EngineLoop.ILoopEntry entry) {
        EngineLoop loop = new EngineLoop(System::nanoTime, Thread::sleep);
        CompletableFuture<Integer> exit = loop.launch(entry);
        try (JvmExitHook ignored = JvmExitHook.Install(loop)) {
            loop.run();
        }
        return exit.join();
    }

    /**
     * Adds an engine to the loop of the current thread (a scene, a command or a task of an engine run by
     * {@link #run}). Its setup runs at the next turn of the loop, on this thread: the loading of its start blocks the
     * other engines of the loop meanwhile. An exception of this engine stops it only; the loop ends with its last
     * engine. A game that wants to stop the engines it launched does it itself (from its shutdown hooks, for example).
     *
     * @return completed on this thread with the exit status of the engine (see run); ListError.INTERRUPTED when an
     * interruption of the thread stopped the loop, also for an engine never set up because of it
     * @throws IllegalStateException when no loop runs on this thread: start the first engine by MainLoop.run
     */
    public static CompletableFuture<Integer> launch(EngineConfig config) {
        return launch(new Engine(config));
    }

    static CompletableFuture<Integer> launch(Engine engine) {
        EngineLoop loop = EngineLoop.currentOrNull();
        if (loop == null)
            throw new IllegalStateException("No engine loop runs on this thread (" + Thread.currentThread().getName()
                    + "): start the first engine by MainLoop.run, then launch the others from its thread");

        return loop.launch(new EngineEntry(engine));
    }

    // One tick: time, then update of the engine, with the engine activated and its main window bound. Returns the CPU
    // time spent (nanoseconds). Called by the loop and by the test kit, so that both run the same code.
    static long tick(Engine engine) {
        try (Engine.Activation ignored = engine.activate()) {
            engine.bindMainWindow();
            long work = tickActivated(engine);
            while (ReplaysAccess.replays().isTickDue(engine.replays(), work) && !engine.isStopRequested())
                work += tickActivated(engine);
            return work;
        }
    }

    private static long tickActivated(Engine engine) {
        TickEvent tickEvent = new TickEvent();
        tickEvent.begin();
        long tickStart = System.nanoTime();
        long replayed = ReplaysAccess.replays().beginTick(engine.replays());
        if (replayed < 0)
            MainUtilsAccess.time().tick(engine.time());
        else
            MainUtilsAccess.time().tick(engine.time(), replayed);
        if (!engine.time().game().isPaused())
            SavesAccess.saves().tick(engine.saves(), engine.time().realDeltaTime());
        engine.update();
        ReplaysAccess.replays().endTick(engine.replays());
        long tickWork = System.nanoTime() - tickStart;
        MainUtilsAccess.stats().endTick(engine.stats(), tickWork);
        tickEvent.commit();
        return tickWork;
    }

    // One frame (headless: no display, no GL, no swap): display, then loading queues, main thread tasks and GL elements until the deadline
    // (System.nanoTime, at most one frame from now), then buffer swap. Returns the CPU time spent before the swap.
    // With the engine activated and its main window bound. Called by the loop and by the test kit, so that both run the
    // same code.
    static long frame(Engine engine, long deadline) {
        try (Engine.Activation ignored = engine.activate()) {
            engine.bindMainWindow();
            return frameActivated(engine, deadline);
        }
    }

    private static long frameActivated(Engine engine, long deadline) {
        EngineConfig config = engine.config();
        double frameTime = FrameNanos(engine);

        FrameEvent frameEvent = new FrameEvent();
        frameEvent.begin();
        long frameStart = System.nanoTime();
        // Without window (Engine.setupHeadless): no display, the GL elements stay in the sink
        boolean windowed = !engine.isHeadless();
        // The real time since the last tick is kept for the whole frame: every drawing places what moves alike
        MainUtilsAccess.time().beginFrame(engine.time(), config.isInterpolation() && INTERPOLATION.get());
        TextAccess.drawnTexts().beginFrame(engine.drawnTexts());
        SVGGeometryCache svgGeometries = engine.svgGeometries();
        svgGeometries.beginFrame();
        MainUtilsAccess.stats().countSVGGeometries(engine.stats(), svgGeometries.lastFrameBuilds(),
                svgGeometries.lastFrameNearest(), svgGeometries.bytes());
        MainUtilsAccess.stats().countSVGGradients(engine.stats(), svgGeometries.gradientRows().rowCount(),
                svgGeometries.gradientRows().capacity(), svgGeometries.gradientRows().bytes());
        MainUtilsAccess.stats().countSVGInstances(engine.stats(), svgGeometries.instanceRanges(),
                svgGeometries.instanceBytes(), svgGeometries.lastFrameInstanceBuilds(),
                svgGeometries.lastFrameInstanceMillis());
        MainUtilsAccess.stats().countSVGRegions(engine.stats(), svgGeometries.regionCount(),
                svgGeometries.lastFrameRegionBuilds());
        SVGAnimationRegistry svgAnimations = svgGeometries.animations();
        MainUtilsAccess.stats().countSVGAnimations(engine.stats(), svgAnimations.playerCount(),
                svgAnimations.runningCount(), svgAnimations.lastFrameEvaluated());
        SVGTextureCache svgTextures = engine.svgTextures();
        svgTextures.beginFrame();
        MainUtilsAccess.stats().countSVGTextures(engine.stats(), svgTextures.lastFrameRasterized(),
                svgTextures.lastFramePixels(), svgTextures.lastFrameFallbacks(), svgTextures.pageCount(),
                svgTextures.gpuBytes());
        ParticleSystems.of(engine).takeFrame(engine.stats());
        if (windowed) {
            SharedGeometryBuffers sharedGeometry = engine.sharedGeometryBuffers();
            MainUtilsAccess.stats().countSharedGeometry(engine.stats(), sharedGeometry.rangeCount(),
                    sharedGeometry.usedBytes(), sharedGeometry.capacityBytes());
            long renderStart = System.nanoTime();
            // The SVG images asked by the last frame, made before any view draws (outside of the batches)
            svgTextures.rasterize();
            engine.displayWindows();
            MainUtilsAccess.stats().countRenderNanos(engine.stats(), System.nanoTime() - renderStart);

            // What follows (loading queues, main thread tasks, screenshots) works in the main window
            engine.contexts().requireMainWindow().getWindow().bindWindow();
        }

        // The loading and the tasks of the main thread read the state of the tick
        MainUtilsAccess.time().endFrame(engine.time());

        // GL elements are sent with the time left in this frame, before the next tick or frame.
        // No tick is due now (the tick branch would have run), at least one step is done anyway.
        long frameDeadline = Math.min(deadline, frameStart + (long) frameTime);
        // The loading uses the whole frame under a loading screen, a share of it while the scene is displayed.
        // Every queue does at least one step, so the loading always progresses; the main thread tasks
        // (posted by any code, not only the loading) keep the whole frame.
        long loadingDeadline = loadingDeadline(System.nanoTime(), frameDeadline, frameTime,
                config.getInGameLoadingShare(), engine.isAnySceneLoading());

        engine.resources().processUntil(loadingDeadline);
        engine.mainThread().process(frameDeadline);
        if (windowed)
            engine.glResources().process(loadingDeadline);

        // Measured before the buffer swap, which can wait for the GPU
        long frameWork = System.nanoTime() - frameStart;
        MainUtilsAccess.stats().endFrame(engine.stats(), frameStart, frameWork);
        frameEvent.commit();

        if (windowed) {
            long swapStart = System.nanoTime();
            engine.swapWindows();
            MainUtilsAccess.stats().endSwap(engine.stats(), System.nanoTime() - swapStart);
        }
        return frameWork;
    }

    // An engine of the loop: the steps of MainLoop, its exit status, its debug title once a second
    private static final class EngineEntry implements EngineLoop.ILoopEntry {
        private final Engine engine;
        private final double tickTime;
        // Null while it did not fail
        private EngineFailure failure;

        EngineEntry(Engine engine) {
            this.engine = engine;
            tickTime = EngineLoop.NANO_IN_SECOND / engine.config().getTps();
        }

        @Override
        public int setup() {
            int status = engine.setup();
            if (status == ListError.NO_ERROR)
                engine.readScreenRate();
            return status;
        }

        @Override
        public double tickTime() { return tickTime; }

        // The screen of the main window read each second (EngineConfig.SCREEN_RATE)
        @Override
        public double frameTime() { return FrameNanos(engine); }

        @Override
        public boolean isStopped() {
            return engine.isStopRequested() || engine.sceneManager().isExitRequested();
        }

        @Override
        public int exitStatus() {
            ISceneManager sceneManager = engine.sceneManager();
            return sceneManager.isExitRequested() ? sceneManager.getExitStatus() : ListError.NO_ERROR;
        }

        @Override
        public long tick() { return MainLoop.tick(engine); }

        @Override
        public long frame(long deadline) { return MainLoop.frame(engine, deadline); }

        @Override
        public void secondEnded(int frames, int ticks, long frameNanos, long tickNanos) {
            EngineStats stats = engine.stats();
            MainUtilsAccess.stats().endSecond(stats, frames, ticks, frameNanos, tickNanos);
            if (engine.config().getFps() == EngineConfig.SCREEN_RATE)
                engine.readScreenRate();

            EngineConfig config = engine.config();
            if (config.getMode() == EEngineMode.DEBUG) {
                String replay = ReplaysAccess.replays().title(engine.replays());
                engine.contexts().requireMainWindow().getWindow().setTitle(String.format(
                        "%s | FPS:%d; TPS:%d | Frame: %.2f ms; Tick: %.2f ms%s", config.getProjectName(),
                        stats.getFps(), stats.getTps(), stats.getFrameMs(), stats.getTickMs(),
                        replay.isEmpty() ? "" : " | " + replay));
            }
        }

        // Before the shutdown, which closes the log file
        @Override
        public void failed(int status, Throwable error) {
            engine.setFailed();
            LogFile logFile = engine.logFile();
            // Null: the start failed before them
            Path replay = engine.replays() == null ? null
                    : ReplaysAccess.replays().failed(engine.replays(), error);
            failure = new EngineFailure(name(), status, error, logFile == null ? null : logFile.path(), replay);
        }

        @Override
        public int shutdown(int status) { return engine.shutdown(status); }

        @Override
        public String name() { return engine.config().getProjectName(); }
    }
}
