package io.github.mightycode.mightylib.utils;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.utils.internal.LoggerStreams;

import java.io.PrintStream;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.lwjgl.opengl.GL20.*;

/**
 * Channel of the messages of the process (static like {@link io.github.mightycode.mightylib.main.Workers}: code without
 * access to the engine writes to it), at four levels ({@link ELogLevel}). The thresholds are the ones of the engine of
 * the thread ({@link EngineLog}, {@code engine.log()}); a message sent without engine passes when one running engine
 * lets it pass ({@link #DEFAULT_LEVEL} when none runs). A message under the threshold of its category (the global
 * threshold when the category has none) is dropped at once, except a WARNING: the listeners of problems still receive
 * it. Otherwise it prints one "--" line, to {@link System#out} for DEBUG and INFO, to {@link System#err} for the
 * problems (WARNING, ERROR), its message after the name of its engine ({@code --[name] message}, or
 * {@code --[no engine] message}) while two engines or more run, and is sent to the listeners (log file, console; the
 * listeners of problems, engine command {@code problems}, test kit, crash report of a game, keep WARNING and ERROR
 * only).
 */
public final class Logger {
    // Categories of the engine; a game gives its own
    public static final String CATEGORY_ENGINE = "engine";
    public static final String CATEGORY_GL = "gl";
    public static final String CATEGORY_SOUND = "sound";
    public static final String CATEGORY_RESOURCES = "resources";
    public static final String CATEGORY_SHADERS = "shaders";
    public static final String CATEGORY_INPUT = "input";
    public static final String CATEGORY_CONFIG = "config";
    public static final String CATEGORY_PLAYER_DATA = "playerData";
    public static final String CATEGORY_SCENES = "scenes";
    public static final String CATEGORY_NETWORK = "network";
    public static final String CATEGORY_TWEAKS = "tweaks";
    public static final String CATEGORY_ENTITIES = "entities";
    public static final String CATEGORY_SCRIPTS = "scripts";

    /** Global threshold of a new engine ({@link EngineLog#resetLevels}), and of the messages when no engine runs. */
    public static final ELogLevel DEFAULT_LEVEL = ELogLevel.INFO;

    private static final String PREFIX = "--";
    // The source of a line sent without engine, from two running engines on
    private static final String NO_ENGINE_SOURCE = "[no engine] ";

    // Read on every problem, written rarely: no lock on the sending thread
    private static final List<ILogListener> LISTENERS = new CopyOnWriteArrayList<>();
    // A listener that logs while it receives a problem would loop: its problems are only printed
    private static final ThreadLocal<boolean[]> DISPATCHING = ThreadLocal.withInitial(() -> new boolean[1]);

    private Logger() {
    }

    /**
     * True when the engine of the thread checks the GL errors ({@link EngineLog#isGLErrorCheck()}); true without engine.
     * Read on the hot paths of drawing: allocates nothing.
     */
    public static boolean isGLErrorCheck() {
        Engine engine = Engine.currentOrNull();
        return engine == null || engine.log().isGLErrorCheck();
    }

    public static String getCurrentStackTrace() {
        return Thread.currentThread().getStackTrace()[2].toString();
    }

    // ---- Listeners ----

    /**
     * Adds a listener of the whole process: it receives the messages of every engine and the ones sent without engine,
     * from any thread; added twice, it receives each message twice. The listener of one engine is added by
     * {@link EngineLog#addListener}.
     */
    public static void AddListener(ILogListener listener) {
        LISTENERS.add(Objects.requireNonNull(listener, "listener"));
    }

    /** Removes the listener (one registration), from any thread; true if it was registered. */
    public static boolean RemoveListener(ILogListener listener) {
        return LISTENERS.remove(listener);
    }

    // ---- Thresholds ----

    /**
     * True if a message of this level and category passes its threshold: test it before building a costly message. On a
     * thread of an engine, the thresholds of that engine ({@link EngineLog}); without engine, true when one running
     * engine lets it pass, {@link #DEFAULT_LEVEL} when none runs. Allocates nothing.
     */
    public static boolean isEnabled(ELogLevel level, String category) {
        // A null category is refused whether a category has a threshold or not
        Objects.requireNonNull(category, "category");
        Engine engine = Engine.currentOrNull();
        if (engine != null)
            return engine.log().isEnabled(level, category);
        return PassWithoutEngine(MainAccess.engine().runningEngines(), level, category, false);
    }

    // True when a running engine lets the message pass (DEFAULT_LEVEL when none runs); seen: its category is seen by
    // each of them. No allocation
    private static boolean PassWithoutEngine(Engine[] running, ELogLevel level, String category, boolean seen) {
        if (running.length == 0)
            return level.isAtLeast(DEFAULT_LEVEL);

        boolean passed = false;
        for (Engine engine : running) {
            EngineLog log = engine.log();
            if (log.isEnabled(level, category)) {
                if (!seen)
                    return true;
                log.seen(category);
                passed = true;
            }
        }
        return passed;
    }

    // ---- Messages ----

    /** Verbose detail, off by default: test {@link #isEnabled} before building a costly message. */
    public static void Debug(String category, String message) {
        Log(ELogLevel.DEBUG, category, message, null);
    }

    /** Useful state of the program (start, windows, services, loading). */
    public static void Info(String category, String message) {
        Log(ELogLevel.INFO, category, message, null);
    }

    /** Bug: incoherent state, value that cannot happen, error of a library. */
    public static void Error(String category, String message) {
        Log(ELogLevel.ERROR, category, message, null);
    }

    /** Bug that carries an exception: the line, then the stack trace. */
    public static void Error(String category, String message, Throwable error) {
        Log(ELogLevel.ERROR, category, message, error);
    }

    /** Invalid data or setting the engine expects and recovers from. */
    public static void Warn(String category, String message) {
        Log(ELogLevel.WARNING, category, message, null);
    }

    /**
     * Unexpected exception that is handled (the engine goes on): one "--" line saying what failed, then the stack trace.
     * Error of the category {@link #CATEGORY_ENGINE}. Expected failures (wrong data, missing file reported to the user)
     * are a {@link #Warn} instead.
     */
    public static void LogException(String message, Throwable error) {
        Log(ELogLevel.ERROR, CATEGORY_ENGINE, message, Objects.requireNonNull(error, "error"));
    }

    /**
     * Sends a message: over the threshold of its category, prints its line (System.out for DEBUG and INFO, System.err
     * for WARNING and ERROR), then gives it to the listeners of its engine, then to the ones of the process
     * ({@link #AddListener}). Under it, nothing, except a problem (WARNING): given to the listeners of problems only
     * ({@link ILogListener#receivesAllProblems}). Sent without engine, it is given to the listeners of each running
     * engine, under the thresholds of that engine, then to the ones of the process; it is printed once if one running
     * engine lets it pass ({@link #DEFAULT_LEVEL} when none runs).
     */
    public static void Log(ELogLevel level, String category, String message, Throwable error) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(message, "message");
        Engine engine = Engine.currentOrNull();
        if (engine != null)
            LogOfEngine(engine, level, category, message, error);
        else
            LogWithoutEngine(level, category, message, error);
    }

    private static void LogOfEngine(Engine engine, ELogLevel level, String category, String message, Throwable error) {
        EngineLog log = engine.log();
        boolean shown = log.isEnabled(level, category);
        if (!shown && !level.isProblem())
            return;

        if (shown) {
            log.seen(category);
            Print(level, Source(engine.name()), message, error);
        }
        List<ILogListener> listeners = log.listeners();
        if (listeners.isEmpty() && LISTENERS.isEmpty())
            return;

        boolean[] dispatching = DISPATCHING.get();
        if (dispatching[0])
            return;

        LogEntry entry = new LogEntry(level, category, message, error, Thread.currentThread().getName(), engine.name(),
                Instant.now());
        dispatching[0] = true;
        try {
            Dispatch(listeners, entry, shown);
            Dispatch(LISTENERS, entry, shown);
        } finally {
            dispatching[0] = false;
        }
    }

    // Given to each running engine under its own thresholds: the line is printed once, when one of them lets it pass
    private static void LogWithoutEngine(ELogLevel level, String category, String message, Throwable error) {
        Engine[] running = MainAccess.engine().runningEngines();
        boolean shown = PassWithoutEngine(running, level, category, true);
        if (!shown && !level.isProblem())
            return;

        if (shown)
            Print(level, running.length >= 2 ? NO_ENGINE_SOURCE : "", message, error);
        if (LISTENERS.isEmpty() && !HasListeners(running))
            return;

        boolean[] dispatching = DISPATCHING.get();
        if (dispatching[0])
            return;

        LogEntry entry = new LogEntry(level, category, message, error, Thread.currentThread().getName(), null,
                Instant.now());
        dispatching[0] = true;
        try {
            for (Engine engine : running) {
                EngineLog log = engine.log();
                Dispatch(log.listeners(), entry, log.isEnabled(level, category));
            }
            Dispatch(LISTENERS, entry, shown);
        } finally {
            dispatching[0] = false;
        }
    }

    private static boolean HasListeners(Engine[] running) {
        for (Engine engine : running) {
            if (!engine.log().listeners().isEmpty())
                return true;
        }
        return false;
    }

    // shown: the entry passed the threshold for these listeners, otherwise only the listeners of problems receive it, a
    // problem only. A listener that throws is removed while the list is iterated: the iterator of a
    // CopyOnWriteArrayList reads a copy
    @SuppressWarnings("ModifyCollectionInEnhancedForLoop")
    private static void Dispatch(List<ILogListener> listeners, LogEntry entry, boolean shown) {
        boolean problem = entry.level().isProblem();
        for (ILogListener listener : listeners) {
            try {
                if (shown || (problem && listener.receivesAllProblems()))
                    listener.onLog(entry);
            } catch (RuntimeException | Error e) {
                // Out of the channel: printed raw, never sent again
                listeners.remove(listener);
                System.err.println(PREFIX + "Log listener removed, it threw: " + e);
                e.printStackTrace(System.err);
            }
        }
    }

    // The engine of a line, printed from two running engines on: "[name] "; nothing with one engine
    private static String Source(String engine) {
        return MainAccess.engine().runningEngines().length >= 2 ? "[" + engine + "] " : "";
    }

    // The real streams while the console copies the program output: it receives the message as a listener
    private static void Print(ELogLevel level, String source, String message, Throwable error) {
        Print(level.isProblem() ? LoggerStreams.err() : LoggerStreams.out(), source, message, error);
    }

    private static void Print(PrintStream stream, String source, String message, Throwable error) {
        if (error == null) {
            stream.println(PREFIX + source + message);
            return;
        }

        // The line and its stack trace stay together when several threads print
        synchronized (stream) {
            stream.println(PREFIX + source + message + ": " + error);
            error.printStackTrace(stream);
        }
    }

    // ---- OpenGL ----

    /** glGetError: an error is sent as an {@link ELogLevel#ERROR} of the category gl, then thrown. */
    public static void CheckOpenGLError(String message) {
        if (!isGLErrorCheck())
            return;

        int error = glGetError();
        if (error != GL_NO_ERROR) {
            Error(CATEGORY_GL, message + " Error: " + error);

            throw new RuntimeException(getCurrentStackTrace());
        }
    }

    public static void CheckOpenGLError() {
        CheckOpenGLError("");
    }
}
