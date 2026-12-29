package io.github.mightycode.mightylibdemo.scenes.entities;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.graphics.game.SlicedTileMapRenderer;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileMapSlice;

/**
 * The tiles in front of the player (the tile layer whose property {@code Fades} is true) fade while the player is
 * behind one of them: the opacity of their slice, the map itself unchanged. Without GL but the call to the renderer.
 */
public final class FrontCover {
    private static final String FADES = "Fades";
    private static final float FADED = 0.35f;
    // Opacity per second
    private static final float SPEED = 4f;

    private TileMap map;
    private int version = -1;
    private TileLayer layer;
    private int slice = -1;
    private float opacity = 1f;

    /** Moves the fade by this time, in seconds, and gives it to the slice of the renderer of this map. */
    public void update(TileMapInstance tiles, Entity player, SlicedTileMapRenderer slices, float seconds) {
        TileMap room = tiles.map();
        if (map != room || version != room.getVersion()) {
            // Another room or the same one read again: the setting of the renderer is by slice number
            if (slice >= 0)
                slices.setOpacity(slice, 1f);
            find(room);
        }
        if (slice < 0)
            return;

        float target = isBehind(tiles, layer, player) ? FADED : 1f;
        float step = SPEED * seconds;
        opacity += Math.max(-step, Math.min(step, target - opacity));
        slices.setOpacity(slice, opacity);
    }

    private void find(TileMap room) {
        map = room;
        version = room.getVersion();
        layer = coverOf(room);
        slice = layer == null ? -1 : sliceOf(room, layer);
        opacity = 1f;
    }

    /** The first tile layer that fades, null without any. */
    static TileLayer coverOf(TileMap map) {
        for (int number = 0; number < map.tileLayerCount(); ++number) {
            if (map.tileLayer(number).properties().getBool(FADES, false))
                return map.tileLayer(number);
        }
        return null;
    }

    static int sliceOf(TileMap map, MapLayer layer) {
        for (TileMapSlice slice : map.slices()) {
            if (slice.firstLayerIndex() <= layer.index() && layer.index() <= slice.lastLayerIndex())
                return slice.index();
        }
        return -1;
    }

    /** Whether a tile of the layer covers a part of the player (whose box is in units of the map). */
    static boolean isBehind(TileMapInstance tiles, TileLayer layer, Entity player) {
        TileMap map = tiles.map();
        float tilesPerUnit = map.pixelsPerUnit() / map.tileWidth();
        int left = Math.max(0, (int) Math.floor(player.x() * tilesPerUnit));
        int right = Math.min(map.mapWidth(), (int) Math.ceil((player.x() + player.width()) * tilesPerUnit));
        int top = Math.max(0, (int) Math.floor(player.y() * tilesPerUnit));
        int bottom = Math.min(map.mapHeight(), (int) Math.ceil((player.y() + player.height()) * tilesPerUnit));
        for (int row = top; row < bottom; ++row) {
            for (int column = left; column < right; ++column) {
                if (tiles.getTileType(layer.tileLayerNumber(), column, row) >= 0)
                    return true;
            }
        }
        return false;
    }
}
