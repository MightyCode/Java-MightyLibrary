package io.github.mightycode.mightylib.resources.sound;

import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.sounds.ESoundPriority;
import io.github.mightycode.mightylib.sounds.internal.SoundPriorities;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;
import java.util.Set;

/**
 * Reads the JSON format of the engine for a sound drawn from several files (.sound):
 * <pre>{@code
 * { "variants": ["step1", "step2", { "name": "step3", "weight": 0.5, "volume": 0.8, "pitch": 1.1 }],
 *   "volume": [0.9, 1], "pitch": [0.95, 1.05],
 *   "node": "sfx", "priority": "low", "range": 200, "fullVolumeRadius": 16,
 *   "maxVoices": 4, "minInterval": 0.05 }
 * }</pre>
 * Only {@code variants} is required: names of sounds, or objects with their settings. {@code volume} and {@code pitch}:
 * a number, or the lowest and the highest one, drawn at each launch. {@code priority}: low, normal, high or always.
 * Distances in units, {@code minInterval} in real seconds. An unknown field: a WARNING. Every error names the file and
 * the place ({@code variants[2].weight}).
 */
public final class SoundDescriptionReader implements IResourceReader<SoundData> {
    private static final Set<String> FIELDS = Set.of("variants", "volume", "pitch", "node", "priority", "range",
            "fullVolumeRadius", "maxVoices", "minInterval");
    private static final Set<String> VARIANT_FIELDS = Set.of("name", "weight", "volume", "pitch");

    @Override
    public Class<SoundData> type() {
        return SoundData.class;
    }

    @Override
    public List<String> extensions() {
        return List.of(".sound");
    }

    // The variants are found, and made dependencies, by the loader
    @Override
    public void read(SoundData data, Resources resources) {
        String file = data.path();
        JSONObject json;
        try {
            json = new JSONObject(FileMethods.readString(resources.sources(), file));
        } catch (JSONException e) {
            throw new ResourceException(file + ": not a JSON object", e);
        }
        warnUnknown(json, FIELDS, file, "");

        SoundDescription.Builder builder = SoundDescription.builder();
        variants(builder, json.opt("variants"), file);
        range(json, "volume", file, builder::volume);
        range(json, "pitch", file, builder::pitch);
        if (json.has("node"))
            builder.node(text(json.get("node"), file, "node", "the name of a node of the gain tree"));
        if (json.has("priority")) {
            ESoundPriority priority = json.get("priority") instanceof String
                    ? SoundPriorities.Of(json.getString("priority")) : null;
            if (priority == null)
                throw error(file, "priority", "expected " + SoundPriorities.NAMES + ", got " + json.get("priority"));
            builder.priority(priority);
        }
        number(json, "range", file, "", builder::range);
        number(json, "fullVolumeRadius", file, "", builder::fullVolumeRadius);
        number(json, "minInterval", file, "", builder::minInterval);
        if (json.has("maxVoices")) {
            float voices = number(json.get("maxVoices"), file, "maxVoices");
            if (voices != (int) voices)
                throw error(file, "maxVoices", "expected an integer, got " + json.get("maxVoices"));
            set(() -> builder.maxVoices((int) voices), file, "maxVoices");
        }
        data.setDescription(builder.build());
    }

    private static void variants(SoundDescription.Builder builder, Object value, String file) {
        if (!(value instanceof JSONArray) || ((JSONArray) value).isEmpty())
            throw error(file, "variants", "expected an array of at least one sound");
        JSONArray variants = (JSONArray) value;
        for (int i = 0; i < variants.length(); ++i) {
            Object variant = variants.get(i);
            String place = "variants[" + i + "]";
            if (!(variant instanceof JSONObject)) {
                builder.variant(text(variant, file, place, "the name of a sound or an object"));
                continue;
            }
            JSONObject json = (JSONObject) variant;
            warnUnknown(json, VARIANT_FIELDS, file, place + ".");
            builder.variant(text(json.opt("name"), file, place + ".name", "the name of a sound"));
            number(json, "weight", file, place + ".", builder::variantWeight);
            number(json, "volume", file, place + ".", builder::variantVolume);
            number(json, "pitch", file, place + ".", builder::variantPitch);
        }
    }

    private interface INumber {
        void set(float value);
    }

    private interface IRange {
        void set(float min, float max);
    }

    private static void number(JSONObject json, String field, String file, String parent, INumber setter) {
        if (!json.has(field))
            return;
        float value = number(json.get(field), file, parent + field);
        set(() -> setter.set(value), file, parent + field);
    }

    // A number, or the array of the lowest and the highest one
    private static void range(JSONObject json, String field, String file, IRange setter) {
        if (!json.has(field))
            return;
        Object value = json.get(field);
        if (!(value instanceof JSONArray)) {
            float number = number(value, file, field);
            set(() -> setter.set(number, number), file, field);
            return;
        }
        JSONArray array = (JSONArray) value;
        if (array.length() != 2)
            throw error(file, field, "expected a number or [lowest, highest], got " + array);
        float min = number(array.get(0), file, field + "[0]");
        float max = number(array.get(1), file, field + "[1]");
        set(() -> setter.set(min, max), file, field);
    }

    private static float number(Object value, String file, String place) {
        if (!(value instanceof Number))
            throw error(file, place, "expected a number, got " + value);
        return ((Number) value).floatValue();
    }

    private static String text(Object value, String file, String place, String expected) {
        if (!(value instanceof String) || ((String) value).isEmpty())
            throw error(file, place, "expected " + expected + ", got " + value);
        return (String) value;
    }

    // The refusal of the builder, with its place
    private static void set(Runnable setter, String file, String place) {
        try {
            setter.run();
        } catch (IllegalArgumentException e) {
            throw error(file, place, e.getMessage());
        }
    }

    private static void warnUnknown(JSONObject json, Set<String> known, String file, String parent) {
        for (String field : json.keySet()) {
            if (!known.contains(field))
                Logger.Warn(Logger.CATEGORY_RESOURCES, file + ": " + parent + field + ": unknown field, ignored");
        }
    }

    private static ResourceException error(String file, String place, String message) {
        return new ResourceException(file + ": " + place + ": " + message);
    }
}
