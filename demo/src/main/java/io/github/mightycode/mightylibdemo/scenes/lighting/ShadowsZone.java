package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.Occluder2DComponent;
import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.graphics.game.SlicedTileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Occluder2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.TileMapOccluderGrid;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.Random;

/**
 * The zone shadows of Lighting2D: torches with shadows in the rooms of a map of several screens (shadowsRoom.tmj, 120
 * x 45 tiles of 16 pixels at 1 pixel per unit) whose walls (tiles with the property Opaque) stop their light; their
 * light lights the face of the walls on one tile. A torch inside a wall, a door, a moving platform that carries an
 * occluder, a tile changed on demand.
 */
public final class ShadowsZone {
    public static final String MAP = "shadowsRoom";
    public static final float WIDTH = 1920;
    public static final float HEIGHT = 720;
    private static final int TILE = 16;
    // The tile switched by switchTile, in the middle room
    private static final int CHANGED_COLUMN = 60;
    private static final int CHANGED_ROW = 22;

    private final float x;
    private final float y;
    private final TileMap map;
    private final TileMapInstance tiles;
    private final Torches torches;
    private final SlicedTileMapRenderer walls;
    private final Occluder2D door;
    private final RectangleRenderer doorRectangle;
    private final int wallType;
    private final Random torchPlaces = new Random(7);

    /**
     * @param map the map shadowsRoom, loaded by the scene
     * @param x   the left of the zone, in pixels of the world
     * @param y   the top of the zone, in pixels of the world
     */
    public ShadowsZone(Lighting2D lighting, EntityWorld world, ZoneShapes shapes, Torches torches, TileMap map,
                       float x, float y) {
        this.x = x;
        this.y = y;
        this.map = map;
        tiles = new TileMapInstance(map);
        this.torches = torches;
        shapes.rectangle(x, y, WIDTH, HEIGHT, new Color4f(0.55f, 0.5f, 0.45f, 1f));
        wallType = map.getTileType(0, 0, 0);
        walls = new SlicedTileMapRenderer(EngineResources.TEXTURE_2D, false);
        walls.setTileMap(tiles);
        walls.setPosition(new Vector3f(x, y, 0f));
        lighting.addOccluderGrid(TileMapOccluderGrid.ofProperty(tiles, TILE, "Opaque", 0)
                .setOrigin((int) x, (int) y));
        lighting.setShadowDepth(TILE);

        // A torch every 10 tiles where the map has no wall, and one inside the wall between the first two rooms
        for (int row = 4; row < map.mapHeight(); row += 9) {
            for (int column = 5; column < map.mapWidth(); column += 10) {
                if (map.getTileType(0, column, row) < 0)
                    torch(column, row);
            }
        }
        torch(40, 4);
        // A lamp with a size over the moving platform, whose shadow has a soft edge
        torches.addLamp(x + 60 * TILE, y + 33 * TILE, 48, 20);

        // The door in the wall between the first two rooms (rows 21 to 23), closed at first
        door = new Occluder2D(TILE, 3 * TILE).setPosition(x + 40 * TILE + TILE * 0.5f, y + 21 * TILE + 1.5f * TILE);
        lighting.addOccluder(door);
        doorRectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        doorRectangle.setColorMode(new Color4f(0.45f, 0.3f, 0.15f, 1f));
        doorRectangle.setSizePix(TILE, 3 * TILE);
        doorRectangle.setPosition(new Vector2f(x + 40 * TILE, y + 21 * TILE));

        // A platform that carries its shadow across the middle room
        Entity platform = MovingPlatform.of(x + 46 * TILE, x + 72 * TILE, y + 38 * TILE, 48, 12);
        platform.add(new SpriteComponent(ZoneShapes.rectangleOf(48, 12, new Color4f(0.3f, 0.3f, 0.35f, 1f))))
                .setOwnsRenderer(true);
        platform.add(new Occluder2DComponent());
        world.add(platform);
    }

    // A torch with shadows at the middle of a tile of the map
    private void torch(int column, int row) {
        torches.add(x + column * TILE + TILE * 0.5f, y + row * TILE + TILE * 0.5f);
    }

    /** Opens or closes the door. */
    public void switchDoor() {
        door.setEnabled(!door.isEnabled());
    }

    /** Adds or removes the wall tile of the middle room. */
    public void switchTile() {
        boolean wall = tiles.getTileType(0, CHANGED_COLUMN, CHANGED_ROW) >= 0;
        tiles.setTileType(0, CHANGED_COLUMN, CHANGED_ROW, wall ? -1 : wallType);
    }

    /** Ten torches more where the map has no wall (to measure the cost of the shadows). */
    public void moreTorches() {
        for (int added = 0; added < 10; ) {
            int column = 1 + torchPlaces.nextInt(map.mapWidth() - 2);
            int row = 1 + torchPlaces.nextInt(map.mapHeight() - 2);
            if (tiles.getTileType(0, column, row) >= 0)
                continue;
            torch(column, row);
            ++added;
        }
    }

    public void update() {
        walls.update();
    }

    public void display() {
        walls.display();
        if (door.isEnabled())
            doorRectangle.display();
    }

    public void unload() {
        walls.unload();
        doorRectangle.unload();
    }
}
