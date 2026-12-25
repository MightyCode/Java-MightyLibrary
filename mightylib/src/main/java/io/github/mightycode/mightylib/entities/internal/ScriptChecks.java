package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.scripting.ScriptException;

/** The values the scripts give to the objects of the engine. */
final class ScriptChecks {
    private ScriptChecks() {}

    /**
     * Runs what gives the value; its refusal is an error of the script.
     * @throws ScriptException for an IllegalArgumentException: "where: ..."
     */
    static void Check(Runnable set, String where) {
        try {
            set.run();
        } catch (IllegalArgumentException e) {
            throw new ScriptException(where + ": " + e.getMessage());
        }
    }
}
