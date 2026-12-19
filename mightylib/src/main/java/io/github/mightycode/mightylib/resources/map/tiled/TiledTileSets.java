package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.resources.map.TileShape;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2i;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

// Fills a TileSet from the JSON of a Tiled tile set: an external one (.tsj, a resource) or one written in a map
final class TiledTileSets {
    // Ids of a tile set of Tiled: each tile takes 16 ids, its orientation (flip * 4 + rotation) in the low bits
    static final int IDS_PER_TILE = 16;

    // What the tile set is read for
    enum EUse {
        // A tile set of the resources: it counts its tiles from its texture
        RESOURCE,
        // A tile set written in a map: its tiles counted from the file
        MAP,
        // The set of animations of a .tsj, also read as a RESOURCE: counted from the file, its warnings left to the
        // tile set of the resources
        ANIMATIONS
    }

    private TiledTileSets() {}

    /**
     * @param file the file that writes the tile set (references relative to it)
     * @return the texture of the tile set, its dependency
     */
    static TextureData fill(TileSet tileSet, JSONObject json, String file, Resources resources, TiledClasses classes,
                            EUse use) {
        boolean warn = use != EUse.ANIMATIONS;
        String what = "tile set " + json.optString("name", tileSet.getDataName());
        if (!json.has("image"))
            throw TiledFormat.error(file, what + " is a collection of images: not read (one image per tile set)");
        if (json.optInt("margin", 0) != 0 || json.optInt("spacing", 0) != 0)
            throw TiledFormat.error(file, what + " has a margin or a spacing: not read (tiles side by side only)");

        int tileWidth = TiledFormat.requiredInt(json, "tilewidth", file, what);
        int tileHeight = TiledFormat.requiredInt(json, "tileheight", file, what);
        if (tileWidth <= 0 || tileHeight <= 0)
            throw TiledFormat.error(file, what + ": tiles of " + tileWidth + " x " + tileHeight);

        tileSet.setTileParameters(true, true);
        TextureData texture = texture(json.getString("image"), file, resources);
        tileSet.setTileSize(texture, new Vector2i(tileWidth, tileHeight));
        if (use != EUse.RESOURCE) {
            int columns = Math.max(1, json.optInt("columns", 1));
            int count = json.optInt("tilecount", columns);
            tileSet.setTilesNumberAxis(columns, Math.max(1, (count + columns - 1) / columns));
        }

        tileSet.setProperties(TiledProperties.read(json, TiledFormat.elementClass(json), file, classes));

        JSONArray tiles = json.optJSONArray("tiles");
        if (tiles == null)
            return texture;

        int rotatedZones = 0;
        for (int i = 0; i < tiles.length(); ++i) {
            JSONObject tile = tiles.getJSONObject(i);
            int id = TiledFormat.requiredInt(tile, "id", file, what + ", a tile");
            String tileWhat = what + ", tile " + id;
            MapProperties properties = TiledProperties.read(tile, TiledFormat.objectClass(tile), file, classes);

            List<TileShape> shapes = new ArrayList<>();
            JSONObject group = tile.optJSONObject("objectgroup");
            JSONArray objects = group == null ? null : group.optJSONArray("objects");
            if (objects != null) {
                for (int o = 0; o < objects.length(); ++o) {
                    JSONObject object = objects.getJSONObject(o);
                    if (object.has("text") || object.has("gid")) {
                        if (warn)
                            Logger.Warn(Logger.CATEGORY_RESOURCES, file + ": " + tileWhat
                                    + " has a zone of text or of tile: ignored");
                        continue;
                    }
                    if (TiledFormat.decimal(object, "rotation", 0, file, tileWhat) != 0)
                        ++rotatedZones;
                    shapes.add(TiledFormat.tileShape(object, file, tileWhat, classes));
                }
            }
            tileSet.setTile(id, properties, shapes);

            JSONArray frames = tile.optJSONArray("animation");
            if (frames != null && frames.length() > 0) {
                TileSet.TileAnimation animation = new TileSet.TileAnimation(id * IDS_PER_TILE, frames.length());
                for (int f = 0; f < frames.length(); ++f) {
                    JSONObject frame = frames.getJSONObject(f);
                    int frameTile = TiledFormat.requiredInt(frame, "tileid", file, tileWhat + ", frame " + f);
                    int duration = TiledFormat.requiredInt(frame, "duration", file, tileWhat + ", frame " + f);
                    if (duration <= 0)
                        throw TiledFormat.error(file, tileWhat + ", frame " + f + ": duration " + duration
                                + " ms, more than 0 needed");
                    animation.setFrame(f, frameTile * IDS_PER_TILE, duration / 1000f);
                }
                tileSet.addAnimation(animation.getReferenceId(), animation);
            }
        }

        if (warn && rotatedZones > 0)
            Logger.Warn(Logger.CATEGORY_RESOURCES, file + ": " + what + " has " + rotatedZones
                    + " rotated zones of tiles: their rotation is ignored");
        return texture;
    }

    // The texture of the image, a texture of the resources at that path (textures.json)
    private static TextureData texture(String image, String file, Resources resources) {
        try {
            return resources.resolveResource(TextureData.class, file, image);
        } catch (ResourceException e) {
            throw new ResourceException(e.getMessage() + " (the image of a tile set is a texture declared in"
                    + " textures.json)");
        }
    }
}
