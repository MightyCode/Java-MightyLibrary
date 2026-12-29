package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Cutout2DComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.graphics.game.SlicedTileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.Cutout2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.IOccluderGrid2D;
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
 * foreground in front of the actor, drawn only, erased around the zones with a dithered edge. The zone is carried by
 * the actor, or dropped as a stone.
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
    private final Cutout2DComponent carried;
    private final Cutout2DComponent dropped;
    private final Entity stone;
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
        TileMapInstance tiles = new TileMapInstance(map);
        TileMapArcadeGrid walls = layerGrid(tiles, 0).setOrigin(x, y);
        TileMapArcadeGrid hollow = layerGrid(tiles, 1).setOrigin(x, y);
        TileMapArcadeGrid bridge = layerGrid(tiles, 2).setOrigin(x, y);
        ArcadeWorld2D physics = new ArcadeWorld2D("cutout").setPixelsPerUnit(1);
        room = new CutoutRoom(walls, hollow, bridge, physics);
        this.cutout = cutout.setSet(room.set()).setEdge(EDGES[edge]);

        // One slice per layer (object layers between them): the hollow wall outside the zones, the bridge inside, the
        // foreground outside (drawn after the entities)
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

        // The zone carried by the actor, at the pixels of its body; the stone carries it once dropped
        world.setCutouts(room.set());
        Entity actor = new Entity("cutout actor");
        actor.add(new ArcadeBodyComponent(room.actor()));
        actor.add(new SpriteComponent(ZoneShapes.rectangleOf(CutoutRoom.ACTOR_WIDTH, CutoutRoom.ACTOR_HEIGHT,
                new Color4f(0.85f, 0.85f, 0.95f, 1f)))).setOwnsRenderer(true);
        carried = actor.add(new Cutout2DComponent(RADII[radius]));
        stone = new Entity("stone").setSize(6, 6);
        stone.setPosition(x + 6 * TILE, y + 10 * TILE);
        stone.add(new SpriteComponent(ZoneShapes.rectangleOf(6, 6, new Color4f(0.6f, 0.9f, 1f, 1f))))
                .setOwnsRenderer(true);
        dropped = stone.add(new Cutout2DComponent(RADII[radius]).setEnabled(false));
        world.add(actor);
        world.add(stone);
    }

    // A tile layer of the map as an arcade grid: any tile is solid
    private static TileMapArcadeGrid layerGrid(TileMapInstance tiles, int layer) {
        return new TileMapArcadeGrid(tiles, TileLayer.DEFAULT_CATEGORY_NAME, layer, TILE,
                number -> number >= 0 ? EArcadeCell.SOLID : EArcadeCell.EMPTY);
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

    /** Drops the stone at the actor, or takes it back. */
    public void switchStone() {
        boolean drop = carried.isEnabled();
        carried.setEnabled(!drop);
        dropped.setEnabled(drop);
        if (drop)
            stone.setPosition(room.actor().x() + 2, room.actor().y() + 4);
    }

    /** Moves the actor caught in the wall out, or refuses the change of the zones. */
    public void switchReaction() {
        room.setReaction(room.reaction() == CutoutRoom.EEmbedReaction.MOVE_OUT
                ? CutoutRoom.EEmbedReaction.REFUSE : CutoutRoom.EEmbedReaction.MOVE_OUT);
    }

    /** The stone dropped moved to this point of the world, unless the room refuses its place; nothing when carried. */
    public void moveStone(Vector2f point) {
        if (!dropped.isEnabled())
            return;
        float oldX = stone.x();
        float oldY = stone.y();
        room.beginChange();
        stone.setPosition(point.x - 3, point.y - 3);
        // The zone at the stone now: the room refuses a place that closes the wall on the actor
        dropped.place();
        if (!room.accepts()) {
            stone.setPosition(oldX, oldY);
            dropped.place();
        }
    }

    /** The next radius and/or the other shape of the zones, unless the room refuses them. */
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
        shapeZones();
        if (!room.accepts()) {
            radius = oldRadius;
            rectangleShape = oldRectangle;
            shapeZones();
        }
    }

    /** The next width of the dithered edge of the cutout. */
    public void nextEdge() {
        edge = (edge + 1) % EDGES.length;
        cutout.setEdge(EDGES[edge]);
    }

    // The radius and the shape of the zones of the cutout, carried and dropped
    private void shapeZones() {
        for (Cutout2DComponent zone : new Cutout2DComponent[]{carried, dropped}) {
            if (rectangleShape)
                zone.setSize(2 * RADII[radius], 2 * RADII[radius]);
            else
                zone.setRadius(RADII[radius]);
        }
    }

    public void update() {
        layers.update();
    }

    /** The slices behind the entities: the walls, the hollow wall, the bridge. */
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
