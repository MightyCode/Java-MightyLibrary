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

    // One value: its type, and the field of that type
    private static final class Value {
        final EPropertyType type;
        // The enum or class of the editor the value comes from, "" if none
        final String customType;
        final long integer;
        final double decimal;
        final String text;
        final MapProperties nested;

        Value(EPropertyType type, String customType, long integer, double decimal, String text, MapProperties nested) {
            this.type = type;
            this.customType = customType == null ? "" : customType;
            this.integer = integer;
            this.decimal = decimal;
            this.text = text;
            this.nested = nested;
        }
    }

    // The class of the editor these properties are an instance of ("" if none)
    private final String className;
    private final Map<String, Value> values;

    private MapProperties(String className, Map<String, Value> values) {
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
        private final Map<String, Value> values = new LinkedHashMap<>();

        private Builder() {}

        public Builder className(String className) {
            this.className = className == null ? "" : className;
            return this;
        }

        public Builder bool(String name, boolean value) {
            return put(name, new Value(EPropertyType.BOOL, "", value ? 1 : 0, value ? 1 : 0, null, null));
        }

        public Builder integer(String name, long value) {
            return integer(name, value, "");
        }

        // An integer value of an enum of the editor
        public Builder integer(String name, long value, String customType) {
            return put(name, new Value(EPropertyType.INT, customType, value, value, null, null));
        }

        public Builder decimal(String name, double value) {
            return put(name, new Value(EPropertyType.FLOAT, "", (long) value, value, null, null));
        }

        public Builder string(String name, String value) {
            return string(name, value, "");
        }

        // A text value of an enum of the editor
        public Builder string(String name, String value, String customType) {
            return put(name, new Value(EPropertyType.STRING, customType, 0, 0, Objects.requireNonNull(value, name),
                    null));
        }

        // 0xAARRGGBB
        public Builder color(String name, int argb) {
            return put(name, new Value(EPropertyType.COLOR, "", argb, argb, null, null));
        }

        // A logical path of the sources
        public Builder file(String name, String logicalPath) {
            return put(name, new Value(EPropertyType.FILE, "", 0, 0, Objects.requireNonNull(logicalPath, name), null));
        }

        // The id of an object of the same map, 0 for none
        public Builder object(String name, int objectId) {
            return put(name, new Value(EPropertyType.OBJECT, "", objectId, objectId, null, null));
        }

        // Nested properties, of their class (nested.className())
        public Builder nested(String name, MapProperties nested) {
            Objects.requireNonNull(nested, name);
            return put(name, new Value(EPropertyType.CLASS, nested.className, 0, 0, null, nested));
        }

        /**
         * Every value of these properties, each replacing the one of the same name; the class too when they have
         * one. Two nested values of the same name are merged the same way.
         */
        public Builder putAll(MapProperties properties) {
            if (!properties.className.isEmpty())
                className = properties.className;

            for (Map.Entry<String, Value> entry : properties.values.entrySet()) {
                Value previous = values.get(entry.getKey());
                Value value = entry.getValue();
                if (previous != null && previous.type == EPropertyType.CLASS && value.type == EPropertyType.CLASS) {
                    MapProperties merged = builder().putAll(previous.nested).putAll(value.nested).build();
                    put(entry.getKey(), new Value(EPropertyType.CLASS, merged.className, 0, 0, null, merged));
                } else {
                    put(entry.getKey(), value);
                }
            }

            return this;
        }

        private Builder put(String name, Value value) {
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
        Value value = values.get(name);
        return value == null ? null : value.type;
    }

    // The enum or class of the editor this value comes from, "" if none or no value
    public String customType(String name) {
        Value value = values.get(name);
        return value == null ? "" : value.customType;
    }

    // A BOOL value, the default otherwise
    public boolean getBool(String name, boolean defaultValue) {
        Value value = values.get(name);
        return (value != null && value.type == EPropertyType.BOOL) ? value.integer != 0 : defaultValue;
    }

    // An INT or OBJECT value, the default otherwise (a long value is cut to an int)
    public int getInt(String name, int defaultValue) {
        Value value = values.get(name);
        return value != null && (value.type == EPropertyType.INT || value.type == EPropertyType.OBJECT)
                ? (int) value.integer : defaultValue;
    }

    public long getLong(String name, long defaultValue) {
        Value value = values.get(name);
        return value != null && value.type == EPropertyType.INT ? value.integer : defaultValue;
    }

    // A FLOAT or INT value, the default otherwise
    public float getFloat(String name, float defaultValue) {
        return (float) getDouble(name, defaultValue);
    }

    public double getDouble(String name, double defaultValue) {
        Value value = values.get(name);
        return value != null && (value.type == EPropertyType.FLOAT || value.type == EPropertyType.INT)
                ? value.decimal : defaultValue;
    }

    // A STRING value (an enum included), the default otherwise
    public String getString(String name, String defaultValue) {
        Value value = values.get(name);
        return value != null && value.type == EPropertyType.STRING ? value.text : defaultValue;
    }

    // A FILE value: the logical path of the sources, the default otherwise
    public String getFile(String name, String defaultValue) {
        Value value = values.get(name);
        return value != null && value.type == EPropertyType.FILE ? value.text : defaultValue;
    }

    // An OBJECT value: the id of an object of the same map (TileMap.object), 0 for none, the default otherwise
    public int getObject(String name, int defaultValue) {
        Value value = values.get(name);
        return value != null && value.type == EPropertyType.OBJECT ? (int) value.integer : defaultValue;
    }

    // A COLOR value, 0xAARRGGBB, the default otherwise
    public int getColorArgb(String name, int defaultValue) {
        Value value = values.get(name);
        return value != null && value.type == EPropertyType.COLOR ? (int) value.integer : defaultValue;
    }

    /**
     * A COLOR value written in this color (components from 0 to 1): true, false without it (out unchanged).
     */
    public boolean getColor(String name, Color4f out) {
        Value value = values.get(name);
        if (value == null || value.type != EPropertyType.COLOR)
            return false;

        int argb = (int) value.integer;
        out.set(((argb >> 16) & 0xFF) / 255f, ((argb >> 8) & 0xFF) / 255f, (argb & 0xFF) / 255f,
                ((argb >>> 24) & 0xFF) / 255f);
        return true;
    }

    // A CLASS value: the nested properties, EMPTY otherwise
    public MapProperties getNested(String name) {
        Value value = values.get(name);
        return value != null && value.type == EPropertyType.CLASS ? value.nested : EMPTY;
    }

    // The values for the debug: name -> {type, value}
    public JSONObject toJSON() {
        JSONObject json = new JSONObject();
        if (!className.isEmpty())
            json.put("class", className);

        JSONObject all = new JSONObject();
        for (Map.Entry<String, Value> entry : values.entrySet()) {
            Value value = entry.getValue();
            JSONObject one = new JSONObject().put("type", value.type.name().toLowerCase(java.util.Locale.ROOT));
            if (!value.customType.isEmpty())
                one.put("customType", value.customType);
            switch (value.type) {
                case BOOL:
                    one.put("value", value.integer != 0);
                    break;
                case INT:
                case OBJECT:
                    one.put("value", value.integer);
                    break;
                case FLOAT:
                    one.put("value", value.decimal);
                    break;
                case COLOR:
                    one.put("value", String.format("#%08x", (int) value.integer));
                    break;
                case CLASS:
                    one.put("value", value.nested.toJSON());
                    break;
                case STRING:
                case FILE:
                default:
                    one.put("value", value.text);
                    break;
            }
            all.put(entry.getKey(), one);
        }
        json.put("properties", all);
        return json;
    }

    @Override
    public String toString() {
        return toJSON().toString();
    }
}
