package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongSupplier;

/*
 * The loop of a thread: it runs each of its engines at its own TPS and FPS, one engine at a time. A turn sets up the
 * engines added since the previous turn, then runs the tick or the frame that is due of each engine (a tick first, as
 * the loop of one engine), then sleeps until the nearest one. An engine that stops (window closed, exit, exception) is
 * shut down and its future completed with its status; an exception of an engine stops this engine only. The loop ends
 * with its last engine.
 */
final class EngineLoop {
    static final double NANO_IN_SECOND = 1_000_000_000.0;
    // The sleep is a share of the time left: Thread.sleep may last longer than asked
    private static final double SLEEP_SHARE = 0.7;

    // An engine run by the loop: an Engine (EngineEntry), or a fake in the tests without GLFW
    interface ILoopEntry {
        // ListError.NO_ERROR, or the error that prevents the start
        int setup();

        // Nanoseconds between two ticks, two frames
        double tickTime();

        double frameTime();

        // A window that stops the engine was closed, or a scene asked to exit
        boolean isStopped();

        // The status of an engine stopped without error: the one asked by a scene, or ListError.NO_ERROR
        int exitStatus();

        // The CPU time spent (nanoseconds)
        long tick();

        long frame(long deadline);

        // The counters of the second that ended
        void secondEnded(int frames, int ticks, long frameNanos, long tickNanos);

        // Frees everything, returns the status
        int shutdown(int status);

        // Shown in the errors
        String name();
    }

    // Sleeps the given milliseconds; replaced in the tests
    interface ISleeper {
        void sleep(long milliseconds) throws InterruptedException;
    }

    private static final class Running {
        final ILoopEntry entry;
        final CompletableFuture<Integer> exit;
        // Nanoseconds of the clock at the end of its setup, from which its steps are counted
        long start;
        double lastTick;
        double lastFrame;
        double lastSecond;
        int ticks;
        int frames;
        long tickNanos;
        long frameNanos;

        Running(ILoopEntry entry, CompletableFuture<Integer> exit) {
            this.entry = entry;
            this.exit = exit;
        }
    }

    // The loop of the current thread, while it runs
    private static final ThreadLocal<EngineLoop> CURRENT = new ThreadLocal<>();

    private final LongSupplier clock;
    private final ISleeper sleeper;
    private final Thread thread;
    // Added by launch, set up at the start of the next turn
    private final List<Running> added = new ArrayList<>();
    private final List<Running> running = new ArrayList<>();

    EngineLoop(LongSupplier clock, ISleeper sleeper) {
        this.clock = clock;
        this.sleeper = sleeper;
        thread = Thread.currentThread();
    }

    // The loop running on the current thread, null without
    static EngineLoop currentOrNull() {
        return CURRENT.get();
    }

    /*
     * The entry is set up at the start of the next turn, then run until it stops. On the thread of the loop only, also
     * before the loop runs. The future is completed on this thread with the status of the entry.
     */
    CompletableFuture<Integer> launch(ILoopEntry entry) {
        if (Thread.currentThread() != thread)
            throw new IllegalStateException("An engine is launched on the thread of its loop \"" + thread.getName()
                    + "\", not on \"" + Thread.currentThread().getName() + "\"");

        CompletableFuture<Integer> exit = new CompletableFuture<>();
        added.add(new Running(entry, exit));
        return exit;
    }

    // Runs the turns until no entry is left
    void run() {
        if (CURRENT.get() != null)
            throw new IllegalStateException("A loop already runs on this thread (" + thread.getName()
                    + "): add an engine to it by MainLoop.launch");

        CURRENT.set(this);
        try {
            while (!added.isEmpty() || !running.isEmpty())
                turn();
        } finally {
            CURRENT.remove();
        }
    }

    // One turn: the setup of the entries added, one step of each, then the sleep until the nearest one
    void turn() {
        setUpAdded();

        double nearest = Double.MAX_VALUE;
        for (int i = 0; i < running.size(); ++i) {
            Running engine = running.get(i);
            double left = step(engine);
            if (left < 0) {
                running.remove(i--);
                continue;
            }
            nearest = Math.min(nearest, left);
        }

        if (running.isEmpty() || !added.isEmpty())
            return;

        double milliseconds = nearest / 1e6 * SLEEP_SHARE;
        if (milliseconds > 1) {
            try {
                sleeper.sleep((long) milliseconds);
            } catch (InterruptedException e) {
                // Nothing interrupts the main thread on purpose: the loop goes on with the next turn
                Logger.Warn(Logger.CATEGORY_ENGINE, "Main loop sleep interrupted");
            }
        }
    }

    private void setUpAdded() {
        // Those added by a setup of this turn wait for the next one
        List<Running> toSetUp = new ArrayList<>(added);
        added.clear();
        for (Running engine : toSetUp) {
            int status;
            try {
                status = engine.entry.setup();
            } catch (RuntimeException | Error e) {
                uncaught(engine, e);
                continue;
            }
            if (status != ListError.NO_ERROR) {
                finish(engine, status);
                continue;
            }
            engine.start = clock.getAsLong();
            running.add(engine);
        }
    }

    // The tick or the frame due, if any; returns the nanoseconds until the next one, negative once the entry is done
    private double step(Running engine) {
        ILoopEntry entry = engine.entry;
        try {
            if (entry.isStopped()) {
                finish(engine, entry.exitStatus());
                return -1;
            }

            double tickTime = entry.tickTime();
            double frameTime = entry.frameTime();
            long now = clock.getAsLong() - engine.start;
            if (now - engine.lastTick >= tickTime) {
                engine.tickNanos += entry.tick();
                ++engine.ticks;
                while (now - engine.lastTick >= tickTime)
                    engine.lastTick += tickTime;
            } else if (now - engine.lastFrame >= frameTime) {
                engine.frameNanos += entry.frame(engine.start + (long) (engine.lastTick + tickTime));
                ++engine.frames;
                while (now - engine.lastFrame >= frameTime)
                    engine.lastFrame += frameTime;
            }

            if (now - engine.lastSecond >= NANO_IN_SECOND) {
                entry.secondEnded(engine.frames, engine.ticks, engine.frameNanos, engine.tickNanos);
                engine.ticks = engine.frames = 0;
                engine.tickNanos = engine.frameNanos = 0;
                engine.lastSecond += NANO_IN_SECOND;
            }

            return Math.max(0, Math.min(tickTime - (now - engine.lastTick), frameTime - (now - engine.lastFrame)));
        } catch (RuntimeException | Error e) {
            uncaught(engine, e);
            return -1;
        }
    }

    // Shuts the engine down with the status, then completes its future
    private void finish(Running engine, int status) {
        int exit;
        try {
            exit = engine.entry.shutdown(status);
        } catch (RuntimeException | Error e) {
            Logger.Error(Logger.CATEGORY_ENGINE, "Uncaught exception in the shutdown of " + engine.entry.name(), e);
            exit = ListError.UNCAUGHT_EXCEPTION;
        }
        engine.exit.complete(exit);
    }

    // An exception of this engine stops it only: an ERROR of the channel, then its shutdown
    private void uncaught(Running engine, Throwable e) {
        Logger.Error(Logger.CATEGORY_ENGINE, "Uncaught exception on the main thread of " + engine.entry.name()
                + ", the engine stops", e);
        finish(engine, ListError.UNCAUGHT_EXCEPTION);
    }

    // Engines added or running
    int engines() {
        return added.size() + running.size();
    }
}
