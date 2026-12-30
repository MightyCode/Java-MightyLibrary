package io.github.mightycode.mightylib.resources.particles;

import io.github.mightycode.mightylib.graphics.particles.EParticleCollision;
import io.github.mightycode.mightylib.graphics.particles.EParticleSpace;
import io.github.mightycode.mightylib.graphics.particles.EWhenFull;
import io.github.mightycode.mightylib.graphics.particles.EmissionShapes;
import io.github.mightycode.mightylib.graphics.particles.IEmissionShape;
import io.github.mightycode.mightylib.graphics.particles.ParticleEffect;
import io.github.mightycode.mightylib.graphics.particles.ParticleEmitter;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.internal.DescriptionFields;
import io.github.mightycode.mightylib.utils.math.FloatCurve;
import io.github.mightycode.mightylib.utils.math.FloatRange;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorGradient;
import org.joml.Vector4f;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static io.github.mightycode.mightylib.resources.internal.DescriptionFields.*;

/**
 * Reads the JSON format of the engine for a particle effect (.particles), its emitters by name:
 * <pre>{@code
 * { "emitters": {
 *     "drop":   { "burst": 1, "lifetime": 3, "gravity": {"x": 0, "y": 400}, "size": [1, 2], "color": "#8FB8E0",
 *                 "collision": "die", "then": "splash", "capacity": 64 },
 *     "splash": { "burst": [3, 5], "lifetime": [0.2, 0.4], "speed": [20, 60], "direction": [-150, -30],
 *                 "alpha": [[0, 1], [1, 0]] },
 *     "ember":  { "rate": 12, "lifetime": [1, 3], "shape": {"type": "rectangle", "width": 480, "height": 10},
 *                 "texture": "effects", "regions": [[0, 0, 4, 4], [4, 0, 4, 4]],
 *                 "color": [[0, "#FFE08A"], [1, "#C03010"]], "blend": "additive", "light": "none" } } }
 * }</pre>
 * A number is a fixed value; {@code [min, max]} is always a value drawn at random for each particle ({@code burst},
 * {@code lifetime}, {@code speed}, {@code direction}, {@code size}, {@code rotation}, {@code spin}); {@code gravity}
 * is written {@code {"x": .., "y": ..}}, each a number or {@code [min, max]}; what changes over the life of a particle
 * is a number or a list of keys {@code [time, value]}, the time from 0 to 1 ({@code scale}, {@code alpha}, and
 * {@code color}, whose values are {@code "#RRGGBB"} or {@code "#RRGGBBAA"}). Angles in degrees, 0 to the right, 90
 * downwards; {@code spin} in degrees per second. {@code "lifetime": "infinite"} for particles that never end. Other
 * fields: {@code rate} (particles born per second on average, by chance), {@code regular} (true: at equal intervals
 * instead), {@code duration}, {@code warmUp}, {@code drag}, {@code bounce}, {@code layer}, {@code capacity};
 * {@code shape} ({@code point}, {@code circle} with {@code radius}, {@code rectangle} with {@code width} and
 * {@code height}, {@code line} with {@code from} and {@code to}, each {@code {"x": .., "y": ..}}); the image,
 * {@code texture} and {@code regions} ({@code [x, y, width, height]} in pixels) or {@code animation} and
 * {@code clip}; {@code blend} ({@code alpha}, {@code additive}); {@code light} ({@code inherit}, {@code full},
 * {@code ambient}, {@code none}); {@code space} ({@code world}, {@code local}, {@code frame});
 * {@code whenFull} ({@code refuse}, {@code replaceOldest});
 * {@code collision} ({@code none}, {@code die}, {@code stop}, {@code bounce}); {@code then}, the name of another
 * emitter. The emitters are played in the alphabetical order of their names. An unknown field: a WARNING. Every
 * error names the file and the place ({@code emitters.drop.lifetime}).
 */
public final class ParticleEffectReader implements IResourceReader<ParticleEffectData> {
    private static final Set<String> FIELDS = Set.of("emitters");
    private static final Set<String> EMITTER_FIELDS = Set.of("burst", "rate", "regular", "duration", "warmUp",
            "shape", "lifetime", "speed", "direction", "gravity", "drag", "size", "scale", "color", "alpha",
            "rotation", "spin", "texture", "regions", "animation", "clip", "blend", "light", "layer", "space",
            "capacity", "whenFull", "collision", "bounce", "then");
    private static final Pattern HEX_COLOR = Pattern.compile("#(?:[0-9a-fA-F]{2}){3,4}");
    private static final Set<String> COUPLE_FIELDS = Set.of("x", "y");
    private static final Map<String, Set<String>> SHAPE_FIELDS = Map.of(
            "point", Set.of("type"),
            "circle", Set.of("type", "radius"),
            "rectangle", Set.of("type", "width", "height"),
            "line", Set.of("type", "from", "to"));
    private static final Map<String, EBlendMode> BLENDS = Map.of("alpha", EBlendMode.ALPHA,
            "additive", EBlendMode.ADDITIVE);
    private static final Map<String, ELightReception2D> LIGHTS = Map.of("inherit", ELightReception2D.INHERIT,
            "full", ELightReception2D.FULL, "ambient", ELightReception2D.AMBIENT, "none", ELightReception2D.NONE);
    private static final Map<String, EParticleSpace> SPACES = Map.of("world", EParticleSpace.WORLD,
            "local", EParticleSpace.LOCAL, "frame", EParticleSpace.FRAME);
    private static final Map<String, EWhenFull> WHEN_FULL = Map.of("refuse", EWhenFull.REFUSE,
            "replaceOldest", EWhenFull.REPLACE_OLDEST);
    private static final Map<String, EParticleCollision> COLLISIONS = Map.of("none", EParticleCollision.NONE,
            "die", EParticleCollision.DIE, "stop", EParticleCollision.STOP, "bounce", EParticleCollision.BOUNCE);

    @Override
    public Class<ParticleEffectData> type() {
        return ParticleEffectData.class;
    }

    @Override
    public List<String> extensions() {
        return List.of(".particles");
    }

    // The images of the emitters are found by the loader
    @Override
    public void read(ParticleEffectData data, Resources resources) {
        String file = data.path();
        JSONObject json = DescriptionFields.read(resources, file);
        warnUnknown(json, FIELDS, file, "");
        if (!(json.opt("emitters") instanceof JSONObject) || json.getJSONObject("emitters").isEmpty())
            throw error(file, "emitters", "expected an object of at least one emitter, by name");
        JSONObject emitters = json.getJSONObject("emitters");

        ParticleEffect.Builder effect = ParticleEffect.builder();
        // In alphabetical order: a JSON object has none
        for (String name : new TreeSet<>(emitters.keySet())) {
            String place = "emitters." + name;
            if (!(emitters.get(name) instanceof JSONObject))
                throw error(file, place, "expected an object, got " + emitters.get(name));
            ParticleEmitter emitter = emitter(emitters.getJSONObject(name), file, place);
            set(() -> effect.emitter(name, emitter), file, place);
        }
        // The follow-ups: named by their emitter
        try {
            data.setEffect(effect.build());
        } catch (IllegalArgumentException e) {
            throw new ResourceException(file + ": emitters: " + e.getMessage(), e);
        }
    }

    private static ParticleEmitter emitter(JSONObject json, String file, String place) {
        String parent = place + ".";
        warnUnknown(json, EMITTER_FIELDS, file, parent);
        ParticleEmitter.Builder builder = ParticleEmitter.builder();

        range(json, "burst", file, parent, 1, range -> builder.burst(range.min(), range.max()));
        number(json, "rate", file, parent, builder::rate);
        if (json.has("regular") && flag(json.get("regular"), file, parent + "regular"))
            builder.regular();
        number(json, "duration", file, parent, builder::duration);
        number(json, "warmUp", file, parent, builder::warmUp);
        if (json.has("shape"))
            builder.shape(shape(json.get("shape"), file, parent + "shape"));
        if ("infinite".equals(json.opt("lifetime")))
            builder.infiniteLifetime();
        else
            range(json, "lifetime", file, parent, 1, range -> builder.lifetime(range.min(), range.max()));
        range(json, "speed", file, parent, 1, range -> builder.speed(range.min(), range.max()));
        float radians = (float) Math.toRadians(1);
        range(json, "direction", file, parent, radians, range -> builder.direction(range.min(), range.max()));
        if (json.has("gravity")) {
            JSONObject gravity = axes(json.get("gravity"), file, parent + "gravity");
            builder.gravity(range(gravity.get("x"), file, parent + "gravity.x", 1),
                    range(gravity.get("y"), file, parent + "gravity.y", 1));
        }
        number(json, "drag", file, parent, builder::drag);
        range(json, "size", file, parent, 1, range -> builder.size(range.min(), range.max()));
        if (json.has("scale"))
            builder.scale(curve(json.get("scale"), file, parent + "scale"));
        if (json.has("color"))
            builder.color(gradient(json.get("color"), file, parent + "color"));
        if (json.has("alpha"))
            builder.alpha(curve(json.get("alpha"), file, parent + "alpha"));
        range(json, "rotation", file, parent, radians, range -> builder.rotation(range.min(), range.max()));
        range(json, "spin", file, parent, radians, range -> builder.spin(range.min(), range.max()));

        if (json.has("texture"))
            builder.texture(text(json.get("texture"), file, parent + "texture", "the name of a texture"));
        if (json.has("regions"))
            regions(builder, json.get("regions"), file, parent + "regions");
        if (json.has("animation") || json.has("clip")) {
            String set = text(json.opt("animation"), file, parent + "animation", "the name of a set of animations");
            String clip = text(json.opt("clip"), file, parent + "clip", "the name of a clip of the set " + set);
            builder.animation(set, clip);
        }

        if (json.has("blend"))
            builder.blend(named(json.get("blend"), BLENDS, file, parent + "blend"));
        if (json.has("light"))
            builder.light(named(json.get("light"), LIGHTS, file, parent + "light"));
        if (json.has("layer"))
            builder.layer(integer(json.get("layer"), file, parent + "layer"));
        if (json.has("space"))
            builder.space(named(json.get("space"), SPACES, file, parent + "space"));
        if (json.has("capacity")) {
            int capacity = integer(json.get("capacity"), file, parent + "capacity");
            set(() -> builder.capacity(capacity), file, parent + "capacity");
        }
        if (json.has("whenFull"))
            builder.whenFull(named(json.get("whenFull"), WHEN_FULL, file, parent + "whenFull"));
        if (json.has("collision"))
            builder.collision(named(json.get("collision"), COLLISIONS, file, parent + "collision"));
        number(json, "bounce", file, parent, builder::bounce);
        if (json.has("then"))
            builder.then(text(json.get("then"), file, parent + "then", "the name of an emitter of this effect"));

        try {
            return builder.build();
        } catch (IllegalArgumentException e) {
            throw error(file, place, e.getMessage());
        }
    }

    private interface IRange {
        void set(FloatRange range);
    }

    private static void range(JSONObject json, String field, String file, String parent, float unit, IRange setter) {
        if (!json.has(field))
            return;
        String place = parent + field;
        FloatRange range = range(json.get(field), file, place, unit);
        set(() -> setter.set(range), file, place);
    }

    // A number, or [min, max]; multiplied by unit (degrees to radians)
    private static FloatRange range(Object value, String file, String place, float unit) {
        float min;
        float max;
        if (value instanceof Number) {
            min = ((Number) value).floatValue();
            max = min;
        } else if (value instanceof JSONArray && ((JSONArray) value).length() == 2) {
            min = number(((JSONArray) value).get(0), file, place + "[0]");
            max = number(((JSONArray) value).get(1), file, place + "[1]");
        } else {
            throw error(file, place, "expected a number or [min, max], got " + value);
        }
        try {
            return FloatRange.of(min * unit, max * unit);
        } catch (IllegalArgumentException e) {
            throw error(file, place, e.getMessage());
        }
    }

    private static float[] couple(Object value, String file, String place) {
        JSONObject json = axes(value, file, place);
        return new float[]{number(json.get("x"), file, place + ".x"), number(json.get("y"), file, place + ".y")};
    }

    // An object of an x and a y
    private static JSONObject axes(Object value, String file, String place) {
        if (!(value instanceof JSONObject))
            throw error(file, place, "expected {\"x\": .., \"y\": ..}, got " + value);
        JSONObject json = (JSONObject) value;
        warnUnknown(json, COUPLE_FIELDS, file, place + ".");
        if (!json.has("x") || !json.has("y"))
            throw error(file, place, "expected {\"x\": .., \"y\": ..}, got " + value);
        return json;
    }

    private static int integer(Object value, String file, String place) {
        float number = number(value, file, place);
        if (number != (int) number)
            throw error(file, place, "expected a whole number, got " + value);
        return (int) number;
    }

    private static <E> E named(Object value, Map<String, E> names, String file, String place) {
        E found = value instanceof String ? names.get(value) : null;
        if (found == null)
            throw error(file, place, "expected one of " + String.join(", ", new TreeSet<>(names.keySet())) + ", got "
                    + value);
        return found;
    }

    // The keys [time, value] of what changes over a life, null for a value that is not a list of keys
    private static JSONArray keys(Object value, String file, String place) {
        if (!(value instanceof JSONArray) || ((JSONArray) value).isEmpty()
                || !(((JSONArray) value).get(0) instanceof JSONArray))
            return null;
        JSONArray keys = (JSONArray) value;
        for (int i = 0; i < keys.length(); ++i) {
            if (!(keys.get(i) instanceof JSONArray) || keys.getJSONArray(i).length() != 2)
                throw error(file, place + "[" + i + "]", "expected a key [time, value], got " + keys.get(i));
        }
        return keys;
    }

    private static FloatCurve curve(Object value, String file, String place) {
        if (value instanceof Number) {
            try {
                return FloatCurve.constant(((Number) value).floatValue());
            } catch (IllegalArgumentException e) {
                throw error(file, place, e.getMessage());
            }
        }
        JSONArray keys = keys(value, file, place);
        if (keys == null)
            throw error(file, place, "expected a number or keys [[time, value], ..], got " + value);
        float[] times = new float[keys.length()];
        float[] values = new float[keys.length()];
        for (int i = 0; i < times.length; ++i) {
            times[i] = number(keys.getJSONArray(i).get(0), file, place + "[" + i + "][0]");
            values[i] = number(keys.getJSONArray(i).get(1), file, place + "[" + i + "][1]");
        }
        try {
            return FloatCurve.of(times, values);
        } catch (IllegalArgumentException e) {
            throw error(file, place, e.getMessage());
        }
    }

    private static ColorGradient gradient(Object value, String file, String place) {
        if (value instanceof String)
            return ColorGradient.constant(color(value, file, place));
        JSONArray keys = keys(value, file, place);
        if (keys == null)
            throw error(file, place, "expected a color \"#RRGGBB\" or keys [[time, color], ..], got " + value);
        float[] times = new float[keys.length()];
        Vector4f[] colors = new Vector4f[keys.length()];
        for (int i = 0; i < times.length; ++i) {
            times[i] = number(keys.getJSONArray(i).get(0), file, place + "[" + i + "][0]");
            colors[i] = color(keys.getJSONArray(i).get(1), file, place + "[" + i + "][1]");
        }
        try {
            return ColorGradient.of(times, colors);
        } catch (IllegalArgumentException e) {
            throw error(file, place, e.getMessage());
        }
    }

    private static Color4f color(Object value, String file, String place) {
        // Each digit checked: Color4f would read a sign ("#-1+2+3")
        if (value instanceof String && HEX_COLOR.matcher((String) value).matches())
            return new Color4f((String) value);
        throw error(file, place, "expected a color \"#RRGGBB\" or \"#RRGGBBAA\", got " + value);
    }

    private static IEmissionShape shape(Object value, String file, String place) {
        if (!(value instanceof JSONObject))
            throw error(file, place, "expected an object {type, ..}, got " + value);
        JSONObject json = (JSONObject) value;
        Object type = json.opt("type");
        Set<String> fields = type instanceof String ? SHAPE_FIELDS.get(type) : null;
        if (fields == null)
            throw error(file, place + ".type", "expected one of " + String.join(", ",
                    new TreeSet<>(SHAPE_FIELDS.keySet())) + ", got " + type);
        warnUnknown(json, fields, file, place + ".");
        try {
            switch ((String) type) {
                case "circle":
                    return EmissionShapes.circle(required(json, "radius", file, place));
                case "rectangle":
                    return EmissionShapes.rectangle(required(json, "width", file, place),
                            required(json, "height", file, place));
                case "line":
                    float[] from = couple(json.opt("from"), file, place + ".from");
                    float[] to = couple(json.opt("to"), file, place + ".to");
                    return EmissionShapes.line(from[0], from[1], to[0], to[1]);
                default:
                    return EmissionShapes.point();
            }
        } catch (IllegalArgumentException e) {
            throw error(file, place, e.getMessage());
        }
    }

    private static float required(JSONObject json, String field, String file, String place) {
        return number(json.opt(field), file, place + "." + field);
    }

    private static void regions(ParticleEmitter.Builder builder, Object value, String file, String place) {
        if (!(value instanceof JSONArray) || ((JSONArray) value).isEmpty())
            throw error(file, place, "expected a list of regions [x, y, width, height], got " + value);
        JSONArray regions = (JSONArray) value;
        for (int i = 0; i < regions.length(); ++i) {
            String at = place + "[" + i + "]";
            if (!(regions.get(i) instanceof JSONArray) || regions.getJSONArray(i).length() != 4)
                throw error(file, at, "expected a region [x, y, width, height] in pixels, got " + regions.get(i));
            int[] rect = new int[4];
            for (int j = 0; j < 4; ++j)
                rect[j] = integer(regions.getJSONArray(i).get(j), file, at + "[" + j + "]");
            set(() -> builder.region(rect[0], rect[1], rect[2], rect[3]), file, at);
        }
    }
}
