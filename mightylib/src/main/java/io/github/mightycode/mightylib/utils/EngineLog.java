package io.github.mightycode.mightylib.utils;

import io.github.mightycode.mightylib.utils.internal.LogAccess;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The state of the {@link Logger} channel for one engine ({@code engine.log()}): its thresholds, global and by
 * category, the categories of the messages it let pass, its listeners, and whether it checks the GL errors. A message
 * sent on a thread of the engine uses these thresholds and reaches these listeners; a message sent without engine
 * (a thread of the game) reaches the listeners of each running engine, filtered by its thresholds, and passes when one
 * of them lets it pass. Read and written from any thread; it lives as long as its engine.
 */
public final class EngineLog {
    static {
        LogAccess.setEngineLog(EngineLog::new);
    }

    // Read on every message from any thread, written rarely (setup, command log)
    private volatile ELogLevel level = Logger.DEFAULT_LEVEL;
    private final Map<String, ELogLevel> categoryLevels = new ConcurrentHashMap<>();
    // The categories of the messages that passed their threshold (completion of the command log); adding a category
    // already there allocates nothing
    private final Set<String> seenCategories = ConcurrentHashMap.newKeySet();

    // glGetError after the sensitive GL calls, GL objects created on the main thread only
    // (EngineConfig.setOpenGLErrorCheck). Read from any thread (GenDeleteResources checks the calling thread)
    private volatile boolean glErrorCheck = true;

    // Read on every message that passes, written rarely: no lock on the sending thread
    private final List<ILogListener> listeners = new CopyOnWriteArrayList<>();

    private EngineLog() {}

    // ---- Listeners ----

    /**
     * Adds a listener of the messages of this engine and of the ones sent without engine, from any thread; added twice,
     * it receives each message twice. The listeners of the whole process are added by {@link Logger#AddListener}.
     */
    public void addListener(ILogListener listener) {
        listeners.add(Objects.requireNonNull(listener, "listener"));
    }

    /** Removes the listener (one registration), from any thread; true if it was registered. */
    public boolean removeListener(ILogListener listener) {
        return listeners.remove(listener);
    }

    // Iterated by the Logger; a listener that throws is removed from it
    List<ILogListener> listeners() {
        return listeners;
    }

    // ---- Thresholds ----

    /** True if a message of this level and category passes the threshold of this engine. Allocates nothing. */
    public boolean isEnabled(ELogLevel level, String category) {
        // A null category is refused whether a category has a threshold or not
        Objects.requireNonNull(category, "category");
        return level.isAtLeast(threshold(category));
    }

    // No allocation: the hash of a String is cached
    private ELogLevel threshold(String category) {
        return categoryLevels.isEmpty() ? level : categoryLevels.getOrDefault(category, level);
    }

    /** The global threshold, used by the categories without one of their own ({@link Logger#DEFAULT_LEVEL} at first). */
    public ELogLevel getLevel() {
        return level;
    }

    public void setLevel(ELogLevel level) {
        this.level = Objects.requireNonNull(level, "level");
    }

    /** The threshold of the category: its own, or the global one. */
    public ELogLevel getLevel(String category) {
        return categoryLevels.getOrDefault(Objects.requireNonNull(category, "category"), level);
    }

    /** Gives the category a threshold of its own; null: the category takes the global threshold again. */
    public void setLevel(String category, ELogLevel level) {
        Objects.requireNonNull(category, "category");
        if (level == null)
            categoryLevels.remove(category);
        else
            categoryLevels.put(category, level);
    }

    /** The categories that have a threshold of their own, sorted by name (a copy). */
    public Map<String, ELogLevel> categoryLevels() {
        return new TreeMap<>(categoryLevels);
    }

    /**
     * The categories of the engine, the ones with a threshold and the ones of the messages this engine let pass so far,
     * sorted (a copy).
     */
    public SortedSet<String> knownCategories() {
        SortedSet<String> known = new TreeSet<>(List.of(Logger.CATEGORY_ENGINE, Logger.CATEGORY_GL,
                Logger.CATEGORY_SOUND, Logger.CATEGORY_RESOURCES, Logger.CATEGORY_SHADERS, Logger.CATEGORY_INPUT,
                Logger.CATEGORY_CONFIG, Logger.CATEGORY_PLAYER_DATA, Logger.CATEGORY_SCENES, Logger.CATEGORY_NETWORK));
        known.addAll(seenCategories);
        known.addAll(categoryLevels.keySet());
        return known;
    }

    /** Global threshold {@link Logger#DEFAULT_LEVEL}, no category threshold. */
    public void resetLevels() {
        categoryLevels.clear();
        level = Logger.DEFAULT_LEVEL;
    }

    // A message of this category passed the threshold of this engine
    void seen(String category) {
        seenCategories.add(category);
    }

    // ---- OpenGL ----

    /**
     * True (the default) when this engine calls glGetError after the sensitive GL calls
     * ({@code EngineConfig.setOpenGLErrorCheck}); read by {@link Logger#isGLErrorCheck()} on its threads.
     */
    public boolean isGLErrorCheck() {
        return glErrorCheck;
    }

    public void setGLErrorCheck(boolean glErrorCheck) {
        this.glErrorCheck = glErrorCheck;
    }
}
