package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * The worker tasks of an engine ({@link Engine#workers()}), for short I/O and CPU tasks (no GL call: use
 * {@link MainThread}). They run on the pool of worker threads of the process, at most {@link #quota()} at once, with
 * their engine bound to the thread ({@link Engine#current()}). Long or blocking loops (network, debug server, console)
 * keep their own thread.
 * The static methods (Execute, Run, Supply, Executor) aim at the engine of the caller: the one of the current view,
 * otherwise the engine of the thread; without engine, the task runs on the pool without engine nor quota.
 */
public final class Workers {
    private static final long STOP_WAIT_MILLISECONDS = 1000;

    // The tasks given by code without engine: on the pool, without quota; what they throw is an ERROR of the channel
    private static final Executor WITHOUT_ENGINE = task -> {
        Objects.requireNonNull(task, "task");
        EngineProcess.executeWithoutEngine(() -> {
            try {
                task.run();
            } catch (Throwable e) {
                uncaught(e);
            }
        });
    };

    private final Engine engine;
    private final Executor executor = this::execute;

    private final Object lock = new Object();
    // Guarded by lock: the tasks at most run at once
    private int quota;
    // Guarded by lock: the tasks waiting for a place, then those given to the pool (started or not yet)
    private final ArrayDeque<Task> waiting = new ArrayDeque<>();
    private final Set<Task> running = new HashSet<>();
    // Guarded by lock: the engine stops, no task is accepted any more
    private boolean stopped;

    // A task of this engine. Its thread is known while it runs, so that the stop interrupts this task only, never the
    // next task of its thread (maybe of another engine)
    private final class Task implements Runnable {
        private final Runnable action;
        // Guarded by lock: the thread that runs it, null before and after
        private Thread thread;
        // Guarded by lock: dropped by the stop before it started
        private boolean cancelled;

        Task(Runnable action) {
            this.action = action;
        }

        @Override
        public void run() {
            synchronized (lock) {
                if (cancelled)
                    return;
                thread = Thread.currentThread();
            }

            try (Engine.ThreadBinding ignored = Engine.bind(engine)) {
                action.run();
            } catch (Throwable e) {
                uncaught(e);
            } finally {
                finish(this);
            }
        }
    }

    Workers(Engine engine, int quota) {
        this.engine = engine;
        this.quota = Math.max(1, quota);
    }

    // The setup of the engine: its quota (EngineConfig.getMaxThreads), the pool grown to it
    void start(int quota) {
        int size = Math.max(1, quota);
        synchronized (lock) {
            this.quota = size;
        }
        EngineProcess.pool(size);
    }

    /** The tasks of this engine run at most at once (EngineConfig.setMaxThreads); the others wait in its queue. */
    public int quota() {
        synchronized (lock) {
            return quota;
        }
    }

    /**
     * Runs the task on a worker thread, with this engine bound to it; what it throws is an ERROR of the Logger
     * channel.
     * @throws RejectedExecutionException once the engine is stopping
     */
    public void execute(Runnable task) {
        Task added = new Task(Objects.requireNonNull(task, "task"));
        synchronized (lock) {
            if (stopped)
                throw new RejectedExecutionException("The workers of the engine are stopped");
            if (running.size() >= quota) {
                waiting.add(added);
                return;
            }
            give(added);
        }
    }

    // Under lock: the task takes a place and goes to the pool. Never once the stop is over (the queue is then empty and
    // new tasks are refused), so a stopped engine never makes a new pool after the last engine stopped the old one.
    // Lock order: the one of the workers, then the one of the process, never the reverse
    private void give(Task task) {
        running.add(task);
        EngineProcess.execute(task, quota);
    }

    /** Runs the task on a worker thread; the future completes there (exceptionally if it throws). */
    public CompletableFuture<Void> run(Runnable task) {
        return CompletableFuture.runAsync(task, executor);
    }

    /** Computes the value on a worker thread; the future completes there. */
    public <T> CompletableFuture<T> supply(Supplier<T> task) {
        return CompletableFuture.supplyAsync(task, executor);
    }

    /** Runs the tasks given to it on the workers of this engine ({@link #execute}). */
    public Executor executor() {
        return executor;
    }

    // The task ended: its place goes to the next one of the queue, if any
    private void finish(Task task) {
        synchronized (lock) {
            task.thread = null;
            // An interruption of the stop aimed at this task is never seen by the next task of the thread
            //noinspection ResultOfMethodCallIgnored
            Thread.interrupted();
            running.remove(task);

            Task next = waiting.poll();
            if (next != null)
                give(next);
            lock.notifyAll();
        }
    }

    // Tests: the tasks waiting for a place, and those given to the pool
    int waitingTasks() {
        synchronized (lock) {
            return waiting.size();
        }
    }

    int runningTasks() {
        synchronized (lock) {
            return running.size();
        }
    }

    /**
     * The shutdown of the engine: new tasks refused, the queue and the running tasks waited for up to the delay, then
     * the tasks still running interrupted and the queue dropped (an ERROR that counts them).
     */
    void stop() {
        stop(STOP_WAIT_MILLISECONDS);
    }

    void stop(long waitMilliseconds) {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(waitMilliseconds);
        int interrupted = 0;
        int dropped;
        synchronized (lock) {
            stopped = true;
            try {
                while (!waiting.isEmpty() || !running.isEmpty()) {
                    long left = deadline - System.nanoTime();
                    if (left <= 0)
                        break;
                    lock.wait(TimeUnit.NANOSECONDS.toMillis(left) + 1);
                }
            } catch (InterruptedException e) {
                // Stops waiting: what is left is interrupted and dropped now
                Thread.currentThread().interrupt();
            }

            dropped = waiting.size();
            waiting.clear();
            for (Iterator<Task> iterator = running.iterator(); iterator.hasNext(); ) {
                Task task = iterator.next();
                if (task.thread != null) {
                    // Running: its own end clears the flag, under the same lock
                    task.thread.interrupt();
                    ++interrupted;
                } else {
                    // Given to the pool, not started (the pool is busy with other engines): it will not run
                    task.cancelled = true;
                    iterator.remove();
                    ++dropped;
                }
            }
        }

        if (interrupted > 0 || dropped > 0)
            Logger.Error(Logger.CATEGORY_ENGINE, "Workers of the engine still busy after " + waitMilliseconds + " ms: "
                    + interrupted + " running task(s) interrupted, " + dropped + " waiting task(s) dropped");
    }

    private static void uncaught(Throwable error) {
        Logger.Error(Logger.CATEGORY_ENGINE, "Uncaught exception in the thread " + Thread.currentThread().getName(), error);
    }

    // ---- Workers of the caller ----

    /**
     * Runs the task on the workers of the engine of the caller (see {@link #execute}); without engine, on the pool of
     * the process, without quota nor engine bound.
     */
    public static void Execute(Runnable task) {
        Executor().execute(task);
    }

    /** {@link #run} on the workers of the engine of the caller (see {@link #Execute}). */
    public static CompletableFuture<Void> Run(Runnable task) {
        return CompletableFuture.runAsync(task, Executor());
    }

    /** {@link #supply} on the workers of the engine of the caller (see {@link #Execute}). */
    public static <T> CompletableFuture<T> Supply(Supplier<T> task) {
        return CompletableFuture.supplyAsync(task, Executor());
    }

    /** The executor of the workers of the engine of the caller, resolved now (see {@link #Execute}). */
    public static Executor Executor() {
        Engine engine = MainThread.engineOfCaller();
        return engine != null ? engine.workers().executor() : WITHOUT_ENGINE;
    }

    /** The worker threads of the process: the largest quota of its engines; 0 without pool. */
    public static int ThreadCount() {
        return EngineProcess.poolSize();
    }
}
