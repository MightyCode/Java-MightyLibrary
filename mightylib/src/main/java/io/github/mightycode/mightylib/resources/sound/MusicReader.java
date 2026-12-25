package io.github.mightycode.mightylib.resources.sound;

import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.internal.DescriptionFields;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static io.github.mightycode.mightylib.resources.internal.DescriptionFields.*;

/**
 * Reads the JSON format of the engine for a music (.music):
 * <pre>{@code
 * { "layers": [{ "name": "base", "sound": "cave_base" }, { "name": "drums", "sound": "cave_drums" }],
 *   "mixes": { "exploration": { "base": 1 }, "combat": { "base": 1, "drums": 0.8 } },
 *   "mix": "exploration",
 *   "volume": 0.8, "node": "music", "loop": true, "fade": 1, "mixFade": 0.5, "bpm": 96, "firstBeat": 0 }
 * }</pre>
 * Only {@code layers} is required, and {@code mix}, the one heard first, as soon as there are {@code mixes}: the volume
 * of each layer, 0 for one not named. The first layer gives the length and the loop. {@code fade}, {@code mixFade} and
 * {@code firstBeat} in seconds. An unknown field: a WARNING. Every error names the file and the place
 * ({@code layers[1].sound}).
 */
public final class MusicReader implements IResourceReader<MusicData> {
    private static final Set<String> FIELDS = Set.of("layers", "mixes", "mix", "volume", "node", "loop", "fade",
            "mixFade", "bpm", "firstBeat");
    private static final Set<String> LAYER_FIELDS = Set.of("name", "sound");

    @Override
    public Class<MusicData> type() {
        return MusicData.class;
    }

    @Override
    public List<String> extensions() {
        return List.of(".music");
    }

    // The sounds of the layers are found by the loader
    @Override
    public void read(MusicData data, Resources resources) {
        String file = data.path();
        JSONObject json = DescriptionFields.read(resources, file);
        warnUnknown(json, FIELDS, file, "");

        Music.Builder builder = Music.builder();
        Set<String> layers = layers(builder, json.opt("layers"), file);
        Set<String> mixes = mixes(builder, json, layers, file);
        if (json.has("mix") || !mixes.isEmpty()) {
            String expected = "the name of the mix heard first (" + String.join(", ", mixes) + ")";
            String mix = text(json.opt("mix"), file, "mix", expected);
            if (!mixes.contains(mix))
                throw error(file, "mix", "expected " + expected + ", got " + mix);
            builder.startMix(mix);
        }
        number(json, "volume", file, "", builder::volume);
        if (json.has("node"))
            builder.node(text(json.get("node"), file, "node", "the name of a node of the gain tree"));
        if (json.has("loop")) {
            if (!(json.get("loop") instanceof Boolean))
                throw error(file, "loop", "expected true or false, got " + json.get("loop"));
            builder.loop(json.getBoolean("loop"));
        }
        number(json, "fade", file, "", builder::fade);
        number(json, "mixFade", file, "", builder::mixFade);
        number(json, "bpm", file, "", builder::bpm);
        number(json, "firstBeat", file, "", builder::firstBeat);
        data.setMusic(builder.build());
    }

    // Their names
    private static Set<String> layers(Music.Builder builder, Object value, String file) {
        if (!(value instanceof JSONArray) || ((JSONArray) value).isEmpty())
            throw error(file, "layers", "expected an array of at least one layer");
        Set<String> names = new HashSet<>();
        JSONArray layers = (JSONArray) value;
        for (int i = 0; i < layers.length(); ++i) {
            String place = "layers[" + i + "]";
            if (!(layers.get(i) instanceof JSONObject))
                throw error(file, place, "expected an object {name, sound}, got " + layers.get(i));
            JSONObject json = (JSONObject) layers.get(i);
            warnUnknown(json, LAYER_FIELDS, file, place + ".");
            String name = text(json.opt("name"), file, place + ".name", "the name of the layer");
            String sound = text(json.opt("sound"), file, place + ".sound", "the name of a sound");
            set(() -> builder.layer(name, sound), file, place + ".name");
            names.add(name);
        }
        return names;
    }

    // Their names, in alphabetical order: a JSON object has none
    private static Set<String> mixes(Music.Builder builder, JSONObject json, Set<String> layers, String file) {
        Set<String> names = new TreeSet<>();
        if (!json.has("mixes"))
            return names;
        if (!(json.get("mixes") instanceof JSONObject))
            throw error(file, "mixes", "expected an object, a mix by name, got " + json.get("mixes"));
        JSONObject mixes = json.getJSONObject("mixes");
        names.addAll(mixes.keySet());
        for (String mix : names) {
            String place = "mixes." + mix;
            if (!(mixes.get(mix) instanceof JSONObject))
                throw error(file, place, "expected an object, a volume by layer, got " + mixes.get(mix));
            set(() -> builder.mix(mix), file, place);
            JSONObject volumes = mixes.getJSONObject(mix);
            for (String layer : new TreeSet<>(volumes.keySet())) {
                if (!layers.contains(layer))
                    throw error(file, place + "." + layer, "no layer of this name");
                number(volumes, layer, file, place + ".", volume -> builder.mix(mix, layer, volume));
            }
        }
        return names;
    }
}
