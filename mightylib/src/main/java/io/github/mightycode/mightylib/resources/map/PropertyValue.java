package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.json.JSONObject;

import java.util.Locale;
import java.util.Objects;

// One typed value of MapProperties (by name) or MapPropertyList (by index): its type, and the field of that type. The
// readers take a missing value (null) or one of another type as the default, the same rules for both
final class PropertyValue {
    final EPropertyType type;
    // The enum or class of the editor the value comes from, "" if none
    final String customType;
    final long integer;
    final double decimal;
    final String text;
    final MapProperties nested;
    final MapPropertyList list;

    private PropertyValue(EPropertyType type, String customType, long integer, double decimal, String text,
                          MapProperties nested, MapPropertyList list) {
        this.type = type;
        this.customType = customType == null ? "" : customType;
        this.integer = integer;
        this.decimal = decimal;
        this.text = text;
        this.nested = nested;
        this.list = list;
    }

    static PropertyValue bool(boolean value) {
        return new PropertyValue(EPropertyType.BOOL, "", value ? 1 : 0, value ? 1 : 0, null, null, null);
    }

    static PropertyValue integer(long value, String customType) {
        return new PropertyValue(EPropertyType.INT, customType, value, value, null, null, null);
    }

    static PropertyValue decimal(double value) {
        return new PropertyValue(EPropertyType.FLOAT, "", (long) value, value, null, null, null);
    }

    static PropertyValue string(String value, String customType, String what) {
        return new PropertyValue(EPropertyType.STRING, customType, 0, 0, Objects.requireNonNull(value, what), null,
                null);
    }

    static PropertyValue color(int argb) {
        return new PropertyValue(EPropertyType.COLOR, "", argb, argb, null, null, null);
    }

    static PropertyValue file(String logicalPath, String what) {
        return new PropertyValue(EPropertyType.FILE, "", 0, 0, Objects.requireNonNull(logicalPath, what), null, null);
    }

    static PropertyValue object(int objectId) {
        return new PropertyValue(EPropertyType.OBJECT, "", objectId, objectId, null, null, null);
    }

    static PropertyValue nested(MapProperties nested, String what) {
        Objects.requireNonNull(nested, what);
        return new PropertyValue(EPropertyType.CLASS, nested.className(), 0, 0, null, nested, null);
    }

    static PropertyValue list(MapPropertyList list, String what) {
        return new PropertyValue(EPropertyType.LIST, "", 0, 0, null, null, Objects.requireNonNull(list, what));
    }

    // Readers of a value maybe missing (null)

    static boolean getBool(PropertyValue value, boolean defaultValue) {
        return value != null && value.type == EPropertyType.BOOL ? value.integer != 0 : defaultValue;
    }

    // INT or OBJECT, a long value cut to an int
    static int getInt(PropertyValue value, int defaultValue) {
        return value != null && (value.type == EPropertyType.INT || value.type == EPropertyType.OBJECT)
                ? (int) value.integer : defaultValue;
    }

    static long getLong(PropertyValue value, long defaultValue) {
        return value != null && value.type == EPropertyType.INT ? value.integer : defaultValue;
    }

    // FLOAT or INT
    static double getDouble(PropertyValue value, double defaultValue) {
        return value != null && (value.type == EPropertyType.FLOAT || value.type == EPropertyType.INT)
                ? value.decimal : defaultValue;
    }

    static String getString(PropertyValue value, String defaultValue) {
        return value != null && value.type == EPropertyType.STRING ? value.text : defaultValue;
    }

    static String getFile(PropertyValue value, String defaultValue) {
        return value != null && value.type == EPropertyType.FILE ? value.text : defaultValue;
    }

    static int getObject(PropertyValue value, int defaultValue) {
        return value != null && value.type == EPropertyType.OBJECT ? (int) value.integer : defaultValue;
    }

    static int getColorArgb(PropertyValue value, int defaultValue) {
        return value != null && value.type == EPropertyType.COLOR ? (int) value.integer : defaultValue;
    }

    static boolean getColor(PropertyValue value, Color4f out) {
        if (value == null || value.type != EPropertyType.COLOR)
            return false;

        int argb = (int) value.integer;
        out.set(((argb >> 16) & 0xFF) / 255f, ((argb >> 8) & 0xFF) / 255f, (argb & 0xFF) / 255f,
                ((argb >>> 24) & 0xFF) / 255f);
        return true;
    }

    static MapProperties getNested(PropertyValue value) {
        return value != null && value.type == EPropertyType.CLASS ? value.nested : MapProperties.EMPTY;
    }

    static MapPropertyList getList(PropertyValue value) {
        return value != null && value.type == EPropertyType.LIST ? value.list : MapPropertyList.EMPTY;
    }

    // {type, customType, value} for the debug
    JSONObject toJSON() {
        JSONObject one = new JSONObject().put("type", type.name().toLowerCase(Locale.ROOT));
        if (!customType.isEmpty())
            one.put("customType", customType);
        switch (type) {
            case BOOL:
                one.put("value", integer != 0);
                break;
            case INT:
            case OBJECT:
                one.put("value", integer);
                break;
            case FLOAT:
                one.put("value", decimal);
                break;
            case COLOR:
                one.put("value", String.format("#%08x", (int) integer));
                break;
            case CLASS:
                one.put("value", nested.toJSON());
                break;
            case LIST:
                one.put("value", list.toJSON());
                break;
            case STRING:
            case FILE:
            default:
                one.put("value", text);
                break;
        }
        return one;
    }
}
