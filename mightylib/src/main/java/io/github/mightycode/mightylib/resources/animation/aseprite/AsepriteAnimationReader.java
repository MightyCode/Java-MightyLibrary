package io.github.mightycode.mightylib.resources.animation.aseprite;

import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.EAnimationDirection;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the JSON export of Aseprite into a set of animations ({@code *.aseprite.json}), exported with
 * {@code aseprite -b sprite.aseprite --sheet sprite.png --data sprite.aseprite.json --format json-array --list-tags
 * --list-slices --list-layers}:
 * <ul>
 * <li>the frames give the rectangles in the sheet and the durations (milliseconds);</li>
 * <li>each tag is a clip of its frames, its direction and its repeat (none: loops); without any tag, one clip of every
 * frame named like the set; a frame out of every tag is a WARNING;</li>
 * <li>the repeat of a ping-pong tag counts each way, as Aseprite plays it: 2 is one turn of the clip (there and back),
 * 1 a clip of one way, and another odd one a forward clip whose frames are these ways;</li>
 * <li>{@code meta.image}: the sheet, relative to the file, a texture of the resources; a name alone that is not beside
 * the file (Aseprite writes no folder, wherever it exports the sheet) is the texture of this name without its
 * extension;</li>
 * <li>the slice {@code origin}: the origin of the frames (its pivot, else the center of the bottom of its box);</li>
 * <li>any other slice: a point (it has a pivot, or no size) or a box of the frames, by its name; a key of a slice is
 * valid from its frame to the next key, as in Aseprite;</li>
 * <li>the user data of the cels of the layer {@code events}: the events of their frame (names separated by
 * commas).</li>
 * </ul>
 * Unknown fields are ignored; {@code w}/{@code h} and {@code width}/{@code height} are both read. Every error names the
 * file and the place.
 */
public final class AsepriteAnimationReader implements IResourceReader<AnimationSetData> {
    /** The name of the slice that gives the origin of the frames. */
    public static final String ORIGIN_SLICE = "origin";
    /** The name of the layer whose cels give the events of their frames. */
    public static final String EVENTS_LAYER = "events";

    @Override
    public Class<AnimationSetData> type() {
        return AnimationSetData.class;
    }

    @Override
    public List<String> extensions() {
        return List.of(".aseprite.json");
    }

    @Override
    public void read(AnimationSetData data, Resources resources) {
        String file = data.path();
        JSONObject json;
        try {
            json = new JSONObject(FileMethods.readString(resources.sources(), file));
        } catch (JSONException e) {
            throw new ResourceException(file + ": not a JSON object", e);
        }

        Object framesValue = json.opt("frames");
        if (framesValue instanceof JSONObject)
            throw error(file, "frames", "an object (export of the format json-hash): export with --format json-array");
        if (!(framesValue instanceof JSONArray) || ((JSONArray) framesValue).isEmpty())
            throw error(file, "frames", "expected an array of at least one frame");
        Object metaValue = json.opt("meta");
        if (!(metaValue instanceof JSONObject))
            throw error(file, "meta", "expected an object");
        JSONObject meta = (JSONObject) metaValue;

        Frame[] frames = frames((JSONArray) framesValue, file);
        String texture = texture(meta, file, resources);
        slices(meta, frames, file);
        events(meta, frames, file);

        data.setContent(texture, clips(meta, frames, data.getDataName(), file));
    }

    // A frame of the sheet and what the slices and the layer of the events give it
    private static final class Frame {
        private int x, y, width, height;
        private float duration;
        // Where the frame is in the canvas of the sprite (trimmed frames): its top left corner
        private int canvasX, canvasY;
        // The origin in the canvas
        private int originX, originY;
        private final List<Slice> slices = new ArrayList<>();
        private final List<String> events = new ArrayList<>();
    }

    // The key of a slice valid on a frame: a point or a box in the canvas
    private static final class Slice {
        private final String name;
        private final boolean point;
        private final int x, y, width, height;

        private Slice(String name, boolean point, int x, int y, int width, int height) {
            this.name = name;
            this.point = point;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }
    }

    private static Frame[] frames(JSONArray array, String file) {
        Frame[] frames = new Frame[array.length()];
        for (int i = 0; i < frames.length; ++i) {
            String place = "frames[" + i + "]";
            JSONObject json = object(array.get(i), file, place);
            Frame frame = new Frame();
            JSONObject rect = object(json.opt("frame"), file, place + ".frame");
            frame.x = integer(rect, "x", file, place + ".frame");
            frame.y = integer(rect, "y", file, place + ".frame");
            frame.width = size(rect, "w", "width", file, place + ".frame");
            frame.height = size(rect, "h", "height", file, place + ".frame");
            if (json.optBoolean("rotated", false))
                throw error(file, place + ".rotated", "a rotated frame: export without --sheet-type packed rotation");

            Object source = json.opt("spriteSourceSize");
            if (source instanceof JSONObject) {
                frame.canvasX = integer((JSONObject) source, "x", file, place + ".spriteSourceSize");
                frame.canvasY = integer((JSONObject) source, "y", file, place + ".spriteSourceSize");
            }

            Object duration = json.opt("duration");
            if (!(duration instanceof Number) || !(((Number) duration).doubleValue() > 0))
                throw error(file, place + ".duration", "expected milliseconds greater than 0, got " + duration);
            frame.duration = (float) (((Number) duration).doubleValue() / 1000.0);
            frames[i] = frame;
        }

        return frames;
    }

    private static String texture(JSONObject meta, String file, Resources resources) {
        Object image = meta.opt("image");
        if (!(image instanceof String) || ((String) image).isEmpty())
            throw error(file, "meta.image", "expected the path of the sheet");

        String sheet = (String) image;
        try {
            return resources.resolveResource(TextureData.class, file, sheet).getDataName();
        } catch (ResourceException e) {
            // Aseprite writes the name of the sheet alone, even when it exports the sheet to another folder
            if (sheet.indexOf('/') >= 0 || sheet.indexOf('\\') >= 0)
                throw e;
            int dot = sheet.lastIndexOf('.');
            String name = dot > 0 ? sheet.substring(0, dot) : sheet;
            if (!resources.isExistingResource(TextureData.class, name))
                throw e;
            return name;
        }
    }

    private static void slices(JSONObject meta, Frame[] frames, String file) {
        Object value = meta.opt("slices");
        if (value == null)
            return;
        if (!(value instanceof JSONArray))
            throw error(file, "meta.slices", "expected an array");

        JSONArray slices = (JSONArray) value;
        for (int i = 0; i < slices.length(); ++i) {
            String place = "meta.slices[" + i + "]";
            JSONObject slice = object(slices.get(i), file, place);
            String name = slice.optString("name", "");
            if (name.isEmpty())
                throw error(file, place + ".name", "a slice needs a name");

            JSONArray keys = slice.optJSONArray("keys");
            if (keys == null || keys.isEmpty())
                continue;
            // Each key from its frame to the next key (in the order of the frames)
            int[] keyFrames = new int[keys.length()];
            for (int k = 0; k < keys.length(); ++k) {
                JSONObject key = object(keys.get(k), file, place + ".keys[" + k + "]");
                keyFrames[k] = integer(key, "frame", file, place + ".keys[" + k + "]");
            }
            for (int f = 0; f < frames.length; ++f) {
                int found = -1;
                for (int k = 0; k < keyFrames.length; ++k) {
                    if (keyFrames[k] <= f && (found < 0 || keyFrames[k] >= keyFrames[found]))
                        found = k;
                }
                if (found >= 0)
                    applyKey(frames[f], name, keys.getJSONObject(found), file, place + ".keys[" + found + "]");
            }
        }
    }

    private static void applyKey(Frame frame, String name, JSONObject key, String file, String place) {
        JSONObject bounds = object(key.opt("bounds"), file, place + ".bounds");
        int x = integer(bounds, "x", file, place + ".bounds");
        int y = integer(bounds, "y", file, place + ".bounds");
        int width = size(bounds, "w", "width", file, place + ".bounds");
        int height = size(bounds, "h", "height", file, place + ".bounds");
        Object pivotValue = key.opt("pivot");
        JSONObject pivot = pivotValue instanceof JSONObject ? (JSONObject) pivotValue : null;

        if (name.equals(ORIGIN_SLICE)) {
            if (pivot != null) {
                frame.originX = x + integer(pivot, "x", file, place + ".pivot");
                frame.originY = y + integer(pivot, "y", file, place + ".pivot");
            } else {
                frame.originX = x + width / 2;
                frame.originY = y + height;
            }
            return;
        }

        if (pivot != null)
            frame.slices.add(new Slice(name, true, x + integer(pivot, "x", file, place + ".pivot"),
                    y + integer(pivot, "y", file, place + ".pivot"), 0, 0));
        else if (width == 0 || height == 0)
            frame.slices.add(new Slice(name, true, x, y, 0, 0));
        else
            frame.slices.add(new Slice(name, false, x, y, width, height));
    }

    private static void events(JSONObject meta, Frame[] frames, String file) {
        JSONArray layers = meta.optJSONArray("layers");
        if (layers == null)
            return;

        for (int i = 0; i < layers.length(); ++i) {
            JSONObject layer = object(layers.get(i), file, "meta.layers[" + i + "]");
            if (!EVENTS_LAYER.equals(layer.optString("name")))
                continue;

            JSONArray cels = layer.optJSONArray("cels");
            if (cels == null)
                continue;
            for (int c = 0; c < cels.length(); ++c) {
                String place = "meta.layers[" + i + "].cels[" + c + "]";
                JSONObject cel = object(cels.get(c), file, place);
                int frame = integer(cel, "frame", file, place);
                if (frame < 0 || frame >= frames.length)
                    throw error(file, place + ".frame", "no frame " + frame + " (" + frames.length + " frames)");
                for (String event : cel.optString("data", "").split(",")) {
                    String trimmed = event.trim();
                    if (!trimmed.isEmpty())
                        frames[frame].events.add(trimmed);
                }
            }
        }
    }

    private static List<AnimationClip> clips(JSONObject meta, Frame[] frames, String setName, String file) {
        List<AnimationClip> clips = new ArrayList<>();
        JSONArray tags = meta.optJSONArray("frameTags");
        if (tags == null || tags.isEmpty()) {
            clips.add(clip(AnimationClip.builder(setName), frames, Way(0, frames.length - 1)));
            return clips;
        }

        boolean[] tagged = new boolean[frames.length];
        for (int i = 0; i < tags.length(); ++i) {
            String place = "meta.frameTags[" + i + "]";
            JSONObject tag = object(tags.get(i), file, place);
            String name = tag.optString("name", "");
            if (name.isEmpty())
                throw error(file, place + ".name", "a tag needs a name");
            int from = integer(tag, "from", file, place);
            int to = integer(tag, "to", file, place);
            if (from < 0 || to >= frames.length || from > to)
                throw error(file, place, "frames " + from + " to " + to + " out of the " + frames.length + " frames");

            AnimationClip.Builder builder = AnimationClip.builder(name);
            String direction = tag.optString("direction", "forward");
            EAnimationDirection read = EAnimationDirection.FromJson(direction);
            if (read == null)
                throw error(file, place + ".direction", "unknown direction " + direction);
            int repeat = repeat(tag.opt("repeat"), file, place + ".repeat");
            int[] order = Way(from, to);
            // Aseprite counts each way of a ping-pong, a clip counts turns (there and back): an even repeat is half
            // as many turns. An odd one ends at the other end, where no turn does: one way is a clip of this way,
            // more are a clip whose frames are these ways, an end played once where two of them meet
            boolean reverse = read == EAnimationDirection.PING_PONG_REVERSE;
            if ((read == EAnimationDirection.PING_PONG || reverse) && repeat > 0 && to > from) {
                if (repeat % 2 == 0) {
                    repeat /= 2;
                } else {
                    if (repeat == 1) {
                        read = reverse ? EAnimationDirection.REVERSE : EAnimationDirection.FORWARD;
                    } else {
                        order = Ways(from, to, repeat, reverse);
                        read = EAnimationDirection.FORWARD;
                    }
                    repeat = 1;
                }
            }
            builder.direction(read);
            builder.repeat(repeat);

            for (int f = from; f <= to; ++f)
                tagged[f] = true;
            clips.add(clip(builder, frames, order));
        }

        StringBuilder untagged = new StringBuilder();
        for (int f = 0; f < frames.length; ++f) {
            if (!tagged[f])
                untagged.append(untagged.length() == 0 ? "" : ", ").append(f);
        }
        if (untagged.length() > 0)
            Logger.Warn(Logger.CATEGORY_ENGINE, file + ": frames out of every tag, in no clip: " + untagged);

        return clips;
    }

    // The repeat of a tag: a string in the exports of Aseprite ("2"), a number accepted; none or 0: loops
    private static int repeat(Object value, String file, String place) {
        if (value == null)
            return 0;

        try {
            int repeat = value instanceof Number ? ((Number) value).intValue() : Integer.parseInt(value.toString().trim());
            if (repeat < 0)
                throw error(file, place, "expected 0 or more, got " + value);
            return repeat;
        } catch (NumberFormatException e) {
            throw error(file, place, "expected a number of turns, got " + value);
        }
    }

    // The frames from one to the other, in the order of the file
    private static int[] Way(int from, int to) {
        int[] order = new int[to - from + 1];
        for (int step = 0; step < order.length; ++step)
            order[step] = from + step;

        return order;
    }

    // The frames of this many ways of a ping-pong between two different frames, there first unless reverse
    private static int[] Ways(int from, int to, int count, boolean reverse) {
        int length = to - from;
        int[] order = new int[count * length + 1];
        for (int step = 0; step < order.length; ++step) {
            int phase = step % (2 * length);
            int forward = phase <= length ? phase : 2 * length - phase;
            order[step] = reverse ? to - forward : from + forward;
        }

        return order;
    }

    private static AnimationClip clip(AnimationClip.Builder builder, Frame[] frames, int[] order) {
        for (int f : order) {
            Frame frame = frames[f];
            builder.frame(frame.x, frame.y, frame.width, frame.height, frame.duration)
                    .origin(frame.originX - frame.canvasX, frame.originY - frame.canvasY);
            for (Slice slice : frame.slices) {
                if (slice.point)
                    builder.point(slice.name, slice.x - frame.originX, slice.y - frame.originY);
                else
                    builder.box(slice.name, slice.x - frame.originX, slice.y - frame.originY, slice.width,
                            slice.height);
            }
            for (String event : frame.events)
                builder.event(event);
        }

        return builder.build();
    }

    private static JSONObject object(Object value, String file, String place) {
        if (!(value instanceof JSONObject))
            throw error(file, place, "expected an object, got " + value);

        return (JSONObject) value;
    }

    private static int integer(JSONObject json, String key, String file, String place) {
        Object value = json.opt(key);
        if (!(value instanceof Number))
            throw error(file, place + "." + key, "expected an integer, got " + value);

        return ((Number) value).intValue();
    }

    // A size written w or width (versions of Aseprite)
    private static int size(JSONObject json, String shortKey, String longKey, String file, String place) {
        int size = integer(json, json.has(shortKey) || !json.has(longKey) ? shortKey : longKey, file, place);
        if (size < 0)
            throw error(file, place, "a negative size " + size);

        return size;
    }

    private static ResourceException error(String file, String place, String message) {
        return new ResourceException(file + ": " + place + ": " + message);
    }
}
