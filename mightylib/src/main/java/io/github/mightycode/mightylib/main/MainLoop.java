package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.graphics.text.internal.TextAccess;
import io.github.mightycode.mightylib.main.internal.FrameEvent;
import io.github.mightycode.mightylib.main.internal.TickEvent;
import io.github.mightycode.mightylib.main.utils.EngineStats;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.scenes.ISceneManager;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.function.IntSupplier;

/**
 * The entry point of a game: runs the engine with its configuration until the game ends, and returns its exit code
 * (ListError).
 */
public final class MainLoop {
    private final static float NANO_IN_SECOND = 1000000000.0f;

    // Deadline of the loading queues: the frame deadline under a loading screen, a share of the frame from now otherwise
    static long loadingDeadline(long now, long frameDeadline, double frameTime, float inGameShare, boolean loadingScreen) {
        if (loadingScreen)
            return frameDeadline;

        return Math.min(frameDeadline, now + (long) (frameTime * inGameShare));
    }

    private MainLoop() {}

    /**
     * Run the engine until the window is closed or a scene asks to exit, then free everything.
     * The JVM is not stopped: the application decides what to do with the returned status.
     *
     * @return ListError.NO_ERROR, a ListError start failure, or the status given by the scene
     */
    public static int run(EngineConfig config) {
        Engine engine = new Engine(config);

        // Each step activates the engine (bound to the thread, current view outside the scenes)
        return guarded(engine, () -> {
            int setupStatus = engine.setup();
            return setupStatus != ListError.NO_ERROR ? setupStatus : loop(engine);
        });
    }

    // Runs the setup and the loop, then the shutdown even when they throw: the exception is an ERROR of the Logger
    // channel and the status ListError.UNCAUGHT_EXCEPTION. Called by run and by the tests.
    static int guarded(Engine engine, IntSupplier setupAndLoop) {
        int status;
        try {
            status = setupAndLoop.getAsInt();
        } catch (RuntimeException | Error e) {
            Logger.Error(Logger.CATEGORY_ENGINE, "Uncaught exception on the main thread, the engine stops", e);
            status = ListError.UNCAUGHT_EXCEPTION;
        }
        return engine.shutdown(status);
    }

    // One tick: time, then update of the engine, with the engine activated and its main window bound. Returns the CPU
    // time spent (nanoseconds). Called by the loop and by the test kit, so that both run the same code.
    static long tick(Engine engine) {
        try (Engine.Activation ignored = engine.activate()) {
            engine.bindMainWindow();
            return tickActivated(engine);
        }
    }

    private static long tickActivated(Engine engine) {
        TickEvent tickEvent = new TickEvent();
        tickEvent.begin();
        long tickStart = System.nanoTime();
        MainUtilsAccess.time().tick(engine.time());
        engine.update();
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
        double frameTime = NANO_IN_SECOND / config.getFps();

        FrameEvent frameEvent = new FrameEvent();
        frameEvent.begin();
        long frameStart = System.nanoTime();
        // Without window (Engine.setupHeadless): no display, the GL elements stay in the sink
        boolean windowed = !engine.isHeadless();
        TextAccess.drawnTexts().beginFrame(engine.drawnTexts());
        if (windowed) {
            long renderStart = System.nanoTime();
            engine.displayWindows();
            MainUtilsAccess.stats().countRenderNanos(engine.stats(), System.nanoTime() - renderStart);

            // What follows (loading queues, main thread tasks, screenshots) works in the main window
            engine.contexts().requireMainWindow().getWindow().bindWindow();
        }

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

    // Return the status of the end of the loop
    @SuppressWarnings("BusyWait")
    private static int loop(Engine engine) {
        EngineConfig config = engine.config();
        ISceneManager sceneManager = engine.sceneManager();
        EngineStats stats = engine.stats();

        double tickTime = NANO_IN_SECOND / config.getTps();
        double frameTime = NANO_IN_SECOND / config.getFps();

        // Set loop parameters
        int ticks = 0;
        int frames = 0;

        // CPU time spent in update and display, to measure optimizations independently of the FPS cap
        long tickNanos = 0;
        long frameNanos = 0;

        double lastTick = 0.0;
        double lastFrame = 0.0;
        double lastSecond = 0.0;

        long start = System.nanoTime();

        Window window = engine.contexts().requireMainWindow().getWindow();

        while (!engine.isStopRequested() && !sceneManager.isExitRequested()) {
            long now = System.nanoTime() - start;
            if (now - lastTick >= tickTime) {
                tickNanos += tick(engine);
                ++ticks;

                while (now - lastTick >= tickTime)
                    lastTick += tickTime;
            } else if (now - lastFrame >= frameTime) {
                frameNanos += frame(engine, start + (long) (lastTick + tickTime));
                ++frames;
                while (now - lastFrame >= frameTime)
                    lastFrame += frameTime;
            }

            if (now - lastSecond >= NANO_IN_SECOND) {
                MainUtilsAccess.stats().endSecond(stats, frames, ticks, frameNanos, tickNanos);

                if (config.getMode() == EEngineMode.DEBUG) {
                    window.setTitle(String.format("%s | FPS:%d; TPS:%d | Frame: %.2f ms; Tick: %.2f ms",
                            config.getProjectName(), stats.getFps(), stats.getTps(),
                            stats.getFrameMs(), stats.getTickMs()));
                }

                ticks = frames = 0;
                tickNanos = frameNanos = 0;
                lastSecond += NANO_IN_SECOND;
            }

            double remaining = Math.min(tickTime - (now - lastTick), frameTime - (now - lastFrame)) / 1e6 * 0.7f;
            if (remaining > 1) {
                try {
                    Thread.sleep((long)remaining);
                } catch (InterruptedException e) {
                    // Nothing interrupts the main thread on purpose: the loop goes on with the next frame
                    Logger.Warn(Logger.CATEGORY_ENGINE, "Main loop sleep interrupted");
                }
            }
        }

        return sceneManager.isExitRequested() ? sceneManager.getExitStatus() : ListError.NO_ERROR;
    }
}
