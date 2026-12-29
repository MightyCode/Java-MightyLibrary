package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.map.ImageLayer;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2i;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

/**
 * Reads the maps of Tiled (.tmj, orthogonal and finite): the tile sets (external by path, or written in the map), the
 * tile layers (CSV, base64 without compression, zlib or gzip; flips of the tiles as orientations of the engine), the
 * object layers (templates merged, tile objects placed by their top left corner), the image layers (the image is a
 * texture declared in textures.json, otherwise the layer is left out with a warning), the groups of layers flattened
 * (offsets added, visibility, opacity, tint and parallax combined), the properties completed by the classes of the
 * projects. Every layer keeps its place: TileMap.layers(). The text objects are left out (a warning); an infinite map,
 * another orientation, zstd, a collection of images, a margin or a spacing are refused.
 * <p>
 * Each tile of a tile set takes 16 ids of the map (its orientation in the low bits): the tile of gid g with the
 * orientation o has the id (g - 1) * 16 + o. Only the tile sets of the tile layers are in the atlas of the map; the
 * others (tile objects only) are dependencies of the map.
 */
public final class TiledMapReader implements IResourceReader<TileMap> {
    private final TiledProjects projects;

    // Without project: the values of the files only
    public TiledMapReader() {
        this(TiledProjects.NONE);
    }

    TiledMapReader(TiledProjects projects) {
        this.projects = Objects.requireNonNull(projects, "projects");
    }

    @Override
    public Class<TileMap> type() {
        return TileMap.class;
    }

    @Override
    public List<String> extensions() {
        return List.of(".tmj");
    }

    // The attributes a group gives to its layers: offsets added, the rest combined
    private static final class Inherited {
        static final Inherited ROOT = new Inherited(true, 1, 0, 0, 0xFFFFFFFF, 1, 1);

        final boolean visible;
        final float opacity, offsetX, offsetY;
        final int tint;
        final float parallaxX, parallaxY;

        Inherited(boolean visible, float opacity, float offsetX, float offsetY, int tint, float parallaxX,
                  float parallaxY) {
            this.visible = visible;
            this.opacity = opacity;
            this.offsetX = offsetX;
            this.offsetY = offsetY;
            this.tint = tint;
            this.parallaxX = parallaxX;
            this.parallaxY = parallaxY;
        }
    }

    // One read: the map, its file, what the layers need
    private static final class Reading {
        final TileMap map;
        final String file;
        final Resources resources;
        final TiledClasses classes;
        final int width, height;
        final List<TiledObjects.GidRange> ranges = new ArrayList<>();
        final TiledObjects.Context objects;
        // The ranges (by index) the tile layers use
        final BitSet usedRanges = new BitSet();
        final List<MapLayer> layers = new ArrayList<>();

        Reading(TileMap map, String file, Resources resources, TiledClasses classes, int width, int height) {
            this.map = map;
            this.file = file;
            this.resources = resources;
            this.classes = classes;
            this.width = width;
            this.height = height;
            objects = new TiledObjects.Context(file, resources, classes, map, ranges);
        }
    }

    @Override
    public void read(TileMap map, Resources resources) {
        String file = map.path();
        JSONObject json = FileMethods.readJSONObject(resources.sources(), file);

        String orientation = json.optString("orientation", "orthogonal");
        if (!"orthogonal".equals(orientation))
            throw TiledFormat.error(file, "an " + orientation + " map: only the orthogonal maps are read");
        if (json.optBoolean("infinite", false))
            throw TiledFormat.error(file, "an infinite map: only the finite maps are read");

        int width = TiledFormat.requiredInt(json, "width", file, "the map");
        int height = TiledFormat.requiredInt(json, "height", file, "the map");
        if (width <= 0 || height <= 0)
            throw TiledFormat.error(file, "a map of " + width + " x " + height + " tiles");

        TiledClasses classes = projects.classes(map, resources);
        Reading reading = new Reading(map, file, resources, classes, width, height);
        readTileSets(json, reading);

        JSONArray layers = json.optJSONArray("layers");
        if (layers != null)
            readLayers(layers, Inherited.ROOT, reading);

        // The tile sets of the tile layers in the atlas, in the order of their first gids; the others are dependencies
        for (int i = 0; i < reading.ranges.size(); ++i) {
            TiledObjects.GidRange range = reading.ranges.get(i);
            if (reading.usedRanges.get(i))
                map.addTileset(range.tileSet, (range.firstGid - 1) * TiledTileSets.IDS_PER_TILE);
            else
                map.addObjectTileset(range.tileSet);
        }

        map.setTileSize(TiledFormat.requiredInt(json, "tilewidth", file, "the map"),
                TiledFormat.requiredInt(json, "tileheight", file, "the map"));
        map.setParallaxOrigin(TiledFormat.decimal(json, "parallaxoriginx", 0, file, "the map"),
                TiledFormat.decimal(json, "parallaxoriginy", 0, file, "the map"));
        map.setLayers(new Vector2i(width, height), reading.layers);
        map.setProperties(TiledProperties.read(json, TiledFormat.elementClass(json), file, classes));
        addTileObjectAnimations(reading);

        warnings(reading);
    }

    // The set of animations of the tile set of each tile object (the same file read by TiledTileSetAnimationReader),
    // loaded along with the map: an entity of the object drawn by its tile finds it ready. A tile set written in the
    // map has none
    private static void addTileObjectAnimations(Reading reading) {
        Set<TileSet> seen = new HashSet<>();
        for (MapLayer layer : reading.layers) {
            if (!(layer instanceof ObjectLayer))
                continue;
            for (MapObject object : ((ObjectLayer) layer).objects()) {
                TileSet tileSet = object.tileSet();
                if (tileSet == null || !seen.add(tileSet)
                        || !reading.resources.isExistingResource(AnimationSetData.class, tileSet.getDataName()))
                    continue;
                AnimationSetData animations = reading.resources.getResource(AnimationSetData.class,
                        tileSet.getDataName());
                // The same path: a set of animations of this tile set, not another file of the same name
                if (animations != null && tileSet.path() != null && tileSet.path().equals(animations.path()))
                    reading.map.addLooseDependency(animations);
            }
        }
    }

    private static void warnings(Reading reading) {
        if (reading.objects.textObjects > 0)
            Logger.Warn(Logger.CATEGORY_RESOURCES, reading.file + ": " + reading.objects.textObjects
                    + " text objects left out (not read)");

        StringBuilder objectLayers = new StringBuilder();
        for (MapLayer layer : reading.layers) {
            if (layer instanceof ObjectLayer && (layer.usesDrawingAttributes() || layer.lightReception() != null))
                objectLayers.append(objectLayers.length() == 0 ? "" : ", ").append(layer.id()).append(' ')
                        .append(layer.name());
        }
        if (objectLayers.length() > 0)
            Logger.Warn(Logger.CATEGORY_RESOURCES, reading.file + ": object layers with an opacity, an offset, a tint,"
                    + " a parallax or a light reception, kept for the game, not applied to the objects: "
                    + objectLayers);
    }

    private static void readTileSets(JSONObject json, Reading reading) {
        JSONArray tileSets = json.optJSONArray("tilesets");
        int previous = 0;
        for (int i = 0; tileSets != null && i < tileSets.length(); ++i) {
            JSONObject entry = tileSets.getJSONObject(i);
            int firstGid = TiledFormat.requiredInt(entry, "firstgid", reading.file, "a tile set");
            if (firstGid <= previous)
                throw TiledFormat.error(reading.file, "the tile sets are not in the order of their first gids");
            previous = firstGid;

            if (entry.has("source")) {
                TileSet tileSet = reading.resources.resolveResource(TileSet.class, reading.file,
                        entry.getString("source"));
                reading.ranges.add(TiledObjects.GidRange.external(firstGid, tileSet, reading.resources));
            } else {
                // Written in the map: a tile set of the map only, its texture a dependency of the map
                TileSet tileSet = new TileSet(nameInMap(entry, i, reading), reading.file);
                TextureData texture = TiledTileSets.fill(tileSet, entry, reading.file, reading.resources,
                        reading.classes, TiledTileSets.EUse.MAP);
                // Read here: its path is the map's, the loader of tile sets has no file to read it from; outside the
                // registry, but loaded by the Resources of the map (its texture read from them)
                tileSet.attachTo(reading.resources);
                tileSet.addDependency(texture);
                tileSet.setPreloaded();
                reading.map.addDependency(texture);
                reading.ranges.add(new TiledObjects.GidRange(firstGid, tileSet, entry.optInt("tilecount", -1),
                        TiledObjects.EObjectAlignment.of(entry, reading.file)));
            }
        }
    }

    // Tiled lets two tile sets have one name, but the tiles a save keeps are found by it: the next ones get a number
    private static String nameInMap(JSONObject entry, int place, Reading reading) {
        String name = reading.map.getDataName() + "#" + entry.optString("name", String.valueOf(place));
        String unique = name;
        for (int number = 2; isTaken(unique, reading); ++number)
            unique = name + "~" + number;
        if (!unique.equals(name))
            Logger.Warn(Logger.CATEGORY_RESOURCES, reading.file + ": several tile sets written in the map are named "
                    + entry.optString("name") + ", this one is " + unique + " by its place: give each one its name");
        return unique;
    }

    private static boolean isTaken(String name, Reading reading) {
        for (TiledObjects.GidRange range : reading.ranges) {
            if (range.tileSet.getDataName().equals(name))
                return true;
        }
        return false;
    }

    private static void readLayers(JSONArray layers, Inherited parent, Reading reading) {
        for (int i = 0; i < layers.length(); ++i) {
            JSONObject layer = layers.getJSONObject(i);
            String type = layer.optString("type", "");
            String what = "layer " + layer.optInt("id", 0) + " " + layer.optString("name", "");
            Inherited inherited = inherit(parent, layer, reading.file, what);

            switch (type) {
                case "tilelayer":
                    reading.layers.add(tileLayer(layer, attributes(layer, inherited, reading), reading, what));
                    break;
                case "objectgroup":
                    reading.layers.add(new ObjectLayer(attributes(layer, inherited, reading),
                            TiledObjects.readAll(layer.optJSONArray("objects"), reading.objects)));
                    break;
                case "group": {
                    JSONArray children = layer.optJSONArray("layers");
                    if (children != null)
                        readLayers(children, inherited, reading);
                    break;
                }
                case "imagelayer": {
                    ImageLayer image = imageLayer(layer, attributes(layer, inherited, reading), reading, what);
                    if (image != null)
                        reading.layers.add(image);
                    break;
                }
                default:
                    throw TiledFormat.error(reading.file, what + " of an unknown type \"" + type + "\"");
            }
        }
    }

    private static Inherited inherit(Inherited parent, JSONObject layer, String file, String what) {
        int tint = layer.has("tintcolor") ? TiledFormat.color(layer.getString("tintcolor"), file, what) : 0xFFFFFFFF;
        return new Inherited(parent.visible && layer.optBoolean("visible", true),
                parent.opacity * TiledFormat.decimal(layer, "opacity", 1, file, what),
                parent.offsetX + TiledFormat.decimal(layer, "offsetx", 0, file, what),
                parent.offsetY + TiledFormat.decimal(layer, "offsety", 0, file, what),
                multiply(parent.tint, tint),
                parent.parallaxX * TiledFormat.decimal(layer, "parallaxx", 1, file, what),
                parent.parallaxY * TiledFormat.decimal(layer, "parallaxy", 1, file, what));
    }

    // Two colors 0xAARRGGBB multiplied component by component
    private static int multiply(int first, int second) {
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int product = (((first >>> shift) & 0xFF) * ((second >>> shift) & 0xFF) + 127) / 255;
            result |= product << shift;
        }
        return result;
    }

    private static MapLayer.Attributes attributes(JSONObject layer, Inherited inherited, Reading reading) {
        String className = TiledFormat.elementClass(layer);
        return new MapLayer.Attributes()
                .id(layer.optInt("id", 0))
                .name(layer.optString("name", ""))
                .className(className)
                .visible(inherited.visible)
                .opacity(inherited.opacity)
                .offset(inherited.offsetX, inherited.offsetY)
                .tint(inherited.tint)
                .parallax(inherited.parallaxX, inherited.parallaxY)
                .properties(TiledProperties.read(layer, className, reading.file, reading.classes));
    }

    // An image that is not a declared texture is reported and its layer left out (null): the map loads without it
    private static ImageLayer imageLayer(JSONObject json, MapLayer.Attributes attributes, Reading reading,
                                         String what) {
        TextureData texture;
        try {
            texture = reading.resources.resolveResource(TextureData.class, reading.file,
                    json.optString("image", ""));
        } catch (ResourceException e) {
            Logger.Warn(Logger.CATEGORY_RESOURCES, reading.file + ": the image " + what + " left out, its image is a"
                    + " texture declared in textures.json: " + e.getMessage());
            return null;
        }
        if (json.has("transparentcolor"))
            Logger.Warn(Logger.CATEGORY_RESOURCES, reading.file + ": the transparent color of the image " + what
                    + " is not applied: use the alpha of the image");

        ImageLayer layer = new ImageLayer(attributes, texture, json.optBoolean("repeatx", false),
                json.optBoolean("repeaty", false));
        if (layer.isVisible())
            reading.map.addDependency(texture);
        return layer;
    }

    private static TileLayer tileLayer(JSONObject json, MapLayer.Attributes attributes, Reading reading,
                                       String what) {
        int width = json.optInt("width", reading.width), height = json.optInt("height", reading.height);
        if (width != reading.width || height != reading.height)
            throw TiledFormat.error(reading.file, what + " of " + width + " x " + height + " tiles in a map of "
                    + reading.width + " x " + reading.height);

        long[] gids = gids(json, width * height, reading.file, what);
        TileLayer layer = new TileLayer(new Vector2i(width, height), attributes);
        for (int y = 0; y < height; ++y) {
            for (int x = 0; x < width; ++x) {
                long gid = gids[y * width + x];
                long local = gid & TiledObjects.GID_MASK;
                if (local == 0) {
                    layer.setTileType(x, y, -1);
                    continue;
                }

                int range = TiledObjects.rangeIndex(reading.ranges, local);
                if (range < 0)
                    throw TiledFormat.error(reading.file, what + ": gid " + local + " at " + x + ", " + y
                            + " of no tile set");
                reading.usedRanges.set(range);
                layer.setTileType(x, y, (int) ((local - 1) * TiledTileSets.IDS_PER_TILE)
                        + TiledObjects.orientation(gid));
            }
        }
        return layer;
    }

    // The gids of a tile layer (unsigned 32 bits), CSV (a JSON array) or base64, maybe compressed
    static long[] gids(JSONObject layer, int count, String file, String what) {
        Object data = layer.opt("data");
        if (data instanceof JSONArray) {
            JSONArray array = (JSONArray) data;
            if (array.length() != count)
                throw TiledFormat.error(file, what + " has " + array.length() + " tiles, " + count + " expected");
            long[] gids = new long[count];
            for (int i = 0; i < count; ++i)
                gids[i] = array.getLong(i) & 0xFFFFFFFFL;
            return gids;
        }

        if (!(data instanceof String))
            throw TiledFormat.error(file, what + " has no data (chunks of an infinite map are not read)");
        if (!"base64".equals(layer.optString("encoding", "csv")))
            throw TiledFormat.error(file, what + ": encoding " + layer.optString("encoding") + " not read");

        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(((String) data).trim());
        } catch (IllegalArgumentException e) {
            throw TiledFormat.error(file, what + ": invalid base64");
        }
        bytes = decompress(bytes, layer.optString("compression", ""), count * 4, file, what);
        if (bytes.length != count * 4)
            throw TiledFormat.error(file, what + " has " + bytes.length / 4 + " tiles, " + count + " expected");

        long[] gids = new long[count];
        for (int i = 0; i < count; ++i) {
            gids[i] = (bytes[4 * i] & 0xFFL) | (bytes[4 * i + 1] & 0xFFL) << 8 | (bytes[4 * i + 2] & 0xFFL) << 16
                    | (bytes[4 * i + 3] & 0xFFL) << 24;
        }
        return gids;
    }

    // At most expected + 1 bytes are inflated: a bomb or a wrong size is refused without filling the memory
    private static byte[] decompress(byte[] bytes, String compression, int expected, String file, String what) {
        if (compression.isEmpty())
            return bytes;
        if (!"zlib".equals(compression) && !"gzip".equals(compression))
            throw TiledFormat.error(file, what + ": compression " + compression + " not read (zlib, gzip or none)");

        try (InputStream in = "zlib".equals(compression)
                ? new InflaterInputStream(new ByteArrayInputStream(bytes))
                : new GZIPInputStream(new ByteArrayInputStream(bytes))) {
            byte[] out = new byte[expected + 1];
            int length = 0;
            while (length < out.length) {
                int read = in.read(out, length, out.length - length);
                if (read < 0)
                    break;
                length += read;
            }
            if (length > expected)
                throw TiledFormat.error(file, what + ": more data than the tiles of the layer");
            byte[] exact = new byte[length];
            System.arraycopy(out, 0, exact, 0, length);
            return exact;
        } catch (IOException e) {
            throw TiledFormat.error(file, what + ": invalid " + compression + " data (" + e.getMessage() + ")");
        }
    }
}
