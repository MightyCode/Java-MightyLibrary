package io.github.mightycode.mightylib.resources.screeneffect;

import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectPreset;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.internal.DescriptionFields;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static io.github.mightycode.mightylib.resources.internal.DescriptionFields.*;

/**
 * Reads the JSON format of the engine for a preset of full screen effects (.screeneffects), the values of the
 * parameters by the name of their effect:
 * <pre>{@code
 * { "effects": {
 *     "grading":  { "lut": "ember", "intensity": 0.8 },
 *     "vignette": { "radius": 0.5, "softness": 0.9, "color": "#26000099" },
 *     "bloom":    { "strength": 1.2, "tint": [1, 0.6, 0.4, 1] } } }
 * }</pre>
 * A value is a number, a vector of 2 to 4 numbers {@code [x, y]}, a color {@code "#RRGGBB"} or {@code "#RRGGBBAA"}
 * (or its 4 numbers, from 0 to 1), or the name of the texture of a color lookup table. The preset has the name of its
 * file. Its effects and parameters are those of the chain it is applied to: a name or a kind of value the chain does
 * not have is told then. An unknown field beside {@code effects}: a WARNING. Every error names the file and the place
 * ({@code effects.vignette.color}).
 */
public final class ScreenEffectPresetReader implements IResourceReader<ScreenEffectPresetData> {
    private static final Set<String> FIELDS = Set.of("effects");

    @Override
    public Class<ScreenEffectPresetData> type() {
        return ScreenEffectPresetData.class;
    }

    @Override
    public List<String> extensions() {
        return List.of(".screeneffects");
    }

    // The textures of the tables are found by the loader
    @Override
    public void read(ScreenEffectPresetData data, Resources resources) {
        String file = data.path();
        JSONObject json = DescriptionFields.read(resources, file);
        warnUnknown(json, FIELDS, file, "");
        JSONObject effects = object(json.opt("effects"), file, "effects", "effect");

        ScreenEffectPreset preset = new ScreenEffectPreset(data.getDataName());
        // In alphabetical order: a JSON object has none
        for (String effect : new TreeSet<>(effects.keySet())) {
            String place = "effects." + effect;
            JSONObject values = object(effects.get(effect), file, place, "parameter");
            for (String parameter : new TreeSet<>(values.keySet()))
                value(preset, effect, parameter, values.get(parameter), file, place + "." + parameter);
        }
        data.setPreset(preset);
    }

    private static JSONObject object(Object value, String file, String place, String key) {
        if (!(value instanceof JSONObject))
            throw error(file, place, "expected an object of values by " + key + ", got " + value);
        return (JSONObject) value;
    }

    // The kind of the parameter is checked when the preset is applied: the file knows no chain
    private static void value(ScreenEffectPreset preset, String effect, String parameter, Object value, String file,
                              String place) {
        if (value instanceof Number)
            preset.set(effect, parameter, number(value, file, place));
        else if (value instanceof JSONArray)
            vector(preset, effect, parameter, (JSONArray) value, file, place);
        else if (value instanceof String && ((String) value).startsWith("#"))
            preset.setColor(effect, parameter, color(value, file, place));
        else
            preset.setTexture(effect, parameter, text(value, file, place, "a number, 2 to 4 numbers [x, y], a color "
                    + "\"#RRGGBB\" or \"#RRGGBBAA\", or the name of a texture"));
    }

    private static void vector(ScreenEffectPreset preset, String effect, String parameter, JSONArray json, String file,
                               String place) {
        int size = json.length();
        if (size < 2 || size > 4)
            throw error(file, place, "expected 2 to 4 numbers, got " + json);
        float[] numbers = new float[size];
        for (int i = 0; i < size; ++i)
            numbers[i] = number(json.get(i), file, place + "[" + i + "]");
        if (size == 2)
            preset.set(effect, parameter, numbers[0], numbers[1]);
        else if (size == 3)
            preset.set(effect, parameter, numbers[0], numbers[1], numbers[2]);
        else
            preset.set(effect, parameter, numbers[0], numbers[1], numbers[2], numbers[3]);
    }
}
