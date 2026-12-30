package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.EOccluderCell;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.IOccluderGrid2D;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.IArcadeGrid;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static io.github.mightycode.mightylibdemo.scenes.lighting.CutoutRoom.ACTOR_HEIGHT;
import static io.github.mightycode.mightylibdemo.scenes.lighting.CutoutRoom.ACTOR_WIDTH;
import static io.github.mightycode.mightylibdemo.scenes.lighting.CutoutRoom.FLOOR_ROW;
import static io.github.mightycode.mightylibdemo.scenes.lighting.CutoutRoom.TILE;
import static org.junit.jupiter.api.Assertions.*;

// The room of the zone cutout of Lighting2D without GL: the actor crosses the hollow wall in the circle and is stopped
// without it, walks on the bridge in the circle and falls without it, on the planks where the circle opens the hollow
// floor, walks up and down the edge of a hole; the stone picked up opens the wall in front of the actor
class CutoutRoomTest {
    private static final float TICK = 1f / 60f;
    private static final int FLOOR = FLOOR_ROW * TILE;

    private static CutoutRoom room() {
        return new CutoutRoom(CutoutRoom.LayoutGrid('#', 0, 0), CutoutRoom.LayoutGrid('P', 0, 0),
                CutoutRoom.LayoutGrid('H', 0, 0), CutoutRoom.LayoutGrid('B', 0, 0), new ArcadeWorld2D());
    }

    // The circle carried by the actor: its middle, at the pixel of the step (as Cutout2DComponent places it)
    private static void carry(CutoutZone2D zone, ArcadeBody actor) {
        zone.setPosition(actor.pixelX() + ACTOR_WIDTH / 2, actor.pixelY() + ACTOR_HEIGHT / 2);
    }

    // Runs right for this many ticks, the zone carried or not; returns the ticks spent off the ground
    private static int runRight(CutoutRoom room, CutoutZone2D carried, int ticks) {
        return runRight(room, carried, ticks, CutoutRoom.STEP_HEIGHT.defaultValue());
    }

    private static int runRight(CutoutRoom room, CutoutZone2D carried, int ticks, int stepHeight) {
        int inAir = 0;
        for (int i = 0; i < ticks; ++i) {
            room.input(false, true, false, stepHeight);
            room.world().step(TICK);
            if (carried != null)
                carry(carried, room.actor());
            if (!room.actor().isOnGround())
                ++inAir;
        }
        return inAir;
    }

    @Test
    void layoutIsTheMapOfTheScene() throws IOException {
        Path file = Path.of("..", "resources", "tiled", "cutoutRoom.tmj");
        JSONObject map = new JSONObject(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
        assertEquals(CutoutRoom.COLUMNS, map.getInt("width"));
        assertEquals(CutoutRoom.ROWS, map.getInt("height"));
        String[] names = {"Walls", "Planks", "HollowWalls", "Bridge", "Foreground"};
        char[] kinds = {'#', 'P', 'H', 'B', 'F'};
        JSONArray layers = map.getJSONArray("layers");
        int found = 0;
        for (int i = 0; i < layers.length(); ++i) {
            JSONObject layer = layers.getJSONObject(i);
            if (!"tilelayer".equals(layer.getString("type")))
                continue;
            assertEquals(names[found], layer.getString("name"), "the layers in their order");
            JSONArray data = layer.getJSONArray("data");
            for (int row = 0; row < CutoutRoom.ROWS; ++row) {
                for (int column = 0; column < CutoutRoom.COLUMNS; ++column) {
                    boolean tile = data.getInt(row * CutoutRoom.COLUMNS + column) != 0;
                    assertEquals(CutoutRoom.IsIn(kinds[found], column, row), tile,
                            names[found] + " " + column + ", " + row);
                }
            }
            ++found;
        }
        assertEquals(5, found);
    }

    // The dark room: from the hollow wall, where it is sharp, to the pit of the bridge, where it is faded
    @Test
    void theDarkRoomOfTheMap() throws IOException {
        Path file = Path.of("..", "resources", "tiled", "cutoutRoom.tmj");
        JSONArray layers = new JSONObject(new String(Files.readAllBytes(file), StandardCharsets.UTF_8))
                .getJSONArray("layers");
        JSONObject zones = layers.getJSONObject(layers.length() - 1);
        assertEquals("Zones", zones.getString("name"));
        assertEquals(1, zones.getJSONArray("objects").length());
        JSONObject dark = zones.getJSONArray("objects").getJSONObject(0);
        assertEquals("Darkness", dark.getString("type"));
        assertEquals(CutoutRoom.LAYOUT[1].lastIndexOf('H') + 1, dark.getInt("x") / TILE, "against the wall");
        assertEquals(CutoutRoom.LAYOUT[FLOOR_ROW].indexOf('B'), (dark.getInt("x") + dark.getInt("width")) / TILE);
        JSONObject fade = dark.getJSONArray("properties").getJSONObject(0);
        assertEquals("EdgeFadeRight", fade.getString("name"));
        assertEquals(1, dark.getJSONArray("properties").length(), "sharp on its other edges");
    }

    @Test
    void planksCarryWhereTheHollowFloorIsOpen() {
        // On the hollow floor, whole: the same height as in the circle, that leaves the planks alone there (a small one
        // opens a part of the cells at its edge)
        for (int radius : new int[]{0, 24, 40}) {
            CutoutRoom room = room();
            if (radius > 0)
                room.set().add(new CutoutZone2D(CutoutShapes.circle(radius)).setPosition(20 * TILE, FLOOR + 8));
            room.actor().setPosition(17 * TILE, FLOOR - ACTOR_HEIGHT);
            int inAir = runRight(room, null, 60);
            assertTrue(room.actor().pixelX() > 22 * TILE, "over the pit: " + room.actor().pixelX());
            assertEquals(0, inAir, "never off the ground, radius " + radius);
            assertEquals(FLOOR - ACTOR_HEIGHT, room.actor().pixelY());
        }

        // The planks only stop from above, the hollow floor stops from under too: a jump from the pit
        for (boolean open : new boolean[]{false, true}) {
            CutoutRoom room = room();
            if (open)
                room.set().add(new CutoutZone2D(CutoutShapes.circle(40)).setPosition(20 * TILE, FLOOR + 8));
            room.actor().setPosition(20 * TILE - 5, 17 * TILE - ACTOR_HEIGHT);
            room.world().step(TICK);
            assertTrue(room.actor().isOnGround());
            for (int i = 0; i < 90; ++i) {
                room.input(false, false, i == 0, CutoutRoom.STEP_HEIGHT.defaultValue());
                room.world().step(TICK);
            }
            assertEquals((open ? FLOOR : 17 * TILE) - ACTOR_HEIGHT, room.actor().pixelY(), "open " + open);
        }
    }

    // The stone of the scene and the actor, their entities updated after the step as in the scene
    @Test
    void theStonePickedUpOpensTheWall() {
        CutoutRoom room = room();
        EntityWorld entities = new EntityWorld("cutout");
        entities.setCutouts(room.set());
        Entity actor = new Entity("actor");
        actor.add(new ArcadeBodyComponent(room.actor()));
        entities.add(actor);
        CutoutStone stone = new CutoutStone(room, actor, 40);
        entities.add(stone.entity());
        assertEquals(1, room.world().bodies().size(), "held: its body is out of the physics");

        // Put down at the start: it stays there, the wall is closed
        stone.putDown();
        assertEquals(2, room.world().bodies().size());
        int left = stone.cutout().zone().x();
        run(room, entities, 180);
        assertFalse(stone.isHeld());
        assertEquals(left, stone.cutout().zone().x(), "where it was put down");
        assertEquals(14 * TILE - ACTOR_WIDTH, room.actor().pixelX(), "stopped by the hollow wall");

        // Picked up: the wall opens at once around the actor
        stone.pickUp();
        assertEquals(1, room.world().bodies().size());
        entities.update(TICK);
        assertEquals(room.actor().pixelX() + ACTOR_WIDTH / 2, stone.cutout().zone().x(), "in the hands of the actor");
        run(room, entities, 60);
        assertTrue(room.actor().pixelX() > 16 * TILE, "through the hole: " + room.actor().pixelX());
        assertEquals(0, room.embeds());
        assertEquals(room.actor().pixelX() + ACTOR_WIDTH / 2, stone.cutout().zone().x(), "not a tick behind");

        // Put down behind the wall, moved by the mouse
        stone.putDown();
        stone.moveTo(100, 100);
        assertEquals(103, stone.cutout().zone().x());
        entities.clear();
    }

    private static void run(CutoutRoom room, EntityWorld entities, int ticks) {
        for (int i = 0; i < ticks; ++i) {
            room.input(false, true, false, CutoutRoom.STEP_HEIGHT.defaultValue());
            room.world().step(TICK);
            entities.update(TICK);
        }
    }

    @Test
    void hollowWallCrossedInTheCircleOnly() {
        CutoutRoom blocked = room();
        runRight(blocked, null, 180);
        assertEquals(14 * TILE - ACTOR_WIDTH, blocked.actor().pixelX(), "stopped by the hollow wall");

        CutoutRoom room = room();
        CutoutZone2D circle = new CutoutZone2D(CutoutShapes.circle(40));
        room.set().add(circle);
        carry(circle, room.actor());
        int inAir = runRight(room, circle, 200);
        assertTrue(room.actor().pixelX() > 16 * TILE, "through the hole: " + room.actor().pixelX());
        assertEquals(0, inAir, "on the floor all along");
        assertEquals(FLOOR - ACTOR_HEIGHT, room.actor().pixelY());
    }

    @Test
    void bridgeOnlyInTheCircle() {
        CutoutRoom room = room();
        CutoutZone2D circle = new CutoutZone2D(CutoutShapes.circle(40));
        room.set().add(circle);
        carry(circle, room.actor());
        runRight(room, circle, 330);
        assertTrue(room.actor().pixelX() > 32 * TILE, "over the pit: " + room.actor().pixelX());
        assertEquals(FLOOR - ACTOR_HEIGHT, room.actor().pixelY(), "on the bridge");

        // The circle left behind the hollow wall: the bridge is gone
        CutoutRoom dropped = room();
        CutoutZone2D left = new CutoutZone2D(CutoutShapes.circle(40));
        dropped.set().add(left);
        dropped.actor().setPosition(20 * TILE, FLOOR - ACTOR_HEIGHT);
        left.setPosition(100, 100);
        runRight(dropped, null, 150);
        assertEquals(17 * TILE - ACTOR_HEIGHT, dropped.actor().pixelY(), "fell into the pit");
    }

    @Test
    void edgeOfTheHoleWalkedUpAndDown() {
        // A circle of 60 at (240, 160): the hollow wall stays 6 pixels high at its faces, 4 in its middle
        CutoutZone2D hole = new CutoutZone2D(CutoutShapes.circle(60)).setPosition(240, 160);

        CutoutRoom room = room();
        room.set().add(hole);
        int inAir = runRight(room, null, 150);
        assertTrue(room.actor().pixelX() > 17 * TILE, "up the edge, along it and down: " + room.actor().pixelX());
        assertEquals(0, inAir, "never off the ground");

        CutoutRoom flat = room();
        flat.set().add(new CutoutZone2D(CutoutShapes.circle(60)).setPosition(240, 160));
        runRight(flat, null, 150, 0);
        assertEquals(14 * TILE - ACTOR_WIDTH, flat.actor().pixelX(), "no step height: the edge blocks");
    }

    // The actor in the hollow wall (columns 14 and 15: x 224 to 255), 2 pixels from its left face, in a circle
    private static CutoutZone2D inTheWall(CutoutRoom room) {
        room.actor().setPosition(14 * TILE + 2, FLOOR - ACTOR_HEIGHT);
        CutoutZone2D circle = new CutoutZone2D(CutoutShapes.circle(40));
        room.set().add(circle);
        carry(circle, room.actor());
        room.world().step(TICK);
        assertFalse(room.actor().isEmbedded());
        return circle;
    }

    @Test
    void actorCaughtWhenTheStoneLeavesMovedOutToTheNearestPlace() {
        CutoutRoom room = room();
        CutoutZone2D circle = inTheWall(room);
        circle.setPosition(100, 100);
        assertTrue(room.accepts(), "the actor is moved out: any change is accepted");
        room.world().step(TICK);
        assertEquals(1, room.embeds());
        // Left of the wall: 12 pixels away, the right face is 30
        assertEquals(14 * TILE - ACTOR_WIDTH, room.actor().pixelX());
        assertEquals(FLOOR - ACTOR_HEIGHT, room.actor().pixelY());

        room.world().step(TICK);
        assertFalse(room.actor().isEmbedded(), "free at the next step");
        assertEquals(1, room.embeds());
    }

    @Test
    void radiusShrunkOnTheActor() {
        CutoutRoom room = room();
        CutoutZone2D circle = inTheWall(room);
        circle.setShape(CutoutShapes.circle(4));
        room.world().step(TICK);
        assertEquals(1, room.embeds());
        assertTrue(room.world().fits(room.actor()), "moved out by the listener");
    }

    @Test
    void bridgeArrivingOnTheActorInAJump() {
        // In the air at the height of the bridge (row 14: y 224 to 239), over the pit, no zone yet
        CutoutRoom room = room();
        room.actor().setPosition(28 * TILE, FLOOR + 4);
        room.world().step(TICK);
        assertFalse(room.actor().isEmbedded());

        CutoutZone2D circle = new CutoutZone2D(CutoutShapes.circle(40));
        room.set().add(circle);
        carry(circle, room.actor());
        room.world().step(TICK);
        assertEquals(1, room.embeds());
        assertTrue(room.world().fits(room.actor()));
        assertEquals(FLOOR + TILE, room.actor().pixelY(), "under the bridge: nearer than over it");
    }

    @Test
    void refusedChangeLeavesTheZoneAndNoEvent() {
        CutoutRoom room = room().setReaction(CutoutRoom.EEmbedReaction.REFUSE);
        CutoutZone2D circle = inTheWall(room);
        int x = circle.x();
        int y = circle.y();
        room.beginChange();
        circle.setPosition(100, 100);
        assertFalse(room.accepts(), "the wall would close on the actor");
        circle.setPosition(x, y);
        assertTrue(room.accepts());

        room.beginChange();
        circle.setShape(CutoutShapes.circle(4));
        assertFalse(room.accepts());
        circle.setShape(CutoutShapes.circle(40));
        room.world().step(TICK);
        assertEquals(0, room.embeds());
        assertFalse(room.actor().isEmbedded());
    }

    @Test
    void refuseOnlyWhatTheChangeCatches() {
        // The actor placed in the real wall (column 0) by the game: caught before any change of the stone
        CutoutRoom room = room().setReaction(CutoutRoom.EEmbedReaction.REFUSE);
        CutoutZone2D circle = new CutoutZone2D(CutoutShapes.circle(40)).setPosition(100, 100);
        room.set().add(circle);
        room.actor().setPosition(2, FLOOR - ACTOR_HEIGHT);
        assertFalse(room.world().fits(room.actor()));
        room.beginChange();
        circle.setPosition(120, 100);
        assertTrue(room.accepts(), "the change catches no actor that was free");
    }

    @Test
    void backToTheStartWhenNothingIsFreeNearby() {
        // The real walls everywhere but the start tile: nothing free within two tiles of a place far from it
        ArrayArcadeGrid walls = CutoutRoom.LayoutGrid('#', 0, 0).fill(0, 0, CutoutRoom.COLUMNS, CutoutRoom.ROWS,
                EArcadeCell.SOLID).set(4, FLOOR_ROW - 1, EArcadeCell.EMPTY);
        CutoutRoom room = new CutoutRoom(walls, CutoutRoom.LayoutGrid('P', 0, 0), CutoutRoom.LayoutGrid('H', 0, 0),
                CutoutRoom.LayoutGrid('B', 0, 0), new ArcadeWorld2D());
        room.actor().setPosition(20 * TILE, 5 * TILE);
        room.world().step(TICK);
        assertEquals(1, room.embeds());
        assertEquals(4 * TILE, room.actor().pixelX());
        assertEquals(FLOOR - ACTOR_HEIGHT, room.actor().pixelY());
        room.world().step(TICK);
        assertFalse(room.actor().isEmbedded(), "free at the start");
    }

    @Test
    void shadowsStopTheLightByThePixelsThatStopTheActor() {
        CutoutRoom room = room();
        IOccluderGrid2D[] shadows = room.shadowGrids();
        IArcadeGrid[] collisions = {room.hollowGrid(), room.bridgeGrid()};
        String[] names = {"hollow wall", "bridge"};
        CutoutZone2D circle = new CutoutZone2D(CutoutShapes.circle(40));
        CutoutZone2D square = new CutoutZone2D(CutoutShapes.rectangle(50, 30));
        // Without zone, then a circle across the hollow wall and a rectangle across the bridge, at odd pixels
        int[][] places = {null, {14 * TILE + 7, 9 * TILE + 3}, {28 * TILE + 5, FLOOR + 3}};
        for (int i = 0; i < places.length; ++i) {
            if (places[i] != null) {
                CutoutZone2D zone = i == 1 ? circle : square;
                room.set().add(zone);
                zone.setPosition(places[i][0], places[i][1]);
            }
            for (int layer = 0; layer < shadows.length; ++layer) {
                for (int row = 0; row < CutoutRoom.ROWS; ++row) {
                    for (int column = 0; column < CutoutRoom.COLUMNS; ++column) {
                        assertArrayEquals(stopped(collisions[layer], column, row),
                                stopped(shadows[layer], column, row),
                                names[layer] + ", place " + i + ", cell " + column + ", " + row);
                    }
                }
            }
        }
        boolean[] bridge = stopped(shadows[1], 29, FLOOR_ROW);
        assertTrue(bridge[0] || bridge[TILE * TILE - 1], "the bridge stops the light in the rectangle");
    }

    // The pixels of a cell that block the actor, row by row
    private static boolean[] stopped(IArcadeGrid grid, int column, int row) {
        boolean[] pixels = new boolean[TILE * TILE];
        if (grid.cell(column, row) == EArcadeCell.EMPTY)
            return pixels;
        int count = grid.boxCount(column, row);
        if (count == 0)
            Arrays.fill(pixels, true);
        int[] box = new int[4];
        for (int i = 0; i < count; ++i) {
            grid.box(column, row, i, box);
            fill(pixels, box);
        }
        return pixels;
    }

    // The pixels of a cell that stop the light, row by row
    private static boolean[] stopped(IOccluderGrid2D grid, int column, int row) {
        boolean[] pixels = new boolean[TILE * TILE];
        EOccluderCell cell = grid.cell(column, row);
        if (cell == EOccluderCell.OPAQUE)
            Arrays.fill(pixels, true);
        if (cell != EOccluderCell.BOXES)
            return pixels;
        int[] box = new int[4];
        for (int i = 0; i < grid.boxCount(column, row); ++i) {
            grid.box(column, row, i, box);
            fill(pixels, box);
        }
        return pixels;
    }

    private static void fill(boolean[] pixels, int[] box) {
        for (int y = box[1]; y < box[1] + box[3]; ++y) {
            for (int x = box[0]; x < box[0] + box[2]; ++x)
                pixels[y * TILE + x] = true;
        }
    }
}
