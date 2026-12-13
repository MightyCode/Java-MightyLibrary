package io.github.mightycode.mightylib.resources.animation;

import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the JSON format of the engine for the sets of animations (.anim):
 * <pre>{@code
 * { "texture": "player", "origin": [24, 48],
 *   "clips": { "run": { "direction": "forward", "repeat": 0,
 *       "frames": [ { "rect": [0, 864, 48, 48], "duration": 0.1, "origin": [24, 47],
 *                     "points": { "hand": [6, -10] }, "boxes": { "hurt": [-5, -16, 10, 16] },
 *                     "events": ["step"] } ] } } }
 * }</pre>
 * {@code texture}: a name of texture, or the path of its image relative to the file (with its extension).
 * {@code origin} of the set (default (0, 0)) and of a frame (default: the one of the set), pixels from the top left
 * corner of the frame; points {@code [x, y]} and boxes {@code [x, y, width, height]} in pixels from the origin, y
 * downwards; durations in seconds, &gt; 0. Without {@code direction} nor {@code repeat}: loops forward. The clips keep
 * the order of the file. Unknown fields are ignored. Every error names the file and the place
 * ({@code clips.run.frames[3].duration}).
 */
public final class AnimationSetReader implements IResourceReader<AnimationSetData> {
    @Override
    public Class<AnimationSetData> type() {
        return AnimationSetData.class;
    }

    @Override
    public List<String> extensions() {
        return List.of(".anim");
    }

    @Override
    public void read(AnimationSetData data, Resources resources) {
        String file = data.path();
        String text = FileMethods.readString(resources.sources(), file);
        JSONObject json;
        try {
            json = new JSONObject(text);
        } catch (JSONException e) {
            throw new ResourceException(file + ": not a JSON object", e);
        }

        String texture = texture(json, file, resources);
        int[] origin = json.has("origin") ? ints(json.get("origin"), 2, file, "origin") : new int[]{0, 0};

        Object clipsValue = json.opt("clips");
        if (!(clipsValue instanceof JSONObject))
            throw error(file, "clips", "expected an object of clips by name");
        JSONObject clipsJson = (JSONObject) clipsValue;
        if (clipsJson.isEmpty())
            throw error(file, "clips", "a set needs at least one clip");

        List<AnimationClip> clips = new ArrayList<>();
        for (String name : OrderedKeys(clipsJson, text))
            clips.add(clip(name, clipsJson.get(name), origin, file));

        data.setContent(texture, clips);
    }

    private static String texture(JSONObject json, String file, Resources resources) {
        Object value = json.opt("texture");
        if (!(value instanceof String) || ((String) value).isEmpty())
            throw error(file, "texture", "expected the name of a texture or the path of its image");

        String texture = (String) value;
        // A path (it has an extension): the texture of that image, relative to the file
        if (texture.lastIndexOf('.') > texture.lastIndexOf('/') + 1)
            return resources.resolveResource(TextureData.class, file, texture).getDataName();

        return texture;
    }

    private static AnimationClip clip(String name, Object value, int[] origin, String file) {
        String place = "clips." + name;
        if (!(value instanceof JSONObject))
            throw error(file, place, "expected an object");
        JSONObject json = (JSONObject) value;

        AnimationClip.Builder builder = AnimationClip.builder(name).defaultOrigin(origin[0], origin[1]);
        if (json.has("direction")) {
            Object direction = json.get("direction");
            EAnimationDirection read = direction instanceof String ? EAnimationDirection.FromJson((String) direction)
                    : null;
            if (read == null)
                throw error(file, place + ".direction", "expected forward, reverse, pingpong or pingpong_reverse, got "
                        + direction);
            builder.direction(read);
        }
        if (json.has("repeat")) {
            int repeat = integer(json.get("repeat"), file, place + ".repeat");
            if (repeat < 0)
                throw error(file, place + ".repeat", "expected 0 (loop) or more, got " + repeat);
            builder.repeat(repeat);
        }

        Object framesValue = json.opt("frames");
        if (!(framesValue instanceof JSONArray) || ((JSONArray) framesValue).isEmpty())
            throw error(file, place + ".frames", "expected an array of at least one frame");
        JSONArray frames = (JSONArray) framesValue;
        for (int i = 0; i < frames.length(); ++i)
            frame(builder, frames.get(i), file, place + ".frames[" + i + "]");

        return builder.build();
    }

    private static void frame(AnimationClip.Builder builder, Object value, String file, String place) {
        if (!(value instanceof JSONObject))
            throw error(file, place, "expected an object");
        JSONObject json = (JSONObject) value;

        if (!json.has("rect"))
            throw error(file, place + ".rect", "missing: [x, y, width, height]");
        int[] rect = ints(json.get("rect"), 4, file, place + ".rect");
        if (rect[2] < 0 || rect[3] < 0)
            throw error(file, place + ".rect", "the size must not be negative");

        Object durationValue = json.opt("duration");
        if (!(durationValue instanceof Number))
            throw error(file, place + ".duration", "expected seconds, got " + durationValue);
        float duration = ((Number) durationValue).floatValue();
        // A frame of no time would never be left by the player
        if (!(duration > 0) || Float.isInfinite(duration))
            throw error(file, place + ".duration", "must be greater than 0, got " + durationValue);

        builder.frame(rect[0], rect[1], rect[2], rect[3], duration);
        if (json.has("origin")) {
            int[] origin = ints(json.get("origin"), 2, file, place + ".origin");
            builder.origin(origin[0], origin[1]);
        }

        JSONObject points = object(json, "points", file, place);
        if (points != null) {
            for (String name : points.keySet()) {
                int[] point = ints(points.get(name), 2, file, place + ".points." + name);
                builder.point(name, point[0], point[1]);
            }
        }
        JSONObject boxes = object(json, "boxes", file, place);
        if (boxes != null) {
            for (String name : boxes.keySet()) {
                int[] box = ints(boxes.get(name), 4, file, place + ".boxes." + name);
                if (box[2] < 0 || box[3] < 0)
                    throw error(file, place + ".boxes." + name, "the size must not be negative");
                builder.box(name, box[0], box[1], box[2], box[3]);
            }
        }
        if (json.has("events")) {
            Object events = json.get("events");
            if (!(events instanceof JSONArray))
                throw error(file, place + ".events", "expected an array of names");
            JSONArray array = (JSONArray) events;
            for (int i = 0; i < array.length(); ++i) {
                Object event = array.get(i);
                if (!(event instanceof String) || ((String) event).isEmpty())
                    throw error(file, place + ".events[" + i + "]", "expected a name, got " + event);
                builder.event((String) event);
            }
        }
    }

    private static JSONObject object(JSONObject json, String key, String file, String place) {
        if (!json.has(key))
            return null;

        Object value = json.get(key);
        if (!(value instanceof JSONObject))
            throw error(file, place + "." + key, "expected an object by name");

        return (JSONObject) value;
    }

    private static int[] ints(Object value, int count, String file, String place) {
        if (!(value instanceof JSONArray) || ((JSONArray) value).length() != count)
            throw error(file, place, "expected an array of " + count + " integers, got " + value);

        JSONArray array = (JSONArray) value;
        int[] values = new int[count];
        for (int i = 0; i < count; ++i)
            values[i] = integer(array.get(i), file, place + "[" + i + "]");

        return values;
    }

    private static int integer(Object value, String file, String place) {
        if (!(value instanceof Number))
            throw error(file, place, "expected an integer, got " + value);

        double number = ((Number) value).doubleValue();
        if (number != Math.rint(number) || Math.abs(number) > Integer.MAX_VALUE)
            throw error(file, place, "expected an integer, got " + value);

        return (int) number;
    }

    private static ResourceException error(String file, String place, String message) {
        return new ResourceException(file + ": " + place + ": " + message);
    }

    /**
     * The names of the clips in the order of the text (org.json keeps no order of the keys): the keys of the object
     * "clips" of the top level, read by a tokener; the keys of clips not found that way come last.
     */
    static List<String> OrderedKeys(JSONObject clips, String text) {
        JSONTokener tokener = new JSONTokener(text);
        List<String> ordered = tokener.nextClean() == '{' ? KeysOfClips(tokener) : new ArrayList<>();
        for (String key : clips.keySet()) {
            if (!ordered.contains(key))
                ordered.add(key);
        }

        return ordered;
    }

    // In the object of the top level: the keys of the value of "clips", in order (empty if none)
    private static List<String> KeysOfClips(JSONTokener tokener) {
        List<String> keys = new ArrayList<>();
        while (true) {
            char c = tokener.nextClean();
            if (c != '"')
                return keys;
            String key = tokener.nextString('"');
            if (tokener.nextClean() != ':')
                return keys;
            if (key.equals("clips")) {
                if (tokener.nextClean() != '{')
                    return keys;
                while (true) {
                    char k = tokener.nextClean();
                    if (k != '"')
                        return keys;
                    keys.add(tokener.nextString('"'));
                    if (tokener.nextClean() != ':')
                        return keys;
                    tokener.nextValue();
                    if (tokener.nextClean() != ',')
                        return keys;
                }
            }
            tokener.nextValue();
            if (tokener.nextClean() != ',')
                return keys;
        }
    }
}
