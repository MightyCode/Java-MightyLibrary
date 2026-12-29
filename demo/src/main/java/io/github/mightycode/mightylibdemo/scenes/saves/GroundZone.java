package io.github.mightycode.mightylibdemo.scenes.saves;

import io.github.mightycode.mightylib.graphics.game.SlicedTileMapRenderer;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.scenes.Scene;
import org.joml.Vector3f;

/**
 * A small ground whose tiles a click digs and fills again. Each save has its own: the map in play is made over the
 * tiles changed that the states of the save keep, so nothing is copied when the save is written or read.
 */
public final class GroundZone {
    /** The batch of the scene: the map and its tile set. */
    public static final String BATCH = "saveslots";
    public static final String MAP = "dugGround";
    private static final int LAYER = 0;
    // Virtual pixels per pixel of a tile
    private static final float SCALE = 2;

    private final Scene scene;
    private final float left, top, width, height;

    private TileMap map;
    // The map in play of the save, null when none is played
    private TileMapInstance tiles;
    private GameSave played;
    private SlicedTileMapRenderer renderer;
    private float mapLeft, mapTop;

    // rect = {left, top, width, height} in virtual pixels
    public GroundZone(Scene scene, float[] rect) {
        this.scene = scene;
        left = rect[0];
        top = rect[1];
        width = rect[2];
        height = rect[3];
    }

    /** map = the ground as drawn, {@link #MAP}. */
    public void launch(TileMap map) {
        this.map = map;
        mapLeft = left + (width - map.mapWidth() * tileSize()) / 2;
        mapTop = top + (height - map.mapHeight() * tileSize()) / 2;
        renderer = new SlicedTileMapRenderer(EngineResources.TEXTURE_2D, false);
        renderer.setReferenceCamera(scene.screenCamera2D());
        // On the screen a unit is a pixel, the map has several pixels per unit
        float scale = SCALE * map.pixelsPerUnit();
        renderer.setScale(new Vector3f(scale, scale, 1));
        renderer.setPosition(new Vector3f(mapLeft, mapTop, 0));
    }

    private float tileSize() {
        return map.tileWidth() * SCALE;
    }

    /** The save played now, {@code null} for none: its ground is shown. */
    public void play(GameSave save) {
        if (save == played)
            return;
        played = save;
        tiles = save == null ? null : new TileMapInstance(map, save.states().tiles(MAP));
        if (tiles != null)
            renderer.setTileMap(tiles);
    }

    /** Digs the tile at this point of the screen, or puts back the one of the map; nothing outside of the ground. */
    public void click(float x, float y) {
        int column = (int) Math.floor((x - mapLeft) / tileSize()), row = (int) Math.floor((y - mapTop) / tileSize());
        if (tiles == null || column < 0 || column >= map.mapWidth() || row < 0 || row >= map.mapHeight())
            return;
        int drawn = map.getTileType(LAYER, column, row);
        tiles.setTileType(LAYER, column, row, tiles.getTileType(LAYER, column, row) < 0 ? drawn : -1);
    }

    public void update() {
        if (tiles != null)
            renderer.update();
    }

    /** How many tiles are dug. */
    public int dug() {
        return tiles == null ? 0 : tiles.changes().count();
    }

    public String state() {
        return tiles == null ? "no save played" : dug() + " tiles dug";
    }

    /** The center of a tile on the screen, for the tests: {x, y} in virtual pixels. */
    public float[] centerOf(int column, int row) {
        return new float[]{mapLeft + (column + 0.5f) * tileSize(), mapTop + (row + 0.5f) * tileSize()};
    }

    public void display() {
        if (tiles != null)
            renderer.display();
    }

    public void unload() {
        if (renderer != null)
            renderer.unload();
    }
}
