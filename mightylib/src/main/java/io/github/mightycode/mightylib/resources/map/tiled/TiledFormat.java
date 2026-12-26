package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.TileShape;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import org.json.JSONArray;
import org.json.JSONObject;

// Reading helpers of the JSON files of Tiled: every error is a ResourceException naming the file
final class TiledFormat {
    private TiledFormat() {}

    static ResourceException error(String file, String message) {
        return new ResourceException(file + ": " + message);
    }

    static int requiredInt(JSONObject json, String key, String file, String what) {
        if (!json.has(key))
            throw error(file, what + " has no " + key);

        Object value = json.get(key);
        if (!(value instanceof Number))
            throw error(file, what + ": " + key + " is not a number (" + value + ")");

        return ((Number) value).intValue();
    }

    static float decimal(JSONObject json, String key, float defaultValue, String file, String what) {
        if (!json.has(key))
            return defaultValue;

        Object value = json.get(key);
        if (!(value instanceof Number))
            throw error(file, what + ": " + key + " is not a number (" + value + ")");

        return ((Number) value).floatValue();
    }

    /**
     * The class of a tile or an object: "type" in the JSON of Tiled (kept for compatibility), "class" in some
     * versions; "" if none.
     */
    static String objectClass(JSONObject json) {
        String type = json.optString("type", "");
        return type.isEmpty() ? json.optString("class", "") : type;
    }

    // The class of a map, a layer or a tile set: "class" ("type" is the kind of the element there)
    static String elementClass(JSONObject json) {
        return json.optString("class", "");
    }

    // A reference written in a file, as a logical path
    static String path(String file, String reference) {
        try {
            return ResourceSources.relativeTo(file, reference);
        } catch (IllegalArgumentException e) {
            throw error(file, e.getMessage());
        }
    }

    // #AARRGGBB or #RRGGBB (opaque) as 0xAARRGGBB: the alpha first, unlike the colors of the engine (Color4f)
    static int color(String value, String file, String what) {
        String hex = value.startsWith("#") ? value.substring(1) : value;
        // The digits only: a parse of a number also takes a sign
        if ((hex.length() != 6 && hex.length() != 8) || !hex.chars().allMatch(c -> Character.digit(c, 16) >= 0))
            throw error(file, what + ": color " + value + " is not #AARRGGBB");
        int color = Integer.parseUnsignedInt(hex, 16);
        return hex.length() == 6 ? 0xFF000000 | color : color;
    }

    // x0, y0, x1, y1... of an array of {x, y}
    static float[] points(JSONArray array, String file, String what) {
        float[] points = new float[array.length() * 2];
        for (int i = 0; i < array.length(); ++i) {
            JSONObject point = array.getJSONObject(i);
            points[2 * i] = decimal(point, "x", 0, file, what);
            points[2 * i + 1] = decimal(point, "y", 0, file, what);
        }
        return points;
    }

    // The shape of an object of Tiled without gid: rectangle by default
    static EMapObjectShape shape(JSONObject object) {
        if (object.optBoolean("point", false))
            return EMapObjectShape.POINT;
        if (object.optBoolean("ellipse", false))
            return EMapObjectShape.ELLIPSE;
        if (object.has("polygon"))
            return EMapObjectShape.POLYGON;
        if (object.has("polyline"))
            return EMapObjectShape.POLYLINE;
        return EMapObjectShape.RECTANGLE;
    }

    // A zone of a tile (an object of its objectgroup), in pixels of the tile
    static TileShape tileShape(JSONObject object, String file, String what, TiledClasses classes) {
        EMapObjectShape shape = shape(object);
        float x = decimal(object, "x", 0, file, what), y = decimal(object, "y", 0, file, what);
        String name = object.optString("name", "");
        String className = objectClass(object);
        if (shape == EMapObjectShape.POLYGON || shape == EMapObjectShape.POLYLINE) {
            JSONArray points = object.getJSONArray(shape == EMapObjectShape.POLYGON ? "polygon" : "polyline");
            if (points.length() == 0)
                throw error(file, what + ": a " + shape + " without point");
            return TileShape.path(shape, x, y, points(points, file, what), name,
                    TiledProperties.read(object, className, file, classes));
        }

        return TileShape.box(shape, x, y, decimal(object, "width", 0, file, what),
                decimal(object, "height", 0, file, what), name, TiledProperties.read(object, className, file, classes));
    }
}
