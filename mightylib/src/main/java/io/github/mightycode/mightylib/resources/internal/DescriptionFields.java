package io.github.mightycode.mightylib.resources.internal;

import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * The fields of the JSON files that describe a resource (.sound, .music, .particles, .screeneffects): every
 * refusal names the file and the place.
 */
public final class DescriptionFields {
    private static final Pattern HEX_COLOR = Pattern.compile("#(?:[0-9a-fA-F]{2}){3,4}");

    private DescriptionFields() {}

    public static JSONObject read(Resources resources, String file) {
        try {
            return new JSONObject(FileMethods.readString(resources.sources(), file));
        } catch (JSONException e) {
            throw new ResourceException(file + ": not a JSON object", e);
        }
    }

    public interface INumber {
        void set(float value);
    }

    public static void number(JSONObject json, String field, String file, String parent, INumber setter) {
        if (!json.has(field))
            return;
        float value = number(json.get(field), file, parent + field);
        set(() -> setter.set(value), file, parent + field);
    }

    public static float number(Object value, String file, String place) {
        if (!(value instanceof Number))
            throw error(file, place, "expected a number, got " + value);
        return ((Number) value).floatValue();
    }

    public static String text(Object value, String file, String place, String expected) {
        if (!(value instanceof String) || ((String) value).isEmpty())
            throw error(file, place, "expected " + expected + ", got " + value);
        return (String) value;
    }

    public static boolean flag(Object value, String file, String place) {
        if (!(value instanceof Boolean))
            throw error(file, place, "expected true or false, got " + value);
        return (Boolean) value;
    }

    public static Color4f color(Object value, String file, String place) {
        // Each digit checked: Color4f would read a sign ("#-1+2+3")
        if (value instanceof String && HEX_COLOR.matcher((String) value).matches())
            return new Color4f((String) value);
        throw error(file, place, "expected a color \"#RRGGBB\" or \"#RRGGBBAA\", got " + value);
    }

    // The refusal of the builder, with its place
    public static void set(Runnable setter, String file, String place) {
        try {
            setter.run();
        } catch (IllegalArgumentException e) {
            throw error(file, place, e.getMessage());
        }
    }

    public static void warnUnknown(JSONObject json, Set<String> known, String file, String parent) {
        for (String field : json.keySet()) {
            if (!known.contains(field))
                Logger.Warn(Logger.CATEGORY_RESOURCES, file + ": " + parent + field + ": unknown field, ignored");
        }
    }

    public static ResourceException error(String file, String place, String message) {
        return new ResourceException(file + ": " + place + ": " + message);
    }
}
