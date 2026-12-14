package io.github.mightycode.mightylib.entities;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Values kept across the loads of a map and the sessions of the game ({@link EntityStates}): the state of one entity
 * of a map ({@link Entity#state()}: a lever pulled), of a map ({@link EntityStates#map}: a room completed) or of the
 * game ({@link EntityStates#global()}). Typed values (boolean, int, float, string: what a save describes simply), each
 * read with its default when absent or of another type (a float also reads an int). The flag
 * {@link #isRemovedForGood()} is meaningful for the state of an entity only.
 */
public final class EntityState {
    private final Map<String, Object> values = new LinkedHashMap<>();
    private boolean removedForGood;

    EntityState() {}

    /** True when the key has a value. */
    public boolean has(String key) {
        return values.containsKey(key);
    }

    /** The keys that have a value, in their order of first writing, read-only. */
    public Set<String> keys() {
        return Collections.unmodifiableSet(values.keySet());
    }

    /** True when it has no value and is not removed for good. */
    public boolean isEmpty() {
        return values.isEmpty() && !removedForGood;
    }

    /** Takes a value out; false when there was none. */
    public boolean remove(String key) {
        return values.remove(key) != null;
    }

    /** The value of a key as it is stored (Boolean, Integer, Float, String), {@code null} for none. */
    public Object get(String key) {
        return values.get(key);
    }

    public boolean getBool(String key, boolean defaultValue) {
        Object value = values.get(key);
        return value instanceof Boolean ? (Boolean) value : defaultValue;
    }

    public EntityState setBool(String key, boolean value) {
        values.put(checked(key), value);
        return this;
    }

    public int getInt(String key, int defaultValue) {
        Object value = values.get(key);
        return value instanceof Integer ? (Integer) value : defaultValue;
    }

    public EntityState setInt(String key, int value) {
        values.put(checked(key), value);
        return this;
    }

    /** The float of a key, an int read as a float. */
    public float getFloat(String key, float defaultValue) {
        Object value = values.get(key);
        if (value instanceof Float)
            return (Float) value;
        return value instanceof Integer ? ((Integer) value).floatValue() : defaultValue;
    }

    public EntityState setFloat(String key, float value) {
        if (!Float.isFinite(value))
            throw new IllegalArgumentException("A saved float is finite: " + key + " = " + value);
        values.put(checked(key), value);
        return this;
    }

    public String getString(String key, String defaultValue) {
        Object value = values.get(key);
        return value instanceof String ? (String) value : defaultValue;
    }

    public EntityState setString(String key, String value) {
        values.put(checked(key), Objects.requireNonNull(value, "value"));
        return this;
    }

    /**
     * True when the entity was removed for good (a key picked up, an enemy beaten for ever): {@link EntityWorld#spawnMap}
     * no longer makes it.
     */
    public boolean isRemovedForGood() {
        return removedForGood;
    }

    /** See {@link #isRemovedForGood()}. */
    public EntityState setRemovedForGood(boolean removedForGood) {
        this.removedForGood = removedForGood;
        return this;
    }

    /** Takes every value out and the flag down. */
    public void clear() {
        values.clear();
        removedForGood = false;
    }

    private static String checked(String key) {
        Objects.requireNonNull(key, "key");
        if (key.isEmpty())
            throw new IllegalArgumentException("A saved value has a key");
        return key;
    }

    Map<String, Object> values() {
        return values;
    }

    @Override
    public String toString() {
        return (removedForGood ? "removed for good " : "") + values;
    }
}
