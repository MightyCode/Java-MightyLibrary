package io.github.mightycode.mightylib.saves.internal;

import io.github.mightycode.mightylib.saves.SavedValues;
import org.json.JSONObject;

import java.math.BigInteger;

/** The values of a save in JSON: one property per key, and the strict reading of what holds them. */
public final class SavedJson {
    private SavedJson() {}

    public static JSONObject ToJson(SavedValues values) {
        JSONObject json = new JSONObject();
        for (String key : values.keys())
            json.put(key, values.get(key));
        return json;
    }

    /**
     * Adds the properties to these values.
     * @throws IllegalArgumentException for a property that is not a boolean, a number nor a text, an integer beyond
     *                                  64 bits, a float too large, an empty key
     */
    public static void Read(JSONObject json, SavedValues values) {
        for (String key : json.keySet())
            Read(key, json.get(key), values);
    }

    /** Adds one property, refused as by {@link #Read(JSONObject, SavedValues)}: the values then stay the same. */
    public static void Read(String key, Object value, SavedValues values) {
        if (value instanceof Boolean)
            values.setBool(key, (Boolean) value);
        else if (value instanceof String)
            values.setString(key, (String) value);
        else if (value instanceof Integer || value instanceof Long)
            values.setLong(key, ((Number) value).longValue());
        else if (value instanceof BigInteger)
            throw new IllegalArgumentException("The value " + key + " is an integer beyond 64 bits: " + value);
        else if (value instanceof Number)
            values.setFloat(key, ((Number) value).floatValue());
        else
            throw new IllegalArgumentException("The value " + key + " is not a boolean, a number nor a text: " + value);
    }
}
