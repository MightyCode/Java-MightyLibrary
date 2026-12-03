package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.EngineThreads;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * What the engines of the process share: how many run (from the start of their setup to the end of their shutdown),
 * the pool of worker threads and the default handler of the uncaught exceptions. The pool grows to the largest quota
 * asked, never shrinks while an engine runs, and stops with the last engine. The first engine sets the default
 * handler (unless the game set its own), the last one removes it. The only static state of the threads of the engine.
 */
final class EngineProcess {
    // The size of a pool made by code without engine (tools, tests), at its first use
    static final int DEFAULT_POOL_SIZE = Math.max(1, Runtime.getRuntime().availableProcessors() - 2);
    private static final long POOL_SHUTDOWN_WAIT_MILLISECONDS = 1000;

    private static final AtomicInteger RUNNING_ENGINES = new AtomicInteger();
    private static final AtomicInteger THREAD_NUMBER = new AtomicInteger();

    // Guarded by the class
    private static ThreadPoolExecutor pool;

    private EngineProcess() {}

    // At the start of the setup of an engine
    static synchronized void engineStarted() {
        // The uncaught exceptions of the threads of the game too, unless it handles them itself
        if (RUNNING_ENGINES.incrementAndGet() == 1)
            EngineThreads.installDefaultHandler();
    }

    // At the end of the shutdown of an engine that started: the last one stops the pool
    static void engineStopped() {
        ThreadPoolExecutor stopped;
        synchronized (EngineProcess.class) {
            if (RUNNING_ENGINES.decrementAndGet() > 0)
                return;
            EngineThreads.uninstallDefaultHandler();
            stopped = takePool();
        }
        awaitPool(stopped);
    }

    static int runningEngines() {
        return RUNNING_ENGINES.get();
    }

    // ---- Pool ----

    // The pool, made or grown to at least this size
    static synchronized ThreadPoolExecutor pool(int atLeast) {
        int size = Math.max(1, atLeast);
        if (pool == null) {
            // A task given to the pool that throws (they are wrapped: should not happen) is an ERROR of the channel
            ThreadFactory factory = task -> {
                Thread thread = new Thread(task, "MightyLibrary-Worker-" + THREAD_NUMBER.incrementAndGet());
                thread.setDaemon(true);
                thread.setUncaughtExceptionHandler(EngineThreads.TO_LOGGER);
                return thread;
            };
            pool = new ThreadPoolExecutor(size, size, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(), factory);
        } else if (pool.getMaximumPoolSize() < size) {
            // The maximum first: a core size above it is refused
            pool.setMaximumPoolSize(size);
            pool.setCorePoolSize(size);
        }
        return pool;
    }

    // The pool of the code without engine: the existing one, or one of the default size
    static synchronized ThreadPoolExecutor pool() {
        return pool != null ? pool : pool(DEFAULT_POOL_SIZE);
    }

    // A task of an engine of this quota, on the pool grown to it. Under the lock: the pool taken by the last engine is
    // never the one given the task, so it is never refused
    static synchronized void execute(Runnable task, int quota) {
        pool(quota).execute(task);
    }

    // A task of the code without engine
    static synchronized void executeWithoutEngine(Runnable task) {
        pool().execute(task);
    }

    // Threads of the pool, 0 without pool
    static synchronized int poolSize() {
        return pool == null ? 0 : pool.getMaximumPoolSize();
    }

    // Tests: stops a pool made without engine (none runs), so that each test class starts from no pool
    static void stopPoolWithoutEngine() {
        ThreadPoolExecutor stopped;
        synchronized (EngineProcess.class) {
            if (RUNNING_ENGINES.get() > 0)
                return;
            stopped = takePool();
        }
        awaitPool(stopped);
    }

    private static ThreadPoolExecutor takePool() {
        ThreadPoolExecutor taken = pool;
        pool = null;
        if (taken != null)
            taken.shutdown();
        return taken;
    }

    // Out of the lock: a task without engine still running may give a task to the next pool meanwhile
    private static void awaitPool(ThreadPoolExecutor stopped) {
        if (stopped == null)
            return;

        try {
            if (!stopped.awaitTermination(POOL_SHUTDOWN_WAIT_MILLISECONDS, TimeUnit.MILLISECONDS)) {
                int running = stopped.getActiveCount();
                int dropped = stopped.shutdownNow().size();
                Logger.Error(Logger.CATEGORY_ENGINE, "Workers: at the stop of the pool, " + running
                        + " task(s) still running after " + POOL_SHUTDOWN_WAIT_MILLISECONDS + " ms, interrupted; "
                        + dropped + " waiting task(s) dropped");
            }
        } catch (InterruptedException e) {
            stopped.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
