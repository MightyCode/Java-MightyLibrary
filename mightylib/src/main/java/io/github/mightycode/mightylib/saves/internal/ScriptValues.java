package io.github.mightycode.mightylib.saves.internal;

import io.github.mightycode.mightylib.saves.SavedValues;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.ScriptException;

/**
 * The values a script reads and writes in a {@link SavedValues} ({@code self.saved}, the module {@code save}): a kind,
 * an integer, a number and a text, of which the kind says the one that counts.
 */
public final class ScriptValues {
    // The kinds, those of the glues (entity.lua, save.lua)
    public static final int NIL = 0;
    public static final int FALSE = 1;
    public static final int TRUE = 2;
    public static final int INTEGER = 3;
    public static final int FLOAT = 4;
    public static final int TEXT = 5;

    private ScriptValues() {}

    /** Returns a value of {@link SavedValues#get} to the script, {@code null} for none: four results. */
    public static void Give(IHostCall call, Object value) {
        int kind = NIL;
        long integer = 0;
        double number = 0;
        String text = null;
        if (value instanceof Boolean) {
            kind = (Boolean) value ? TRUE : FALSE;
        } else if (value instanceof Integer || value instanceof Long) {
            // A Long: written by the code of the game, beyond what a script writes
            kind = INTEGER;
            integer = ((Number) value).longValue();
        } else if (value instanceof Float) {
            kind = FLOAT;
            number = ((Float) value).doubleValue();
        } else if (value instanceof String) {
            kind = TEXT;
            text = (String) value;
        }
        call.result(kind);
        call.result(integer);
        call.result(number);
        call.result(text);
    }

    /**
     * Writes the value of four arguments of the call, {@link #NIL} takes it out.
     *
     * @param first the place of the kind in the arguments
     * @param what  what the script wrote, for the errors ({@code "self.saved."}, followed by the key)
     */
    public static void Take(IHostCall call, int first, SavedValues values, String key, String what) {
        int kind = call.intValue(first);
        switch (kind) {
            case NIL:
                values.remove(key);
                return;
            case FALSE:
            case TRUE:
                values.setBool(key, kind == TRUE);
                return;
            case INTEGER: {
                long value = call.integer(first + 1);
                if (value != (int) value)
                    throw new ScriptException(what + key + ": " + value + " is beyond the integers kept (32 bits)");
                values.setInt(key, (int) value);
                return;
            }
            case FLOAT:
                values.setFloat(key, (float) call.number(first + 2));
                return;
            case TEXT:
                values.setString(key, call.string(first + 3));
                return;
            default:
                throw new ScriptException(what + key + ": an entity cannot be saved");
        }
    }
}
