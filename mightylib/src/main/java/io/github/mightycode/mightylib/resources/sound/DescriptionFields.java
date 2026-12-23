package io.github.mightycode.mightylib.resources.sound;

import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Set;

/** The fields of the JSON files of this package (.sound, .music): every refusal names the file and the place. */
final class DescriptionFields {
    private DescriptionFields() {}

    static JSONObject read(Resources resources, String file) {
        try {
            return new JSONObject(FileMethods.readString(resources.sources(), file));
        } catch (JSONException e) {
            throw new ResourceException(file + ": not a JSON object", e);
        }
    }

    interface INumber {
        void set(float value);
    }

    static void number(JSONObject json, String field, String file, String parent, INumber setter) {
        if (!json.has(field))
            return;
        float value = number(json.get(field), file, parent + field);
        set(() -> setter.set(value), file, parent + field);
    }

    static float number(Object value, String file, String place) {
        if (!(value instanceof Number))
            throw error(file, place, "expected a number, got " + value);
        return ((Number) value).floatValue();
    }

    static String text(Object value, String file, String place, String expected) {
        if (!(value instanceof String) || ((String) value).isEmpty())
            throw error(file, place, "expected " + expected + ", got " + value);
        return (String) value;
    }

    // The refusal of the builder, with its place
    static void set(Runnable setter, String file, String place) {
        try {
            setter.run();
        } catch (IllegalArgumentException e) {
            throw error(file, place, e.getMessage());
        }
    }

    static void warnUnknown(JSONObject json, Set<String> known, String file, String parent) {
        for (String field : json.keySet()) {
            if (!known.contains(field))
                Logger.Warn(Logger.CATEGORY_RESOURCES, file + ": " + parent + field + ": unknown field, ignored");
        }
    }

    static ResourceException error(String file, String place, String message) {
        return new ResourceException(file + ": " + place + ": " + message);
    }
}
