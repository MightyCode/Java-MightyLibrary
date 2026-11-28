package io.github.mightycode.mightylib.utils;

import io.github.mightycode.mightylib.utils.internal.LoggerStreams;

import java.io.PrintStream;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.lwjgl.opengl.GL20.*;

/**
 * Channel of the messages of the process (static like {@link io.github.mightycode.mightylib.main.Workers}: code without
 * access to the engine writes to it), at four levels ({@link ELogLevel}). A message under the threshold of its category
 * (the global threshold when the category has none, {@link #DEFAULT_LEVEL} by default) is dropped at once, except a
 * WARNING: the listeners of problems still receive it. Otherwise it prints one "--" line, to {@link System#out} for
 * DEBUG and INFO, to {@link System#err} for the problems (WARNING, ERROR), and is sent to the listeners (log file,
 * console; the listeners of problems, engine command {@code problems}, test kit, crash report of a game, keep WARNING
 * and ERROR only).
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

    /** Global threshold at the start, and after {@link #ResetLevels}. */
    public static final ELogLevel DEFAULT_LEVEL = ELogLevel.INFO;

    private static final String PREFIX = "--";

    // Read on every message from any thread, written rarely (setup, command log)
    private static volatile ELogLevel globalLevel = DEFAULT_LEVEL;
    private static final Map<String, ELogLevel> CATEGORY_LEVELS = new ConcurrentHashMap<>();
    // The categories of the messages that passed their threshold (completion of the command log); adding a category
    // already there allocates nothing
    private static final Set<String> SEEN_CATEGORIES = ConcurrentHashMap.newKeySet();

    // Read on every problem, written rarely: no lock on the sending thread
    private static final List<ILogListener> LISTENERS = new CopyOnWriteArrayList<>();
    // A listener that logs while it receives a problem would loop: its problems are only printed
    private static final ThreadLocal<boolean[]> DISPATCHING = ThreadLocal.withInitial(() -> new boolean[1]);

    // glGetError after the sensitive GL calls, GL objects created on the main thread only (EngineConfig.setOpenGLErrorCheck).
    // Read from any thread (GenDeleteResources checks the calling thread)
    private static volatile boolean glErrorCheck = true;

    private Logger() {
    }

    public static boolean isGLErrorCheck() {
        return glErrorCheck;
    }

    public static void setGLErrorCheck(boolean glErrorCheck) {
        Logger.glErrorCheck = glErrorCheck;
    }

    public static String getCurrentStackTrace() {
        return Thread.currentThread().getStackTrace()[2].toString();
    }

    // ---- Listeners ----

    /** Adds a listener of every problem, from any thread; added twice, it receives each problem twice. */
    public static void AddListener(ILogListener listener) {
        LISTENERS.add(Objects.requireNonNull(listener, "listener"));
    }

    /** Removes the listener (one registration), from any thread; true if it was registered. */
    public static boolean RemoveListener(ILogListener listener) {
        return LISTENERS.remove(listener);
    }

    // ---- Thresholds ----

    /** True if a message of this level and category passes its threshold: test it before building a costly message. */
    public static boolean isEnabled(ELogLevel level, String category) {
        // A null category is refused whether a category has a threshold or not
        Objects.requireNonNull(category, "category");
        // No allocation: the hash of a String is cached
        ELogLevel threshold = CATEGORY_LEVELS.isEmpty() ? globalLevel : CATEGORY_LEVELS.getOrDefault(category, globalLevel);
        return level.isAtLeast(threshold);
    }

    /** The global threshold, used by the categories without one of their own. */
    public static ELogLevel GetLevel() {
        return globalLevel;
    }

    public static void SetLevel(ELogLevel level) {
        globalLevel = Objects.requireNonNull(level, "level");
    }

    /** The threshold of the category: its own, or the global one. */
    public static ELogLevel GetLevel(String category) {
        return CATEGORY_LEVELS.getOrDefault(Objects.requireNonNull(category, "category"), globalLevel);
    }

    /** Gives the category a threshold of its own; null: the category takes the global threshold again. */
    public static void SetLevel(String category, ELogLevel level) {
        Objects.requireNonNull(category, "category");
        if (level == null)
            CATEGORY_LEVELS.remove(category);
        else
            CATEGORY_LEVELS.put(category, level);
    }

    /** The categories that have a threshold of their own, sorted by name (a copy). */
    public static Map<String, ELogLevel> CategoryLevels() {
        return new TreeMap<>(CATEGORY_LEVELS);
    }

    /** The categories of the engine, the ones with a threshold and the ones of the messages sent so far, sorted. */
    public static SortedSet<String> KnownCategories() {
        SortedSet<String> known = new TreeSet<>(List.of(CATEGORY_ENGINE, CATEGORY_GL, CATEGORY_SOUND,
                CATEGORY_RESOURCES, CATEGORY_SHADERS, CATEGORY_INPUT, CATEGORY_CONFIG, CATEGORY_PLAYER_DATA, CATEGORY_SCENES,
                CATEGORY_NETWORK));
        known.addAll(SEEN_CATEGORIES);
        known.addAll(CATEGORY_LEVELS.keySet());
        return known;
    }

    /** Global threshold {@link #DEFAULT_LEVEL}, no category threshold. */
    public static void ResetLevels() {
        CATEGORY_LEVELS.clear();
        globalLevel = DEFAULT_LEVEL;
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
     * for WARNING and ERROR), then gives it to each listener. Under it, nothing, except a problem (WARNING): given to
     * the listeners of problems only ({@link ILogListener#receivesAllProblems}).
     */
    // A listener that throws is removed while the list is iterated: the iterator of a CopyOnWriteArrayList reads a copy
    @SuppressWarnings("ModifyCollectionInEnhancedForLoop")
    public static void Log(ELogLevel level, String category, String message, Throwable error) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(message, "message");
        boolean shown = isEnabled(level, category);
        if (!shown && !level.isProblem())
            return;

        if (shown) {
            SEEN_CATEGORIES.add(category);
            // The real streams while the console copies the program output: it receives the message as a listener
            Print(level.isProblem() ? LoggerStreams.err() : LoggerStreams.out(), message, error);
        }
        if (LISTENERS.isEmpty())
            return;

        boolean[] dispatching = DISPATCHING.get();
        if (dispatching[0])
            return;

        LogEntry entry = new LogEntry(level, category, message, error, Thread.currentThread().getName(), Instant.now());
        dispatching[0] = true;
        try {
            for (ILogListener listener : LISTENERS) {
                try {
                    if (shown || listener.receivesAllProblems())
                        listener.onLog(entry);
                } catch (RuntimeException | Error e) {
                    // Out of the channel: printed raw, never sent again
                    LISTENERS.remove(listener);
                    System.err.println(PREFIX + "Log listener removed, it threw: " + e);
                    e.printStackTrace(System.err);
                }
            }
        } finally {
            dispatching[0] = false;
        }
    }

    private static void Print(PrintStream stream, String message, Throwable error) {
        if (error == null) {
            stream.println(PREFIX + message);
            return;
        }

        // The line and its stack trace stay together when several threads print
        synchronized (stream) {
            stream.println(PREFIX + message + ": " + error);
            error.printStackTrace(stream);
        }
    }

    // ---- OpenGL ----

    /** glGetError: an error is sent as an {@link ELogLevel#ERROR} of the category gl, then thrown. */
    public static void CheckOpenGLError(String message) {
        if (!glErrorCheck)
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
