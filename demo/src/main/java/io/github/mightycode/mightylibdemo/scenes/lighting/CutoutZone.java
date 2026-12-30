package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.graphics.game.SlicedTileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.Cutout2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.IOccluderGrid2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.TileMapOccluderGrid;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.TileMapArcadeGrid;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * The zone cutout of Lighting2D: a room whose hollow wall exists outside the zones of a set and whose bridge exists
 * only inside them (CutoutRoom), the same pixels in the drawing (slices of the map cut by the cutout image), the
 * shadows (a torch behind the wall, a torch under the bridge) and the collisions (an actor with a step height); a
 * foreground in front of the actor, drawn only, erased around the zones with a dithered edge. Behind the hollow wall, a
 * dark room (an object of the map, MapAmbientLightZoneFactory): sharp against the wall, faded on its open side, its
 * background lit by the ambient light alone. The zone is the one of a stone, held by the actor or put down.
 */
public final class CutoutZone {
    public static final String MAP = "cutoutRoom";
    public static final float WIDTH = CutoutRoom.COLUMNS * CutoutRoom.TILE;
    public static final float HEIGHT = CutoutRoom.ROWS * CutoutRoom.TILE;
    private static final int TILE = CutoutRoom.TILE;
    private static final int[] RADII = {24, 40, 56};
    private static final int[] EDGES = {0, 2, 4};
    // The slice of the foreground, in front of the entities
    private static final int FOREGROUND = 3;

    private final SlicedTileMapRenderer layers;
    private final CutoutRoom room;
    private final Cutout2D cutout;
    private final CutoutStone stone;
    private int radius = 1;
    // A dithered edge at first: the band shows on the foreground
    private int edge = 1;
    private boolean rectangleShape;

    /**
     * @param map    the map cutoutRoom, loaded by the scene
     * @param cutout the cutout image of the scene, given the set of the room here
     * @param x      the left of the zone, in pixels of the world
     * @param y      the top of the zone, in pixels of the world
     */
    public CutoutZone(Lighting2D lighting, EntityWorld world, ZoneShapes shapes, Torches torches, TileMap map,
                      Cutout2D cutout, int x, int y) {
        shapes.rectangle(x, y, WIDTH, HEIGHT, new Color4f(0.5f, 0.47f, 0.42f, 1f));
        // The background of the room behind the hollow wall: a torch does not light it, the dark zone darkens it
        shapes.rectangle(x + 16 * TILE, y + TILE, 23 * TILE, 13 * TILE, new Color4f(0.45f, 0.6f, 0.85f, 1f))
                .setLightReception(ELightReception2D.AMBIENT);
        TileMapInstance tiles = world.instance(map);
        // The dark zone
        world.spawnMap(tiles, x, y);
        TileMapArcadeGrid walls = layerGrid(tiles, 0, EArcadeCell.SOLID).setOrigin(x, y);
        TileMapArcadeGrid planks = layerGrid(tiles, 1, EArcadeCell.ONE_WAY).setOrigin(x, y);
        TileMapArcadeGrid hollow = layerGrid(tiles, 2, EArcadeCell.SOLID).setOrigin(x, y);
        TileMapArcadeGrid bridge = layerGrid(tiles, 3, EArcadeCell.SOLID).setOrigin(x, y);
        ArcadeWorld2D physics = new ArcadeWorld2D("cutout").setPixelsPerUnit(1);
        room = new CutoutRoom(walls, planks, hollow, bridge, physics);
        this.cutout = cutout.setSet(room.set()).setEdge(EDGES[edge]);

        // The slices (object layers between them): the walls and the planks, the hollow wall outside the zones, the
        // bridge inside, the foreground outside (drawn after the entities)
        layers = new SlicedTileMapRenderer(EngineResources.TEXTURE_2D, false);
        layers.setTileMap(tiles);
        layers.setPosition(new Vector3f(x, y, 0f));
        layers.setCutout(1, ECutoutSide.OUTSIDE);
        layers.setCutout(2, ECutoutSide.INSIDE);
        layers.setCutout(FOREGROUND, ECutoutSide.OUTSIDE);
        // The walls whole, the hollow wall and the bridge cut as their collisions; the foreground stops nothing
        lighting.addOccluderGrid(TileMapOccluderGrid.ofProperty(tiles, TILE, "Opaque", 0).setOrigin(x, y));
        for (IOccluderGrid2D grid : room.shadowGrids())
            lighting.addOccluderGrid(grid);
        // Behind the hollow wall, and in the pit under the bridge: the bridge in a zone stops its light
        torches.add(x + 21 * TILE + TILE * 0.5f, y + 9 * TILE + TILE * 0.5f);
        torches.add(x + 29 * TILE, y + 16 * TILE + TILE * 0.5f);

        // The stone and its zone, held by the actor
        world.setCutouts(room.set());
        Entity actor = new Entity("cutout actor");
        actor.add(new ArcadeBodyComponent(room.actor()));
        actor.add(new SpriteComponent(ZoneShapes.rectangleOf(CutoutRoom.ACTOR_WIDTH, CutoutRoom.ACTOR_HEIGHT,
                new Color4f(0.85f, 0.85f, 0.95f, 1f)))).setOwnsRenderer(true);
        world.add(actor);
        stone = new CutoutStone(room, actor, RADII[radius]);
        stone.entity().add(new SpriteComponent(ZoneShapes.rectangleOf(CutoutStone.SIZE, CutoutStone.SIZE,
                new Color4f(0.6f, 0.9f, 1f, 1f)))).setOwnsRenderer(true);
        world.add(stone.entity());
    }

    // A tile layer of the map as an arcade grid: any tile is a cell of this kind
    private static TileMapArcadeGrid layerGrid(TileMapInstance tiles, int layer, EArcadeCell cell) {
        return new TileMapArcadeGrid(tiles, TileLayer.DEFAULT_CATEGORY_NAME, layer, TILE,
                number -> number >= 0 ? cell : EArcadeCell.EMPTY);
    }

    /** The room, its actor and its physics. */
    public CutoutRoom room() {
        return room;
    }

    /**
     * The step of the physics of the room with the keys held, before the update of the entities: the zone carried is
     * the one of the step.
     */
    public void step(boolean left, boolean right, boolean jump) {
        ArcadeWorld2D physics = room.world();
        if (physics.willStep())
            room.input(left, right, jump, CutoutRoom.STEP_HEIGHT.get());
        physics.step();
    }

    /** The actor puts the stone down where it is, or picks it up. */
    public void switchStone() {
        if (stone.isHeld())
            stone.putDown();
        else
            stone.pickUp();
    }

    /** Moves the actor caught in the wall out, or refuses the change of the zones. */
    public void switchReaction() {
        room.setReaction(room.reaction() == CutoutRoom.EEmbedReaction.MOVE_OUT
                ? CutoutRoom.EEmbedReaction.REFUSE : CutoutRoom.EEmbedReaction.MOVE_OUT);
    }

    /** The stone put down moved to this point of the world, unless the room refuses its place; nothing when held. */
    public void moveStone(Vector2f point) {
        if (stone.isHeld())
            return;
        float oldX = stone.entity().x();
        float oldY = stone.entity().y();
        room.beginChange();
        stone.moveTo(point.x - CutoutStone.SIZE * 0.5f, point.y - CutoutStone.SIZE * 0.5f);
        // The room refuses a place that closes the wall on the actor
        if (!room.accepts())
            stone.moveTo(oldX, oldY);
    }

    /** The next radius and/or the other shape of the zone, unless the room refuses them. */
    public void changeShape(boolean nextRadius, boolean otherShape) {
        if (!nextRadius && !otherShape)
            return;
        int oldRadius = radius;
        boolean oldRectangle = rectangleShape;
        if (nextRadius)
            radius = (radius + 1) % RADII.length;
        if (otherShape)
            rectangleShape = !rectangleShape;
        room.beginChange();
        shapeZone();
        if (!room.accepts()) {
            radius = oldRadius;
            rectangleShape = oldRectangle;
            shapeZone();
        }
    }

    /** The next width of the dithered edge of the cutout. */
    public void nextEdge() {
        edge = (edge + 1) % EDGES.length;
        cutout.setEdge(EDGES[edge]);
    }

    // The radius and the shape of the zone of the stone
    private void shapeZone() {
        if (rectangleShape)
            stone.cutout().setSize(2 * RADII[radius], 2 * RADII[radius]);
        else
            stone.cutout().setRadius(RADII[radius]);
    }

    public void update() {
        layers.update();
    }

    /** The slices behind the entities: the walls and the planks, the hollow wall, the bridge. */
    public void display() {
        for (int slice = 0; slice < FOREGROUND; ++slice)
            layers.display(slice);
    }

    /** The foreground, after the entities. */
    public void displayFront() {
        layers.display(FOREGROUND);
    }

    public void unload() {
        layers.unload();
        room.world().unregister();
    }
}
