package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import org.json.JSONException;
import org.json.JSONObject;

/** The numbers of the JSON of a save as they were written: JSONObject also takes "12" for a number, and 1.5 for 1. */
public final class SavedNumbers {
    private SavedNumbers() {}

    public static int Int(JSONObject json, String key) {
        Object value = json.get(key);
        if (!(value instanceof Integer))
            throw new JSONException("Not a whole number, " + key + ": " + value);
        return (Integer) value;
    }

    static long Long(JSONObject json, String key) {
        Object value = json.get(key);
        if (!(value instanceof Integer || value instanceof Long))
            throw new JSONException("Not a whole number, " + key + ": " + value);
        return ((Number) value).longValue();
    }

    static double Finite(JSONObject json, String key) {
        Object value = json.get(key);
        // 1e999 is a number of JSON
        if (!(value instanceof Number) || !Double.isFinite(((Number) value).doubleValue()))
            throw new JSONException("Not a finite number, " + key + ": " + value);
        return ((Number) value).doubleValue();
    }
}
