package io.github.mightycode.mightylib.algorithms;

import io.github.mightycode.mightylib.utils.Logger;

/**
 * How much an algorithm writes in the log ({@link Logger}). Algorithms are silent by default (NONE).
 */
public enum EVerbosity {
    /** Nothing is printed. */
    NONE,
    /** One summary line per run. */
    ESSENTIAL,
    /** Every step, for debugging. */
    ALL;

    public boolean allows(EVerbosity required) {
        return ordinal() >= required.ordinal();
    }

    /** Sends the message to the Logger channel (INFO, category engine) when this level is at least the required one. */
    public void print(EVerbosity required, String message) {
        if (allows(required) && required != NONE)
            Logger.Info(Logger.CATEGORY_ENGINE, message);
    }
}
