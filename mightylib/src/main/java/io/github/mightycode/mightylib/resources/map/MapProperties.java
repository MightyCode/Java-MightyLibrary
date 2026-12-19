package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.apiguardian.api.API;
import org.json.JSONObject;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * Typed values by name of a map, a layer, an object or a tile, read only: built by the reader of the file (Builder),
 * read by the game with a default for a missing name or another type. The primitive getters allocate nothing. Their
 * meaning belongs to the game; a value may also name the custom type it comes from (an enum or a class of the editor,
 * {@link #customType}).
 */
@API(status = EXPERIMENTAL)
public final class MapProperties {
    public static final MapProperties EMPTY = new MapProperties("", new LinkedHashMap<>());

    // The class of the editor these properties are an instance of ("" if none)
    private final String className;
    private final Map<String, PropertyValue> values;

    private MapProperties(String className, Map<String, PropertyValue> values) {
        this.className = className;
        this.values = values;
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * Fills properties value by value; a later value of the same name replaces the earlier one (merge: defaults of
     * the class, then the template, then the object).
     */
    public static final class Builder {
        private String className = "";
        private final Map<String, PropertyValue> values = new LinkedHashMap<>();

        private Builder() {}

        public Builder className(String className) {
            this.className = className == null ? "" : className;
            return this;
        }

        public Builder bool(String name, boolean value) {
            return put(name, PropertyValue.bool(value));
        }

        public Builder integer(String name, long value) {
            return integer(name, value, "");
        }

        // An integer value of an enum of the editor
        public Builder integer(String name, long value, String customType) {
            return put(name, PropertyValue.integer(value, customType));
        }

        public Builder decimal(String name, double value) {
            return put(name, PropertyValue.decimal(value));
        }

        public Builder string(String name, String value) {
            return string(name, value, "");
        }

        // A text value of an enum of the editor
        public Builder string(String name, String value, String customType) {
            return put(name, PropertyValue.string(value, customType, name));
        }

        // 0xAARRGGBB
        public Builder color(String name, int argb) {
            return put(name, PropertyValue.color(argb));
        }

        // A logical path of the sources
        public Builder file(String name, String logicalPath) {
            return put(name, PropertyValue.file(logicalPath, name));
        }

        // The id of an object of the same map, 0 for none
        public Builder object(String name, int objectId) {
            return put(name, PropertyValue.object(objectId));
        }

        // Nested properties, of their class (nested.className())
        public Builder nested(String name, MapProperties nested) {
            return put(name, PropertyValue.nested(nested, name));
        }

        // A list of values without names
        public Builder list(String name, MapPropertyList list) {
            return put(name, PropertyValue.list(list, name));
        }

        /**
         * Every value of these properties, each replacing the one of the same name; the class too when they have
         * one. Two nested values of the same name are merged the same way; a list replaces the earlier one whole.
         */
        public Builder putAll(MapProperties properties) {
            if (!properties.className.isEmpty())
                className = properties.className;

            for (Map.Entry<String, PropertyValue> entry : properties.values.entrySet()) {
                PropertyValue previous = values.get(entry.getKey());
                PropertyValue value = entry.getValue();
                if (previous != null && previous.type == EPropertyType.CLASS && value.type == EPropertyType.CLASS) {
                    MapProperties merged = builder().putAll(previous.nested).putAll(value.nested).build();
                    put(entry.getKey(), PropertyValue.nested(merged, entry.getKey()));
                } else {
                    put(entry.getKey(), value);
                }
            }

            return this;
        }

        private Builder put(String name, PropertyValue value) {
            values.put(Objects.requireNonNull(name, "name"), value);
            return this;
        }

        public MapProperties build() {
            if (values.isEmpty() && className.isEmpty())
                return EMPTY;

            return new MapProperties(className, new LinkedHashMap<>(values));
        }
    }

    // The class of the editor these properties are an instance of, "" if none
    public String className() {
        return className;
    }

    // The names, in the order of the file; unmodifiable
    public Set<String> names() {
        return Collections.unmodifiableSet(values.keySet());
    }

    public boolean isEmpty() {
        return values.isEmpty();
    }

    public boolean has(String name) {
        return values.containsKey(name);
    }

    // The type of this value, null if there is none
    public EPropertyType type(String name) {
        PropertyValue value = values.get(name);
        return value == null ? null : value.type;
    }

    // The enum or class of the editor this value comes from, "" if none or no value
    public String customType(String name) {
        PropertyValue value = values.get(name);
        return value == null ? "" : value.customType;
    }

    // A BOOL value, the default otherwise
    public boolean getBool(String name, boolean defaultValue) {
        return PropertyValue.getBool(values.get(name), defaultValue);
    }

    // An INT or OBJECT value, the default otherwise (a long value is cut to an int)
    public int getInt(String name, int defaultValue) {
        return PropertyValue.getInt(values.get(name), defaultValue);
    }

    public long getLong(String name, long defaultValue) {
        return PropertyValue.getLong(values.get(name), defaultValue);
    }

    // A FLOAT or INT value, the default otherwise
    public float getFloat(String name, float defaultValue) {
        return (float) getDouble(name, defaultValue);
    }

    public double getDouble(String name, double defaultValue) {
        return PropertyValue.getDouble(values.get(name), defaultValue);
    }

    // A STRING value (an enum included), the default otherwise
    public String getString(String name, String defaultValue) {
        return PropertyValue.getString(values.get(name), defaultValue);
    }

    // A FILE value: the logical path of the sources, the default otherwise
    public String getFile(String name, String defaultValue) {
        return PropertyValue.getFile(values.get(name), defaultValue);
    }

    // An OBJECT value: the id of an object of the same map (TileMap.object), 0 for none, the default otherwise
    public int getObject(String name, int defaultValue) {
        return PropertyValue.getObject(values.get(name), defaultValue);
    }

    // A COLOR value, 0xAARRGGBB, the default otherwise
    public int getColorArgb(String name, int defaultValue) {
        return PropertyValue.getColorArgb(values.get(name), defaultValue);
    }

    /**
     * A COLOR value written in this color (components from 0 to 1): true, false without it (out unchanged).
     */
    public boolean getColor(String name, Color4f out) {
        return PropertyValue.getColor(values.get(name), out);
    }

    // A CLASS value: the nested properties, EMPTY otherwise
    public MapProperties getNested(String name) {
        return PropertyValue.getNested(values.get(name));
    }

    /** A LIST value, {@link MapPropertyList#EMPTY} when there is none or the value is of another type. */
    public MapPropertyList getList(String name) {
        return PropertyValue.getList(values.get(name));
    }

    // The values for the debug: name -> {type, value} (a list: an array of {type, value})
    public JSONObject toJSON() {
        JSONObject json = new JSONObject();
        if (!className.isEmpty())
            json.put("class", className);

        JSONObject all = new JSONObject();
        for (Map.Entry<String, PropertyValue> entry : values.entrySet())
            all.put(entry.getKey(), entry.getValue().toJSON());
        json.put("properties", all);
        return json;
    }

    @Override
    public String toString() {
        return toJSON().toString();
    }
}
