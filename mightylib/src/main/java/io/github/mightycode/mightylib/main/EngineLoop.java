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
 * An interruption of the thread stops the whole loop: the thread belongs to the application, which asks the loop to
 * stop. It is seen at the start of a turn, before each setup and each step, and in the sleep; every engine running is
 * then shut down with ListError.INTERRUPTED (its own status if it asked to stop already), in order, and those added but
 * not set up yet (also by a shutdown) are completed with it without setup. The flag is cleared during the shutdowns and
 * set again when run returns.
 * requestStop asks for the same stop from another thread (JvmExitHook), without the flag of the thread: an interruption
 * would cut a wait of a shutdown already running (the last writes of the player), or a file read by the game.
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

        // The engine stops by itself: its setup returned this error, or threw, as a step can (UNCAUGHT_EXCEPTION and
        // the exception, else null). Once at most, just before the shutdown; not for a stop that was asked, whose exit
        // status may be any number
        default void failed(int status, Throwable error) {}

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
    // The thread was interrupted: its flag, cleared during the shutdowns, is set again by run
    private boolean interrupted;
    // Asked by another thread: seen where an interruption is, but not in the sleep (shorter than a step)
    private volatile boolean stopRequested;
    // The stop asked was seen: everything stops, nothing is set up any more. Written by the thread of the loop
    private volatile boolean stopping;
    // An engine is being shut down, whatever stopped it. Written by the thread of the loop
    private volatile boolean freeing;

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

    // Stops everything at the next step, as an interruption of the thread does. From any thread
    void requestStop() { stopRequested = true; }

    // Whether the loop saw that it must stop, or shuts an engine down. From any thread
    boolean isStopping() { return stopping || freeing; }

    Thread thread() { return thread; }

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
            // The interruption belongs to the code that owns the thread: given back, even when an exception escapes
            if (interrupted)
                Thread.currentThread().interrupt();
        }
    }

    // One turn: the setup of the entries added, one step of each, then the sleep until the nearest one
    void turn() {
        if (stopsOnRequest())
            return;

        setUpAdded();

        double nearest = Double.MAX_VALUE;
        for (int i = 0; i < running.size(); ++i) {
            // Raised by a setup or by the step of a previous engine: the next ones do not run their step of this turn
            if (stopsOnRequest())
                return;

            Running engine = running.get(i);
            double left = step(engine);
            if (left < 0) {
                running.remove(i--);
                continue;
            }
            nearest = Math.min(nearest, left);
        }

        // Raised by the step of the last engine: seen here, a busy loop may never sleep
        if (stopsOnRequest())
            return;

        if (running.isEmpty() || !added.isEmpty())
            return;

        double milliseconds = nearest / 1e6 * SLEEP_SHARE;
        if (milliseconds > 1) {
            try {
                sleeper.sleep((long) milliseconds);
            } catch (InterruptedException e) {
                // The flag is cleared by the exception: noted here, set again by run
                interrupted = true;
                stopAll();
            }
        }
    }

    private boolean isStopAsked() {
        return stopping || stopRequested || thread.isInterrupted();
    }

    // Stops everything if the thread was interrupted or the stop requested; returns whether it did
    private boolean stopsOnRequest() {
        if (!isStopAsked())
            return false;

        stopAll();
        return true;
    }

    /*
     * The stop asked by an interruption or by requestStop: every engine running shut down with ListError.INTERRUPTED
     * (its own status if it asked to stop already), in order, then the engines added and not set up yet (also by a
     * shutdown hook that launches one) completed without setup. The flag is cleared during the shutdowns, whose waits
     * must not be cut short; run sets it again.
     */
    private void stopAll() {
        interrupted |= Thread.interrupted();
        if (!stopping) {
            stopping = true;
            Logger.Info(Logger.CATEGORY_ENGINE, (interrupted ? "Main loop interrupted" : "The JVM exits")
                    + ": stopping its " + engines() + " engine(s)");
        }

        while (!running.isEmpty() || !added.isEmpty()) {
            // Also an interruption received during the previous shutdown: the loop already stops
            interrupted |= Thread.interrupted();
            if (!running.isEmpty())
                finishInterrupted(running.remove(0));
            else
                added.remove(0).exit.complete(ListError.INTERRUPTED);
        }
        interrupted |= Thread.interrupted();
    }

    // An engine that asked to stop before the interruption (exit, window closed) keeps its status
    private void finishInterrupted(Running engine) {
        int status;
        try {
            ILoopEntry entry = engine.entry;
            status = entry.isStopped() ? entry.exitStatus() : ListError.INTERRUPTED;
        } catch (RuntimeException | Error e) {
            uncaught(engine, e);
            return;
        }
        finish(engine, status);
    }

    private void setUpAdded() {
        // Nothing added: no copy (each turn of a loop at a thousand frames per second)
        if (added.isEmpty())
            return;

        // Those added by a setup of this turn wait for the next one
        List<Running> toSetUp = new ArrayList<>(added);
        added.clear();
        for (int i = 0; i < toSetUp.size(); ++i) {
            // Raised by a previous setup (Resources.load sets the flag again): the others are never set up
            if (isStopAsked()) {
                added.addAll(0, toSetUp.subList(i, toSetUp.size()));
                return;
            }

            Running engine = toSetUp.get(i);
            int status;
            try {
                status = engine.entry.setup();
            } catch (RuntimeException | Error e) {
                uncaught(engine, e);
                continue;
            }
            if (status != ListError.NO_ERROR) {
                engine.entry.failed(status, null);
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
        freeing = true;
        try {
            exit = engine.entry.shutdown(status);
        } catch (RuntimeException | Error e) {
            Logger.Error(Logger.CATEGORY_ENGINE, "Uncaught exception in the shutdown of " + engine.entry.name(), e);
            exit = ListError.UNCAUGHT_EXCEPTION;
        } finally {
            freeing = false;
        }
        engine.exit.complete(exit);
    }

    // An exception of this engine stops it only: an ERROR of the channel, then its shutdown
    private void uncaught(Running engine, Throwable e) {
        Logger.Error(Logger.CATEGORY_ENGINE, "Uncaught exception on the main thread of " + engine.entry.name()
                + ", the engine stops", e);
        engine.entry.failed(ListError.UNCAUGHT_EXCEPTION, e);
        finish(engine, ListError.UNCAUGHT_EXCEPTION);
    }

    // Engines added or running
    int engines() {
        return added.size() + running.size();
    }
}
