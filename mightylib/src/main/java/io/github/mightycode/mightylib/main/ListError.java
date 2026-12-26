package io.github.mightycode.mightylib.main;

/**
 * The exit codes of the engine (MainLoop.run): no error, or the step of the start that failed.
 */
public final class ListError {
    private ListError() {}

    public static final int NO_ERROR = 0;
    public static final int LIBRARIES_LOAD_FAIL = 2;
    public static final int WINDOW_CREATION_FAIL = 3;
    public static final int PLUGIN_REGISTRATION_FAIL = 4;
    // Strict mode: a hook of a plugin failed while the engine stopped (LifecycleHooks.hasTeardownFailed)
    public static final int LIFECYCLE_HOOK_FAIL = 5;
    // A service failed at its creation and has no fallback
    public static final int SERVICE_FAIL = 6;
    // An exception escaped the setup or the loop on the main thread (MainLoop.run): the engine was shut down
    public static final int UNCAUGHT_EXCEPTION = 7;
    /**
     * Not an error: the engine stopped, as at a closing, because the thread of its loop was interrupted or the JVM exits
     * (MainLoop.run).
     */
    public static final int INTERRUPTED = 8;
}
