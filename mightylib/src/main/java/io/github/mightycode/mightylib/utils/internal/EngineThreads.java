package io.github.mightycode.mightylib.utils.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.utils.Logger;

/**
 * The threads of the engine send their uncaught exceptions to the {@link Logger} channel (an ERROR) instead of the
 * standard error stream. The default handler of the JVM is only set when the game has none: by the first engine of the
 * process, removed by the last one. A dedicated thread runs with the engine of its creator bound to it.
 */
public final class EngineThreads {
    private EngineThreads() {}

    public static final Thread.UncaughtExceptionHandler TO_LOGGER = (thread, error) ->
            Logger.Error(Logger.CATEGORY_ENGINE, "Uncaught exception in the thread " + thread.getName(), error);

    private static boolean defaultInstalled;

    /**
     * A daemon thread whose uncaught exceptions go to the Logger channel (not started). The engine of the creator (none
     * on a thread without engine) is bound to it during the whole task.
     */
    public static Thread daemon(Runnable task, String name) {
        Engine engine = Engine.currentOrNull();
        Runnable bound = engine == null ? task : () -> MainAccess.engine().runBound(engine, task);
        Thread thread = new Thread(bound, name);
        thread.setDaemon(true);
        thread.setUncaughtExceptionHandler(TO_LOGGER);
        return thread;
    }

    /** Sets {@link #TO_LOGGER} as the default handler of the JVM, unless the game set its own. */
    public static synchronized void installDefaultHandler() {
        if (Thread.getDefaultUncaughtExceptionHandler() != null)
            return;
        Thread.setDefaultUncaughtExceptionHandler(TO_LOGGER);
        defaultInstalled = true;
    }

    /** Removes the default handler set by {@link #installDefaultHandler()}, if nobody replaced it since. */
    public static synchronized void uninstallDefaultHandler() {
        if (!defaultInstalled)
            return;
        defaultInstalled = false;
        if (Thread.getDefaultUncaughtExceptionHandler() == TO_LOGGER)
            Thread.setDefaultUncaughtExceptionHandler(null);
    }
}
