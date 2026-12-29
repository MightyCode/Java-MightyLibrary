package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.resources.map.TileShape;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2i;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.TICK;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.steps;
import static org.junit.jupiter.api.Assertions.*;

// Cells that block by boxes (partial tiles): each box blocks like a cell of its kind, at the pixel
class ArcadeBoxesTest {
    private static final float FAST = 4 / TICK;

    // 10 x 6 cells of 16 pixels, a floor on the row 5 (its top at 80)
    private static ArrayArcadeGrid floor() {
        return new ArrayArcadeGrid(10, 6, 16).fill(0, 5, 10, 1, EArcadeCell.SOLID);
    }

    private static ArcadeWorld2D world(IArcadeGrid grid) {
        return new ArcadeWorld2D().setGravity(0, 1500).setGrid(grid);
    }

    @Test
    void actorOnAHalfTile() {
        // The bottom half of the cell (3, 4): its top at 72
        ArcadeWorld2D world = world(floor().setBoxes(3, 4, EArcadeCell.SOLID, 0, 8, 16, 8));
        ArcadeBody onHalf = world.createActor(50, 0, 8, 8);
        ArcadeBody beside = world.createActor(70, 0, 8, 8);
        steps(world, 60, TICK);

        assertEquals(64, onHalf.pixelY(), "on the half tile, at the pixel");
        assertTrue(onHalf.isOnGround());
        assertEquals(72, beside.pixelY(), "on the floor");
    }

    @Test
    void actorOnAQuarterTile() {
        // The bottom right quarter of the cell (3, 4): x from 56 to 63, its top at 72
        ArcadeWorld2D world = world(floor().setBoxes(3, 4, EArcadeCell.SOLID, 8, 8, 8, 8));
        ArcadeBody left = world.createActor(48, 0, 4, 4);
        ArcadeBody right = world.createActor(58, 0, 4, 4);
        ArcadeBody across = world.createActor(54, 0, 4, 4);
        steps(world, 60, TICK);

        assertEquals(76, left.pixelY(), "beside the quarter: down to the floor");
        assertEquals(68, right.pixelY(), "on the quarter");
        assertEquals(68, across.pixelY(), "half over it: on it");
    }

    @Test
    void sidesOfABox() {
        // A half tile on the floor, x from 48 to 63, y from 72 to 79
        ArcadeWorld2D world = world(floor().setBoxes(3, 4, EArcadeCell.SOLID, 0, 8, 16, 8));
        ArcadeBody fromLeft = world.createActor(16, 72, 8, 8).setVelocityX(FAST);
        ArcadeBody fromRight = world.createActor(96, 72, 8, 8).setVelocityX(-FAST);
        ArcadeBody above = world.createActor(16, 60, 8, 4).setGravityScale(0).setVelocityX(FAST);
        steps(world, 30, TICK);

        assertEquals(40, fromLeft.pixelX(), "stopped by the left side of the box");
        assertEquals(64, fromRight.pixelX(), "stopped by its right side");
        assertTrue(above.pixelX() > 64, "above the half: passes over it, " + above.pixelX());
    }

    @Test
    void thinOneWay() {
        // A one-way box of 5 pixels at the top of the cell (3, 2): its top at 32
        ArcadeWorld2D world = world(floor().setBoxes(3, 2, EArcadeCell.ONE_WAY, 0, 0, 16, 5));
        ArcadeBody falling = world.createActor(50, 0, 8, 8);
        ArcadeBody jumping = world.createActor(52, 72, 8, 8).setVelocityY(-500);
        steps(world, 8, TICK);
        assertTrue(jumping.pixelY() < 32, "crossed from below: " + jumping.pixelY());
        steps(world, 60, TICK);

        assertEquals(24, falling.pixelY(), "stood on from above");
        assertEquals(24, jumping.pixelY(), "back down on its top");
        assertTrue(falling.dropThrough());
        steps(world, 60, TICK);
        assertEquals(72, falling.pixelY(), "dropped through it");
    }

    @Test
    void cratePushedAgainstABox() {
        // A half tile at the cell (5, 4): x from 80 to 95, y from 72 to 79
        ArcadeWorld2D world = world(floor().setBoxes(5, 4, EArcadeCell.SOLID, 0, 8, 16, 8));
        ArcadeBody crate = world.createActor(56, 72, 8, 8).setPushable(true);
        ArcadeBody pusher = world.createActor(40, 72, 8, 8).setVelocityX(FAST);
        steps(world, 30, TICK);

        assertEquals(72, crate.pixelX(), "the crate against the box");
        assertEquals(64, pusher.pixelX(), "the pusher against the crate");
    }

    // ---- Tile map ----

    private static TileSet tileSet() throws ReflectiveOperationException {
        TileSet tileSet = new TileSet("set", "set.tsj");
        tileSet.setTilesNumberAxis(4, 1);
        Field size = TileSet.class.getDeclaredField("tileSize");
        size.setAccessible(true);
        ((Vector2i) size.get(tileSet)).set(16, 16);
        tileSet.setTileParameters(true, true);

        MapProperties solid = MapProperties.builder().bool("Solid", true).build();
        // Tile 0: the bottom half; tile 1: a solid ellipse at the top half; tile 2: decoration; tile 3: whole cell
        tileSet.setTile(0, solid, List.of(TileShape.box(EMapObjectShape.RECTANGLE, 0, 8, 16, 8, "half",
                MapProperties.EMPTY)));
        tileSet.setTile(1, solid, List.of(TileShape.box(EMapObjectShape.ELLIPSE, 0, 0, 16, 8, "round",
                MapProperties.EMPTY)));
        tileSet.setTile(3, solid, List.of());
        return tileSet;
    }

    private static TileLayer layer(Vector2i size, int id) {
        TileLayer layer = new TileLayer(size, new MapLayer.Attributes().id(id));
        for (int y = 0; y < size.y; ++y)
            for (int x = 0; x < size.x; ++x)
                layer.setTileType(x, y, -1);
        return layer;
    }

    // 10 x 6 tiles: a decoration layer (0) over a ground layer (1) with a floor of whole tiles on the row 5
    private static TileMapInstance map() throws ReflectiveOperationException {
        Vector2i size = new Vector2i(10, 6);
        TileLayer decoration = layer(size, 1), ground = layer(size, 2);
        for (int x = 0; x < 10; ++x)
            ground.setTileType(x, 5, 3 * 16);
        TileMap map = new TileMap("room", "room.tmj");
        map.addTileset(tileSet(), 0);
        map.setTileSize(16, 16);
        map.setLayers(size, List.of(decoration, ground));
        return new TileMapInstance(map);
    }

    private static EArcadeCell rule(MapProperties properties) {
        return properties.getBool("Solid", false) ? EArcadeCell.SOLID : EArcadeCell.EMPTY;
    }

    @Test
    void zonesOfTheTilesAreTheBoxesOfTheirCells() throws ReflectiveOperationException {
        TileMapInstance map = map();
        map.setTileType(1, 3, 4, 0);
        // Flipped vertically: the top half
        map.setTileType(1, 5, 4, 8);
        // A decoration over a half tile: the first layer whose tile is not empty for the rule gives the cell
        map.setTileType(0, 7, 4, 2 * 16);
        map.setTileType(1, 7, 4, 0);
        TileMapArcadeGrid grid = TileMapArcadeGrid.ofTileRule(map, 16, ArcadeBoxesTest::rule, 0, 1);
        assertTrue(grid.hasBoxes());
        assertEquals(1, grid.boxCount(3, 4));
        assertEquals(0, grid.boxCount(3, 5), "a tile without zones: the whole cell");
        int[] box = new int[4];
        grid.box(5, 4, 0, box);
        assertArrayEquals(new int[]{0, 0, 16, 8}, box);

        ArcadeWorld2D world = world(grid);
        ArcadeBody half = world.createActor(52, 0, 8, 8);
        ArcadeBody flipped = world.createActor(84, 0, 8, 8);
        ArcadeBody underDecoration = world.createActor(116, 0, 8, 8);
        steps(world, 60, TICK);

        assertEquals(64, half.pixelY());
        assertEquals(56, flipped.pixelY(), "on the top half of the flipped tile");
        assertEquals(64, underDecoration.pixelY());
    }

    @Test
    void zoneThatIsNotARectangleWarnedOncePerTile() throws ReflectiveOperationException {
        TileMapInstance map = map();
        map.setTileType(1, 2, 4, 16);
        map.setTileType(1, 6, 4, 16 + 4);
        TileMapArcadeGrid grid = TileMapArcadeGrid.ofTileRule(map, 16, ArcadeBoxesTest::rule, 1);

        List<LogEntry> warnings = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING)
                warnings.add(entry);
        };
        Logger.AddListener(listener);
        try {
            ArcadeWorld2D world = world(grid);
            ArcadeBody body = world.createActor(36, 0, 8, 8);
            steps(world, 60, TICK);
            assertEquals(56, body.pixelY(), "on the bounding box of the ellipse");
        } finally {
            Logger.RemoveListener(listener);
        }
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).message().contains("bounding box"), warnings.toString());
    }

    // ---- Determinism, allocations ----

    // Actors running and jumping over half tiles, quarters and thin one-ways
    private static ArcadeWorld2D course(IArcadeGrid grid, List<ArcadeBody> actors) {
        ArcadeWorld2D world = world(grid);
        for (int i = 0; i < 6; ++i)
            actors.add(world.createActor(4 + i * 24, 0, 6, 6).setVelocityX(i % 2 == 0 ? 90 : -120));
        return world;
    }

    private static ArrayArcadeGrid courseGrid() {
        return floor().setOutside(EArcadeCell.SOLID)
                .setBoxes(2, 4, EArcadeCell.SOLID, 0, 8, 16, 8)
                .setBoxes(4, 4, EArcadeCell.SOLID, 8, 8, 8, 8)
                .setBoxes(6, 3, EArcadeCell.ONE_WAY, 0, 0, 16, 5)
                .setBoxes(8, 4, EArcadeCell.SOLID, 0, 12, 4, 4, 12, 12, 4, 4);
    }

    private static void run(ArcadeWorld2D world, List<ArcadeBody> actors, int count) {
        for (int i = 0; i < count; ++i) {
            // By index: an iterator would be the allocation measured
            for (int a = 0; a < actors.size(); ++a) {
                ArcadeBody actor = actors.get(a);
                if (actor.isTouching(EArcadeSide.LEFT) || actor.isTouching(EArcadeSide.RIGHT))
                    actor.setVelocityX(-actor.velocityX());
                if (actor.isOnGround() && (i + actor.pixelX()) % 37 == 0)
                    actor.setVelocityY(-400);
            }
            world.step(TICK);
        }
    }

    @Test
    void sameStepsSamePositions() {
        List<ArcadeBody> first = new ArrayList<>(), second = new ArrayList<>();
        ArcadeWorld2D a = course(courseGrid(), first), b = course(courseGrid(), second);
        for (int i = 0; i < 300; ++i) {
            run(a, first, 1);
            run(b, second, 1);
            for (int body = 0; body < first.size(); ++body) {
                assertEquals(first.get(body).pixelX(), second.get(body).pixelX(), "step " + i);
                assertEquals(first.get(body).pixelY(), second.get(body).pixelY(), "step " + i);
            }
        }
    }

    @Test
    void stepAllocatesNothing() throws ReflectiveOperationException {
        List<ArcadeBody> actors = new ArrayList<>();
        ArcadeWorld2D world = course(courseGrid(), actors);
        run(world, actors, 300);
        Allocations.assertNoAllocationPerOperation(count -> run(world, actors, count), 240);

        TileMapInstance map = map();
        map.setTileType(1, 3, 4, 0);
        map.setTileType(1, 5, 4, 8);
        List<ArcadeBody> onMap = new ArrayList<>();
        ArcadeWorld2D mapWorld = course(TileMapArcadeGrid.ofTileRule(map, 16, ArcadeBoxesTest::rule, 0, 1)
                .setOutside(EArcadeCell.SOLID), onMap);
        run(mapWorld, onMap, 300);
        Allocations.assertNoAllocationPerOperation(count -> run(mapWorld, onMap, count), 240);
    }
}
