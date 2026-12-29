package io.github.mightycode.mightylibdemo.scenes.sprites;

import io.github.mightycode.mightylib.graphics.game.LayersTileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.texture.Texture;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;
import org.joml.Vector3f;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_T;

/**
 * A tile map (LayersTileMapRenderer, animated tiles) whose first tile the key changes, and a texture atlas packed from
 * two images at the init of the scene (TextureDataAtlas), drawn whole. The tile map is a resource shared by the
 * scenes: the tile changed is set back at the unload.
 */
public final class TilesZone {
    /** The key of the zone (GLFW_KEY_..., a position), for the help of the scene. */
    public static final int CHANGE_TILE = GLFW_KEY_T;

    // The type the key gives to the first tile of the first layer
    private static final int CHANGED_TYPE = 78;
    // The longest side of the atlas drawn, in units of the world
    private static final float ATLAS_SIDE = 400;

    private final DemoZoneArea area;

    // Its own instance: the map is shared with the other scenes, which find it as it was
    private TileMapInstance tiles;
    private LayersTileMapRenderer mapRenderer;
    private RectangleRenderer atlasRenderer;
    private Text state;
    // The first tile has the changed type (the key alternates, even when the type of the map is the changed one)
    private boolean changed;

    // rect = {left, top, width, height} in units of the world
    public TilesZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    /** map = the tile map shown; atlas = the texture of the atlas, width x height its size in pixels. */
    public void launch(TileMap map, Texture atlas, int width, int height) {
        tiles = new TileMapInstance(map);
        changed = false;

        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Tile map and texture atlas");

        float left = area.x() + DemoZoneArea.MARGIN;
        float top = area.y() + 70;
        mapRenderer = new LayersTileMapRenderer("texture2D", false);
        mapRenderer.setTileMap(tiles);
        for (String category : mapRenderer.getCategories())
            mapRenderer.getTileMapRenderer(category).setPosition(new Vector3f(left, top, 0));

        float scale = ATLAS_SIDE / Math.max(width, height);
        atlasRenderer = new RectangleRenderer("texture2D");
        atlasRenderer.setMainTextureChannel(atlas);
        atlasRenderer.setSizePix(width * scale, height * scale);
        atlasRenderer.setPosition(new Vector2f(area.x() + area.width() - DemoZoneArea.MARGIN - ATLAS_SIDE, top));

        state = area.text(DemoZoneArea.MARGIN, 70 + ATLAS_SIDE + 15, 20);
        showState();
    }

    private void showState() {
        state.setText("Left: the tile map, " + tiles.map().mapWidth() + " x " + tiles.map().mapHeight() + " tiles, the first one of "
                + "type " + tiles.getTileType(0, 0, 0) + ". Right: the atlas of the tile set and the painting, "
                + "packed at the init.");
    }

    public void update(KeyboardManager keyboard) {
        if (keyboard.keyPressed(CHANGE_TILE)) {
            changed = !changed;
            tiles.setTileType(0, 0, 0, changed ? changedType() : tiles.map().getTileType(0, 0, 0));
            showState();
        }
        mapRenderer.update();
    }

    /** The map in play. */
    public TileMapInstance tiles() {
        return tiles;
    }

    // Another type than the one of the map
    private int changedType() {
        return tiles.map().getTileType(0, 0, 0) == CHANGED_TYPE ? CHANGED_TYPE + 1 : CHANGED_TYPE;
    }

    public void display() {
        area.display();
        mapRenderer.display();
        atlasRenderer.display();
    }

    public void unload() {
        area.unload();
        if (mapRenderer != null)
            mapRenderer.unload();
        if (atlasRenderer != null)
            atlasRenderer.unload();
    }
}
