package io.github.mightycode.mightylib.resources.sound;

import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.internal.DescriptionFields;
import io.github.mightycode.mightylib.sounds.ESoundOrder;
import io.github.mightycode.mightylib.sounds.ESoundPriority;
import io.github.mightycode.mightylib.sounds.ISoundFalloff;
import io.github.mightycode.mightylib.sounds.internal.SoundPriorities;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.github.mightycode.mightylib.resources.internal.DescriptionFields.*;

/**
 * Reads the JSON format of the engine for a sound drawn from several files (.sound):
 * <pre>{@code
 * { "variants": ["step1", "step2", { "name": "step3", "weight": 0.5, "volume": 0.8, "pitch": 1.1 }],
 *   "order": "shuffle", "volume": [0.9, 1], "pitch": [0.95, 1.05],
 *   "node": "sfx", "priority": "low", "range": 200, "fullVolumeRadius": 16,
 *   "falloff": "quadratic", "panWidth": 100,
 *   "maxVoices": 4, "minInterval": 0.05 }
 * }</pre>
 * Only {@code variants} is required: names of sounds, or objects with their settings. {@code order}: random (by
 * default), sequence or shuffle ({@link ESoundOrder}). {@code volume} and {@code pitch}: a number, or the lowest and the
 * highest one, drawn at each launch. {@code priority}: low, normal, high or always. {@code falloff}: linear or quadratic
 * (one of the game: {@link SoundDescription.Builder#falloff}). Distances in units, {@code minInterval} in real seconds.
 * An unknown field: a WARNING. Every error names the file and the place ({@code variants[2].weight}).
 */
public final class SoundDescriptionReader implements IResourceReader<SoundData> {
    private static final Set<String> FIELDS = Set.of("variants", "order", "volume", "pitch", "node", "priority",
            "range", "fullVolumeRadius", "falloff", "panWidth", "maxVoices", "minInterval");
    private static final Set<String> VARIANT_FIELDS = Set.of("name", "weight", "volume", "pitch");
    private static final Map<String, ESoundOrder> ORDERS = Map.of("random", ESoundOrder.RANDOM,
            "sequence", ESoundOrder.SEQUENCE, "shuffle", ESoundOrder.SHUFFLE);
    private static final Map<String, ISoundFalloff> FALLOFFS = Map.of("linear", ISoundFalloff.LINEAR,
            "quadratic", ISoundFalloff.QUADRATIC);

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
        JSONObject json = DescriptionFields.read(resources, file);
        warnUnknown(json, FIELDS, file, "");

        SoundDescription.Builder builder = SoundDescription.builder();
        variants(builder, json.opt("variants"), file);
        if (json.has("order"))
            builder.order(named(json, "order", ORDERS, "random, sequence or shuffle", file));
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
        if (json.has("falloff"))
            builder.falloff(named(json, "falloff", FALLOFFS, "linear or quadratic", file));
        number(json, "panWidth", file, "", builder::panWidth);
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

    private static <T> T named(JSONObject json, String field, Map<String, T> values, String names, String file) {
        Object name = json.get(field);
        T value = name instanceof String ? values.get(name) : null;
        if (value == null)
            throw error(file, field, "expected " + names + ", got " + name);
        return value;
    }

    private interface IRange {
        void set(float min, float max);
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
}
