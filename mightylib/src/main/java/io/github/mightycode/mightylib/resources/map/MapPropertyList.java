package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.apiguardian.api.API;
import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * Typed values without names, in order, read only: the value of a {@link EPropertyType#LIST} property (a list of
 * Tiled), its elements of any type, nested lists and classes included. Read by index with a default for an index out
 * of the list or a value of another type, as {@link MapProperties} by name; the primitive getters allocate nothing.
 */
@API(status = EXPERIMENTAL)
public final class MapPropertyList {
    /**
     * The list without value, shared: what {@link MapProperties#getList} gives for a missing property or one of
     * another type.
     */
    public static final MapPropertyList EMPTY = new MapPropertyList(new PropertyValue[0]);

    private final PropertyValue[] values;

    private MapPropertyList(PropertyValue[] values) {
        this.values = values;
    }

    /** A new builder of a list, empty. */
    public static Builder builder() {
        return new Builder();
    }

    /** Fills a list value after value, in order. */
    public static final class Builder {
        private final List<PropertyValue> values = new ArrayList<>();

        private Builder() {}

        public Builder bool(boolean value) {
            return add(PropertyValue.bool(value));
        }

        public Builder integer(long value) {
            return integer(value, "");
        }

        // An integer value of an enum of the editor
        public Builder integer(long value, String customType) {
            return add(PropertyValue.integer(value, customType));
        }

        public Builder decimal(double value) {
            return add(PropertyValue.decimal(value));
        }

        public Builder string(String value) {
            return string(value, "");
        }

        // A text value of an enum of the editor
        public Builder string(String value, String customType) {
            return add(PropertyValue.string(value, customType, "value"));
        }

        // 0xAARRGGBB
        public Builder color(int argb) {
            return add(PropertyValue.color(argb));
        }

        // A logical path of the sources
        public Builder file(String logicalPath) {
            return add(PropertyValue.file(logicalPath, "logicalPath"));
        }

        // The id of an object of the same map, 0 for none
        public Builder object(int objectId) {
            return add(PropertyValue.object(objectId));
        }

        // Nested properties, of their class (nested.className())
        public Builder nested(MapProperties nested) {
            return add(PropertyValue.nested(nested, "nested"));
        }

        // A nested list
        public Builder list(MapPropertyList list) {
            return add(PropertyValue.list(list, "list"));
        }

        private Builder add(PropertyValue value) {
            values.add(value);
            return this;
        }

        public MapPropertyList build() {
            return values.isEmpty() ? EMPTY : new MapPropertyList(values.toArray(new PropertyValue[0]));
        }
    }

    public int size() {
        return values.length;
    }

    public boolean isEmpty() {
        return values.length == 0;
    }

    private PropertyValue at(int index) {
        return index >= 0 && index < values.length ? values[index] : null;
    }

    // The type of the value at this index, null out of the list
    public EPropertyType type(int index) {
        PropertyValue value = at(index);
        return value == null ? null : value.type;
    }

    // The enum or class of the editor the value comes from, "" if none or out of the list
    public String customType(int index) {
        PropertyValue value = at(index);
        return value == null ? "" : value.customType;
    }

    // A BOOL value, the default otherwise
    public boolean getBool(int index, boolean defaultValue) {
        return PropertyValue.getBool(at(index), defaultValue);
    }

    // An INT or OBJECT value, the default otherwise (a long value is cut to an int)
    public int getInt(int index, int defaultValue) {
        return PropertyValue.getInt(at(index), defaultValue);
    }

    public long getLong(int index, long defaultValue) {
        return PropertyValue.getLong(at(index), defaultValue);
    }

    // A FLOAT or INT value, the default otherwise
    public float getFloat(int index, float defaultValue) {
        return (float) getDouble(index, defaultValue);
    }

    public double getDouble(int index, double defaultValue) {
        return PropertyValue.getDouble(at(index), defaultValue);
    }

    // A STRING value (an enum included), the default otherwise
    public String getString(int index, String defaultValue) {
        return PropertyValue.getString(at(index), defaultValue);
    }

    // A FILE value: the logical path of the sources, the default otherwise
    public String getFile(int index, String defaultValue) {
        return PropertyValue.getFile(at(index), defaultValue);
    }

    // An OBJECT value: the id of an object of the same map (TileMap.object), 0 for none, the default otherwise
    public int getObject(int index, int defaultValue) {
        return PropertyValue.getObject(at(index), defaultValue);
    }

    // A COLOR value, 0xAARRGGBB, the default otherwise
    public int getColorArgb(int index, int defaultValue) {
        return PropertyValue.getColorArgb(at(index), defaultValue);
    }

    /**
     * A COLOR value written in this color (components from 0 to 1): true, false without it (out unchanged).
     */
    public boolean getColor(int index, Color4f out) {
        return PropertyValue.getColor(at(index), out);
    }

    // A CLASS value: the nested properties, MapProperties.EMPTY otherwise
    public MapProperties getNested(int index) {
        return PropertyValue.getNested(at(index));
    }

    // A LIST value: the nested list, EMPTY otherwise
    public MapPropertyList getList(int index) {
        return PropertyValue.getList(at(index));
    }

    // The values for the debug: an array of {type, value}
    public JSONArray toJSON() {
        JSONArray json = new JSONArray();
        for (PropertyValue value : values)
            json.put(value.toJSON());
        return json;
    }

    @Override
    public String toString() {
        return toJSON().toString();
    }
}
