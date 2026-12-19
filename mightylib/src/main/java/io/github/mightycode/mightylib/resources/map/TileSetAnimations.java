package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.EAnimationDirection;
import io.github.mightycode.mightylib.utils.Logger;
import org.apiguardian.api.API;
import org.joml.Vector2i;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * The clips of the tiles of a tile set, whatever its format, so that an entity is drawn by its tile: a clip per tile,
 * its animation (each frame a tile, without orientation) or the tile alone. Read from the properties of each tile:
 * <ul>
 * <li>{@code clip} (text): the name of its clip, {@code tile<id>} without it (or when another tile has it);</li>
 * <li>{@code repeat} (integer): the turns before the clip ends, 0 (default) loops;</li>
 * <li>{@code direction} (text): {@code forward} (default), {@code backward}, {@code pingpong}, or a name of
 * {@link EAnimationDirection#FromJson}.</li>
 * </ul>
 * The origin of the frames is their top left corner (the tile covers the box of its object). An invalid value is a
 * WARNING naming the tile set and the tile, its default kept.
 */
@API(status = EXPERIMENTAL)
public final class TileSetAnimations {
    /** The property of a tile that names its clip. */
    public static final String CLIP_PROPERTY = "clip";
    /** The property of a tile that gives the turns of its clip. */
    public static final String REPEAT_PROPERTY = "repeat";
    /** The property of a tile that gives the direction of its clip. */
    public static final String DIRECTION_PROPERTY = "direction";

    // The duration of the frame of a tile without animation (a clip of one frame: never seen)
    private static final float STILL_SECONDS = 1f;

    private TileSetAnimations() {}

    /**
     * The clip of each tile of the tile set, in the order of the ids (WARNINGs for its invalid values).
     *
     * @param tileSet a tile set whose tiles are counted (read, its texture known)
     */
    public static List<AnimationClip> clips(TileSet tileSet) {
        Map<Integer, String> names = chosenNames(tileSet, Integer.MAX_VALUE, true);
        Vector2i size = tileSet.tileSize();
        int columns = Math.max(1, tileSet.tilesNumberAxis().x);
        int count = tileCount(tileSet);
        List<AnimationClip> clips = new ArrayList<>(count);
        for (int tile = 0; tile < count; ++tile) {
            MapProperties properties = tileSet.tileProperties(tile);
            AnimationClip.Builder builder = AnimationClip.builder(names.getOrDefault(tile, defaultName(tile)))
                    .repeat(repeat(tileSet, tile, properties))
                    .direction(direction(tileSet, tile, properties));
            TileSet.TileAnimation animation = tileSet.getAnimation(tileSet.getOrientedId(tile, 0));
            if (animation == null || animation.getFrameCount() == 0) {
                frame(builder, tile, columns, size, STILL_SECONDS);
            } else {
                for (int frame = 0; frame < animation.getFrameCount(); ++frame)
                    frame(builder, tileSet.getConvertedId(animation.getTileId(frame)), columns, size,
                            animation.getTime(frame));
            }
            clips.add(builder.build());
        }
        return clips;
    }

    /**
     * The name of the clip of a tile in {@link #clips}: its property {@code clip}, else {@code tile<id>}.
     *
     * @param tile the tile without orientation ({@link TileSet#getConvertedId})
     */
    public static String clipName(TileSet tileSet, int tile) {
        if (tile < 0 || tileSet.tileProperties(tile).getString(CLIP_PROPERTY, "").trim().isEmpty())
            return defaultName(tile);
        return chosenNames(tileSet, tile, false).getOrDefault(tile, defaultName(tile));
    }

    private static String defaultName(int tile) {
        return "tile" + tile;
    }

    // The tiles of the tile set, without orientation
    private static int tileCount(TileSet tileSet) {
        Vector2i axis = tileSet.tilesNumberAxis();
        return Math.max(0, axis.x) * Math.max(0, axis.y);
    }

    /*
     * The name chosen for each described tile up to last (property clip; the other tiles keep tile<id>), in the order
     * of the ids: a clip of an earlier tile or the default name of another tile is refused. Only the described tiles
     * count, never the number of tiles, so that the names are the same before the tiles are counted (a tile set of the
     * resources counts them once its texture is loaded) and whatever the size of the sheet
     */
    private static Map<Integer, String> chosenNames(TileSet tileSet, int last, boolean warn) {
        List<Integer> described = new ArrayList<>(tileSet.describedTiles());
        Collections.sort(described);
        Map<Integer, String> names = new HashMap<>();
        Set<String> taken = new HashSet<>();
        for (int tile : described) {
            if (tile > last)
                break;
            String chosen = tileSet.tileProperties(tile).getString(CLIP_PROPERTY, "").trim();
            if (chosen.isEmpty())
                continue;
            if (isDefaultOfAnother(chosen, tile) || taken.contains(chosen)) {
                if (warn)
                    Logger.Warn(Logger.CATEGORY_RESOURCES, tileSet.getDataName() + ", tile " + tile + ": the clip "
                            + chosen + " is already the name of another tile, named " + defaultName(tile));
                continue;
            }
            taken.add(chosen);
            names.put(tile, chosen);
        }
        return names;
    }

    // tile<k> of another tile, in or out of the set
    private static boolean isDefaultOfAnother(String name, int tile) {
        if (!name.startsWith("tile") || name.length() == 4)
            return false;
        String digits = name.substring(4);
        for (int i = 0; i < digits.length(); ++i) {
            if (!Character.isDigit(digits.charAt(i)))
                return false;
        }
        try {
            int other = Integer.parseInt(digits);
            return other != tile && defaultName(other).equals(name);
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static int repeat(TileSet tileSet, int tile, MapProperties properties) {
        if (!properties.has(REPEAT_PROPERTY))
            return 0;
        long repeat = properties.getLong(REPEAT_PROPERTY, -1);
        if (properties.type(REPEAT_PROPERTY) != EPropertyType.INT || repeat < 0 || repeat > Integer.MAX_VALUE) {
            Logger.Warn(Logger.CATEGORY_RESOURCES, tileSet.getDataName() + ", tile " + tile + ": repeat "
                    + valueOf(properties, REPEAT_PROPERTY) + " is not an integer of at least 0 (0 loops), the clip "
                    + "loops");
            return 0;
        }
        return (int) repeat;
    }

    private static EAnimationDirection direction(TileSet tileSet, int tile, MapProperties properties) {
        if (!properties.has(DIRECTION_PROPERTY))
            return EAnimationDirection.FORWARD;
        String name = properties.getString(DIRECTION_PROPERTY, "").trim();
        EAnimationDirection direction = name.toLowerCase(Locale.ROOT).equals("backward")
                ? EAnimationDirection.REVERSE : EAnimationDirection.FromJson(name);
        if (direction == null) {
            Logger.Warn(Logger.CATEGORY_RESOURCES, tileSet.getDataName() + ", tile " + tile + ": unknown direction "
                    + valueOf(properties, DIRECTION_PROPERTY) + " (forward, backward, pingpong), forward kept");
            return EAnimationDirection.FORWARD;
        }
        return direction;
    }

    // A value as the file wrote it, for a warning: {type, value}
    private static Object valueOf(MapProperties properties, String name) {
        return properties.toJSON().getJSONObject("properties").get(name);
    }

    // A frame of a tile: its rectangle in the texture of the tile set
    private static void frame(AnimationClip.Builder builder, int tile, int columns, Vector2i size, float seconds) {
        builder.frame((tile % columns) * size.x, (tile / columns) * size.y, size.x, size.y, seconds);
    }
}
