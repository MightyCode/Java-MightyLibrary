package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.EngineThreads;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
 * The resources of the process that one engine uses at a time (folder of the player, debug port, standard input,
 * standard streams captured by a console, problem file) are claimed here and released at the shutdown of their engine.
 */
final class EngineProcess {
    // The size of a pool made by code without engine (tools, tests), at its first use
    static final int DEFAULT_POOL_SIZE = Math.max(1, Runtime.getRuntime().availableProcessors() - 2);
    private static final long POOL_SHUTDOWN_WAIT_MILLISECONDS = 1000;

    private static final AtomicInteger RUNNING_ENGINES = new AtomicInteger();
    private static final AtomicInteger THREAD_NUMBER = new AtomicInteger();

    // Guarded by the class
    private static ThreadPoolExecutor pool;
    // The resources of the process claimed by a running engine, guarded by the class
    private static final Map<Path, Engine> PLAYER_DATA_FOLDERS = new HashMap<>();
    private static final Map<Integer, Engine> DEBUG_PORTS = new HashMap<>();
    private static Engine standardInputReader;
    private static Engine standardStreamsCapturer;
    private static Engine problemFileWriter;
    private static Engine discordPresence;
    // The engines counted, in their order of start (command engines)
    private static final List<Engine> ENGINES = new ArrayList<>();
    // The same, replaced at each start and stop: read without lock nor allocation (the log), never modified
    private static volatile Engine[] running = new Engine[0];

    private EngineProcess() {}

    // At the start of the setup of an engine: its unique name, then counted
    static synchronized void engineStarted(Engine engine) {
        engine.setName(uniqueName(engine.config().getName()));
        ENGINES.add(engine);
        running = ENGINES.toArray(new Engine[0]);
        engineStarted();
    }

    // At the end of the shutdown of an engine that started
    static void engineStopped(Engine engine) {
        synchronized (EngineProcess.class) {
            ENGINES.remove(engine);
            running = ENGINES.toArray(new Engine[0]);
        }
        engineStopped();
    }

    // The name asked, else the first of name#2, name#3... that no running engine has
    private static String uniqueName(String asked) {
        String name = asked;
        for (int suffix = 2; isNameTaken(name); suffix++)
            name = asked + "#" + suffix;
        return name;
    }

    private static boolean isNameTaken(String name) {
        for (Engine engine : ENGINES) {
            if (engine.name().equals(name))
                return true;
        }
        return false;
    }

    // The running engines, in their order of start: the array of the process, never to modify. Without lock nor
    // allocation
    static Engine[] runningEnginesArray() {
        return running;
    }

    // The engines of the process from the start of their setup to the end of their shutdown, in their order of start
    static synchronized List<Engine> engines() {
        return new ArrayList<>(ENGINES);
    }

    // Counted without engine object (tests)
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

    // ---- Resources of one engine at a time ----

    // The folder of the player for the engine; false when another running engine uses it (the engine still uses it,
    // its writes are not ordered with the other's)
    static synchronized boolean claimPlayerDataFolder(Engine engine, Path folder) {
        return claim(PLAYER_DATA_FOLDERS, folder.toAbsolutePath().normalize(), engine);
    }

    // The debug port for the engine; false when another running engine has its server on it
    static synchronized boolean claimDebugPort(Engine engine, int port) {
        return claim(DEBUG_PORTS, port, engine);
    }

    // The standard input read by the engine; false when another running engine reads it
    static synchronized boolean claimStandardInput(Engine engine) {
        if (standardInputReader != null && standardInputReader != engine)
            return false;
        standardInputReader = engine;
        return true;
    }

    // The standard streams captured by the console of the engine (LogCapture): the engine that holds them, this one
    // when they were free
    static synchronized Engine claimStandardStreams(Engine engine) {
        if (standardStreamsCapturer == null)
            standardStreamsCapturer = engine;
        return standardStreamsCapturer;
    }

    // The problem file of the property written by the engine (ProblemFile): the engine that holds it, this one when it
    // was free
    static synchronized Engine claimProblemFile(Engine engine) {
        if (problemFileWriter == null)
            problemFileWriter = engine;
        return problemFileWriter;
    }

    // The presence on Discord for the engine (Discord keeps one activity per process id); false when another running
    // engine has it
    static synchronized boolean claimDiscord(Engine engine) {
        if (discordPresence != null && discordPresence != engine)
            return false;
        discordPresence = engine;
        return true;
    }

    // At the shutdown of the engine: everything it claimed
    static synchronized void releaseResources(Engine engine) {
        if (discordPresence == engine)
            discordPresence = null;
        PLAYER_DATA_FOLDERS.values().removeIf(owner -> owner == engine);
        DEBUG_PORTS.values().removeIf(owner -> owner == engine);
        if (standardInputReader == engine)
            standardInputReader = null;
        if (standardStreamsCapturer == engine)
            standardStreamsCapturer = null;
        if (problemFileWriter == engine)
            problemFileWriter = null;
    }

    private static <K> boolean claim(Map<K, Engine> claims, K key, Engine engine) {
        Engine owner = claims.putIfAbsent(key, engine);
        return owner == null || owner == engine;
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
