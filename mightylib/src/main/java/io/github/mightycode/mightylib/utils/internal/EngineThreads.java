package io.github.mightycode.mightylib.utils.internal;

import io.github.mightycode.mightylib.utils.Logger;

/**
 * The threads of the engine send their uncaught exceptions to the {@link Logger} channel (an ERROR) instead of the
 * standard error stream. The default handler of the JVM is only set when the game has none.
 */
public final class EngineThreads {
    private EngineThreads() {}

    public static final Thread.UncaughtExceptionHandler TO_LOGGER = (thread, error) ->
            Logger.Error(Logger.CATEGORY_ENGINE, "Uncaught exception in the thread " + thread.getName(), error);

    private static boolean defaultInstalled;

    /** A daemon thread whose uncaught exceptions go to the Logger channel (not started). */
    public static Thread daemon(Runnable task, String name) {
        Thread thread = new Thread(task, name);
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
