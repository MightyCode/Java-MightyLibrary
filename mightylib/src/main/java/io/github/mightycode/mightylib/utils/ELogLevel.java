package io.github.mightycode.mightylib.utils;

import java.util.Locale;

/**
 * Level of a message sent through {@link Logger}, from the most verbose to the most severe (the order compares them:
 * a threshold lets its level and the ones after it through). WARNING and ERROR are the problems.
 */
public enum ELogLevel {
    /** Verbose detail for the one who looks for a problem (each GL element loaded or unloaded); off by default. */
    DEBUG,
    /** Useful state of the program: start, windows, services, batches of resources. */
    INFO,
    /** Invalid data or setting the engine expects and recovers from (unknown property, fallback resource). */
    WARNING,
    /** Bug: incoherent state, unexpected exception, OpenGL or OpenAL error. */
    ERROR;

    /** True if this level is the other one or more severe. */
    public boolean isAtLeast(ELogLevel other) {
        return ordinal() >= other.ordinal();
    }

    /** True for WARNING and ERROR, the levels kept by the listeners of problems. */
    public boolean isProblem() {
        return isAtLeast(WARNING);
    }

    /** The level of this name, case and spaces ignored ("warn" for WARNING); null if none. */
    public static ELogLevel parse(String name) {
        if (name == null)
            return null;

        String value = name.trim().toUpperCase(Locale.ROOT);
        if (value.equals("WARN"))
            return WARNING;
        for (ELogLevel level : values()) {
            if (level.name().equals(value))
                return level;
        }
        return null;
    }
}
