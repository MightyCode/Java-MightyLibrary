package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.EPropertyType;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.MapResourceProperties;
import io.github.mightycode.mightylib.resources.map.TileSet;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// The objects of a file of Tiled (a map): templates merged, tile objects normalized, properties completed
final class TiledObjects {
    // Flags of the flips in the high bits of a gid of Tiled; the next one marks a hexagonal rotation
    static final long FLIP_HORIZONTAL = 0x80000000L;
    static final long FLIP_VERTICAL = 0x40000000L;
    static final long FLIP_DIAGONAL = 0x20000000L;
    static final long GID_MASK = 0x0FFFFFFFL;

    // The orientation of the engine (flip * 4 + rotation) of each combination horizontal | vertical << 1 |
    // diagonal << 2 of Tiled: its diagonal flip first, then its horizontal and vertical flips
    private static final int[] ORIENTATIONS = {0, 4, 8, 2, 7, 1, 3, 5};

    private TiledObjects() {}

    // The orientation of the engine of the flags of a gid
    static int orientation(long gid) {
        int index = ((gid & FLIP_HORIZONTAL) != 0 ? 1 : 0) | ((gid & FLIP_VERTICAL) != 0 ? 2 : 0)
                | ((gid & FLIP_DIAGONAL) != 0 ? 4 : 0);
        return ORIENTATIONS[index];
    }

    // The point of its box Tiled places a tile object by ("objectalignment" of its tile set), in parts of the box from
    // its top left corner; "unspecified" (the default) is the bottom left corner in an orthogonal map
    enum EObjectAlignment {
        UNSPECIFIED(0, 1),
        TOPLEFT(0, 0), TOP(0.5f, 0), TOPRIGHT(1, 0),
        LEFT(0, 0.5f), CENTER(0.5f, 0.5f), RIGHT(1, 0.5f),
        BOTTOMLEFT(0, 1), BOTTOM(0.5f, 1), BOTTOMRIGHT(1, 1);

        final float x, y;

        EObjectAlignment(float x, float y) {
            this.x = x;
            this.y = y;
        }

        // Of the JSON of a tile set written in this file
        static EObjectAlignment of(JSONObject tileSet, String file) {
            String written = tileSet.optString("objectalignment", "unspecified");
            for (EObjectAlignment alignment : values()) {
                if (alignment.name().equalsIgnoreCase(written))
                    return alignment;
            }
            throw TiledFormat.error(file, "unknown object alignment \"" + written + "\" of a tile set");
        }
    }

    // A tile set of a file, its first gid, its number of tiles (-1 if unknown), how its tile objects are placed
    static final class GidRange {
        final int firstGid;
        final TileSet tileSet;
        final int count;
        final EObjectAlignment alignment;

        GidRange(int firstGid, TileSet tileSet, int count, EObjectAlignment alignment) {
            this.firstGid = firstGid;
            this.tileSet = tileSet;
            this.count = count;
            this.alignment = alignment;
        }

        // An external tile set, maybe not read yet (a dependency): what its objects need from its file. Of another
        // format than .tsj, its number of tiles is unknown
        static GidRange external(int firstGid, TileSet tileSet, Resources resources) {
            String path = tileSet.path();
            if (!path.toLowerCase(Locale.ROOT).endsWith(".tsj"))
                return new GidRange(firstGid, tileSet, -1, EObjectAlignment.UNSPECIFIED);

            JSONObject json = FileMethods.readJSONObject(resources.sources(), path);
            return new GidRange(firstGid, tileSet, json.optInt("tilecount", -1), EObjectAlignment.of(json, path));
        }

        boolean contains(long gid) {
            return gid >= firstGid && (count < 0 || gid - firstGid < count);
        }
    }

    // The index of the range of a gid without its flags (ranges in the order of their first gids), -1 if none
    static int rangeIndex(List<GidRange> ranges, long gid) {
        int found = -1;
        for (int i = 0; i < ranges.size() && ranges.get(i).firstGid <= gid; ++i)
            found = i;
        return found >= 0 && ranges.get(found).contains(gid) ? found : -1;
    }

    // A template read once per file: its object, its file, the tile set of its tile object
    private static final class Template {
        final JSONObject object;
        final String file;
        final GidRange tileSet;

        Template(JSONObject object, String file, GidRange tileSet) {
            this.object = object;
            this.file = file;
            this.tileSet = tileSet;
        }
    }

    /**
     * What reading the objects of one file needs: its tile sets by gid (in the order of their first gids), the
     * classes, the data that depends on the templates and tile sets it uses.
     */
    static final class Context {
        final String file;
        final Resources resources;
        final TiledClasses classes;
        final DataType reader;
        private final List<GidRange> ranges;
        private final Map<String, Template> templates = new HashMap<>();
        int textObjects;

        Context(String file, Resources resources, TiledClasses classes, DataType reader, List<GidRange> ranges) {
            this.file = file;
            this.resources = resources;
            this.classes = classes;
            this.reader = reader;
            this.ranges = ranges;
        }

        // The range of a gid without its flags, null if none
        GidRange range(long gid) {
            int index = rangeIndex(ranges, gid);
            return index < 0 ? null : ranges.get(index);
        }

        private Template template(String reference) {
            String path = TiledFormat.path(file, reference);
            Template known = templates.get(path);
            if (known != null)
                return known;

            TiledTemplate data = resources.getResourceByPath(TiledTemplate.class, path);
            if (data == null)
                throw TiledFormat.error(file, "template " + reference + " (" + path + ") is not a template of the"
                        + " sources");
            reader.addDependency(data);

            JSONObject json = FileMethods.readJSONObject(resources.sources(), path);
            JSONObject object = json.optJSONObject("object");
            if (object == null)
                throw TiledFormat.error(path, "a template without object");

            GidRange tileSet = null;
            JSONObject tileSetJson = json.optJSONObject("tileset");
            if (tileSetJson != null) {
                if (!tileSetJson.has("source"))
                    throw TiledFormat.error(path, "the tile set of a template is an external tile set (.tsj)");
                TileSet set = resources.resolveResource(TileSet.class, path, tileSetJson.getString("source"));
                reader.addDependency(set);
                tileSet = GidRange.external(TiledFormat.requiredInt(tileSetJson, "firstgid", path, "the tile set"),
                        set, resources);
            }

            Template template = new Template(object, path, tileSet);
            templates.put(path, template);
            return template;
        }
    }

    // The text of each property that names a resource (Resources.mapResourceProperties), class and template included:
    // its resource is a dependency of the map; an empty text or an unknown name is left out (the game reports it)
    private static void addResourceDependencies(MapProperties properties, Context context) {
        MapResourceProperties named = context.resources.mapResourceProperties();
        if (named.isEmpty())
            return;
        for (String property : named.properties()) {
            if (properties.type(property) != EPropertyType.STRING)
                continue;
            String name = properties.getString(property, "");
            if (name.isEmpty())
                continue;
            Class<? extends DataType> type = named.type(property);
            if (!context.resources.isExistingResource(type, name))
                continue;
            context.reader.addDependency(context.resources.getResource(type, name));
        }
    }

    /**
     * The object of a file: its template first when it has one (the object writes only what it changes), its
     * properties completed by its class; null for a text object (not read, counted in the context).
     */
    static MapObject read(JSONObject json, Context context) {
        int id = TiledFormat.requiredInt(json, "id", context.file, "an object");
        String what = "object " + id;
        Template template = json.has("template") ? context.template(json.getString("template")) : null;

        JSONObject merged = json;
        if (template != null) {
            merged = new JSONObject();
            copy(template.object, merged);
            copy(json, merged);
        }

        if (merged.has("text")) {
            ++context.textObjects;
            return null;
        }

        String className = TiledFormat.objectClass(merged);
        MapProperties.Builder properties = MapProperties.builder().className(className)
                .putAll(context.classes.defaults(className));
        if (template != null)
            putProperties(properties, template.object, template.file, context.classes);
        putProperties(properties, json, context.file, context.classes);
        MapProperties built = properties.build();
        addResourceDependencies(built, context);

        MapObject.Builder object = MapObject.builder(id)
                .name(merged.optString("name", ""))
                .className(className)
                .visible(merged.optBoolean("visible", true))
                .rotation(TiledFormat.decimal(merged, "rotation", 0, context.file, what))
                .properties(built);

        float x = TiledFormat.decimal(merged, "x", 0, context.file, what);
        float y = TiledFormat.decimal(merged, "y", 0, context.file, what);
        float width = TiledFormat.decimal(merged, "width", 0, context.file, what);
        float height = TiledFormat.decimal(merged, "height", 0, context.file, what);

        if (merged.has("gid")) {
            long gid = merged.getLong("gid");
            GidRange range = json.has("gid") || template == null ? context.range(gid & GID_MASK) : template.tileSet;
            if (range == null || !range.contains(gid & GID_MASK))
                throw TiledFormat.error(context.file, what + ": gid " + (gid & GID_MASK) + " of no tile set");
            int tileId = (int) ((gid & GID_MASK) - range.firstGid);
            // Placed by a point of its box, which it turns around
            object.tile(x - width * range.alignment.x, y - height * range.alignment.y, width, height, range.tileSet,
                    tileId, orientation(gid)).pivot(x, y);
            return object.build();
        }

        EMapObjectShape shape = TiledFormat.shape(merged);
        switch (shape) {
            case POINT:
                object.point(x, y);
                break;
            case ELLIPSE:
                object.ellipse(x, y, width, height);
                break;
            case POLYGON:
            case POLYLINE: {
                JSONArray points = merged.getJSONArray(shape == EMapObjectShape.POLYGON ? "polygon" : "polyline");
                if (points.length() == 0)
                    throw TiledFormat.error(context.file, what + ": a " + shape + " without point");
                float[] coordinates = TiledFormat.points(points, context.file, what);
                if (shape == EMapObjectShape.POLYGON)
                    object.polygon(x, y, coordinates);
                else
                    object.polyline(x, y, coordinates);
                break;
            }
            case RECTANGLE:
            case TILE:
            default:
                object.rectangle(x, y, width, height);
                break;
        }
        return object.build();
    }

    // Every key of from into to, but the template and the properties (merged by name)
    private static void copy(JSONObject from, JSONObject to) {
        Iterator<String> keys = from.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!"template".equals(key) && !"properties".equals(key))
                to.put(key, from.get(key));
        }
    }

    private static void putProperties(MapProperties.Builder builder, JSONObject element, String file,
                                      TiledClasses classes) {
        JSONArray list = element.optJSONArray("properties");
        for (int i = 0; list != null && i < list.length(); ++i)
            TiledProperties.put(builder, list.getJSONObject(i), file, classes);
    }

    // The objects of an "objects" array, text objects left out
    static List<MapObject> readAll(JSONArray objects, Context context) {
        List<MapObject> read = new ArrayList<>(objects == null ? 0 : objects.length());
        for (int i = 0; objects != null && i < objects.length(); ++i) {
            MapObject object = read(objects.getJSONObject(i), context);
            if (object != null)
                read.add(object);
        }
        return read;
    }
}
