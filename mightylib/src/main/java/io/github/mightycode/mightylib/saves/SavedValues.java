package io.github.mightycode.mightylib.saves;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Values that a save keeps, by name: booleans, integers (up to 64 bits), floats and texts. Each is read with a
 * default, given back when the key is absent or has a value of another type. One thread, the one of its owner.
 */
public final class SavedValues {
    private final Map<String, Object> values = new LinkedHashMap<>();

    /** Without any value. */
    public SavedValues() {}

    /** True when the key has a value. */
    public boolean has(String key) {
        return values.containsKey(key);
    }

    /** The keys that have a value, in their order of first writing, read-only. */
    public Set<String> keys() {
        return Collections.unmodifiableSet(values.keySet());
    }

    /** True when it has no value. */
    public boolean isEmpty() {
        return values.isEmpty();
    }

    /** Takes a value out; false when there was none. */
    public boolean remove(String key) {
        return values.remove(key) != null;
    }

    /**
     * The value of a key as it is stored: Boolean, Integer, Long (an integer beyond 32 bits only), Float or String;
     * {@code null} for none.
     */
    public Object get(String key) {
        return values.get(key);
    }

    public boolean getBool(String key, boolean defaultValue) {
        Object value = values.get(key);
        return value instanceof Boolean ? (Boolean) value : defaultValue;
    }

    public SavedValues setBool(String key, boolean value) {
        values.put(checked(key), value);
        return this;
    }

    /** The integer of a key; the default for one beyond 32 bits ({@link #getLong}). */
    public int getInt(String key, int defaultValue) {
        Object value = values.get(key);
        return value instanceof Integer ? (Integer) value : defaultValue;
    }

    public SavedValues setInt(String key, int value) {
        values.put(checked(key), value);
        return this;
    }

    /** The integer of a key, written by {@link #setLong} or {@link #setInt}. */
    public long getLong(String key, long defaultValue) {
        Object value = values.get(key);
        return value instanceof Integer || value instanceof Long ? ((Number) value).longValue() : defaultValue;
    }

    /** An integer of 64 bits: a seed, a date in milliseconds. */
    public SavedValues setLong(String key, long value) {
        checked(key);
        // As a file read again gives it: the same type before and after
        if (value == (int) value)
            values.put(key, (int) value);
        else
            values.put(key, value);
        return this;
    }

    /** The float of a key; an integer is read as a float. */
    public float getFloat(String key, float defaultValue) {
        Object value = values.get(key);
        return value instanceof Number ? ((Number) value).floatValue() : defaultValue;
    }

    /** @throws IllegalArgumentException for an infinite value or NaN, which a file can't keep */
    public SavedValues setFloat(String key, float value) {
        if (!Float.isFinite(value))
            throw new IllegalArgumentException("A saved float is finite: " + key + " = " + value);
        values.put(checked(key), value);
        return this;
    }

    public String getString(String key, String defaultValue) {
        Object value = values.get(key);
        return value instanceof String ? (String) value : defaultValue;
    }

    /** The text is not {@code null}: {@link #remove} takes a value out. */
    public SavedValues setString(String key, String value) {
        values.put(checked(key), Objects.requireNonNull(value, "value"));
        return this;
    }

    /** Takes every value out. */
    public void clear() {
        values.clear();
    }

    private static String checked(String key) {
        Objects.requireNonNull(key, "key");
        if (key.isEmpty())
            throw new IllegalArgumentException("A saved value has a key");
        return key;
    }

    @Override
    public String toString() {
        return values.toString();
    }
}
