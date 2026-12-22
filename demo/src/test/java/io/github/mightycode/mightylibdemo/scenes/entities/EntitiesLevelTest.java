package io.github.mightycode.mightylibdemo.scenes.entities;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityId;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapSlice;
import io.github.mightycode.mightylib.test.Allocations;
import io.github.mightycode.mightylib.test.MightyEngineTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.scenes.entities.DemoEntities.Box;
import io.github.mightycode.mightylibdemo.scenes.entities.DemoEntities.Player;
import io.github.mightycode.mightylibdemo.scenes.entities.DemoEntities.Walker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The acceptance of the core of the entities: the three rooms of the scene made with Tiled (the files of the demo)
// played without GL, by commands: a lever opens a door, a box on a plate opens a gate (the bus of signals), a box
// carried above the head, the exit and the way back (a door kept, a walker made again, a gem not made again), the room C
// (crates of a template on half tiles and quarters, its object layer between two slices), the states written in the
// data of the player and found again by a new level, the key that makes a room new again
@MightyEngineTest(config = DemoTestConfig.class)
class EntitiesLevelTest {
    private static final float TICK = 1f / 60f;
    private static final String A = "entitiesRoomA", B = "entitiesRoomB", C = "entitiesRoomC";

    private final List<EntitiesLevel> levels = new ArrayList<>();
    private final EntitiesInput input = new EntitiesInput();

    @BeforeEach
    void loadTheRooms(TestEngine engine) {
        // The rooms are held one by one in the scene (MapWorldPreloader): here all three, as a test owner
        engine.run(() -> {
            engine.resources().loadBatch("entities");
            for (String room : new String[]{"entitiesRoomA", "entitiesRoomB", "entitiesRoomC"})
                engine.resources().reference(TileMap.class, room, "entities-test");
        });
        engine.loadUntilDone();
    }

    private EntitiesLevel level(TestEngine engine) {
        EntitiesLevel level = new EntitiesLevel("entities-test", TICK,
                name -> engine.resources().getResource(TileMap.class, name), engine.engine().playerData());
        levels.add(level);
        return level;
    }

    private void closeLevels(TestEngine engine) {
        engine.run(() -> {
            for (EntitiesLevel level : levels)
                level.unload();
        });
    }

    private void tick(EntitiesLevel level, int count) {
        for (int i = 0; i < count; ++i)
            level.tick(input);
    }

    private void tickUntil(EntitiesLevel level, BooleanSupplier condition, String what) {
        for (int i = 0; i < 600; ++i) {
            if (condition.getAsBoolean())
                return;
            level.tick(input);
        }
        throw new AssertionError("Not reached: " + what);
    }

    // Holds a direction until the left side of the player passes x
    private void walkRight(EntitiesLevel level, float x) {
        input.clear().setRight(true);
        tickUntil(level, () -> level.player().x() >= x, "x >= " + x);
        input.clear();
        tick(level, 1);
    }

    private void walkLeft(EntitiesLevel level, float x) {
        input.clear().setLeft(true);
        tickUntil(level, () -> level.player().x() <= x, "x <= " + x);
        input.clear();
        tick(level, 1);
    }

    // Walks to the exit of the room, until the next room is the one given
    private void leaveBy(EntitiesLevel level, boolean right, String room) {
        input.clear().setRight(right).setLeft(!right);
        tickUntil(level, () -> room.equals(level.room()), "the room " + room);
        input.clear();
    }

    private void interact(EntitiesLevel level) {
        input.clear().setInteract(true);
        tick(level, 1);
        input.clear();
        tick(level, 2);
    }

    private static void standAt(EntitiesLevel level, float footX, float footY) {
        ((Player) level.player()).placeAt(footX, footY);
    }

    private static boolean blocks(Entity door) {
        return door.component(ArcadeBodyComponent.class).body().isInWorld();
    }

    @Test
    void aLeverOpensItsDoorAndTheRoomRemembersIt(TestEngine engine) {
        engine.run(() -> {
            EntitiesLevel level = level(engine);
            assertEquals(A, level.room());
            Entity door = level.world().find(new EntityId(A, 5));
            Entity lever = level.world().find(new EntityId(A, 4));
            assertNotNull(door);
            assertTrue(blocks(door), "closed: a solid for the actors");
            assertSame(door, lever.link("target"), "the link of the map");

            // The player starts at the point Start on the floor, walks to the lever
            assertEquals(1.625f, level.player().x(), 1e-4);
            assertEquals(15f, level.player().y() + level.player().height(), 1e-3);
            walkRight(level, 9.5f);
            interact(level);

            assertTrue(lever.state().getBool("on", false));
            assertTrue(door.state().getBool("open", false), "the door took the signal of the lever");
            assertFalse(blocks(door), "open: no more body");
            interact(level);
            assertTrue(blocks(door), "pulled again: closed");
            interact(level);
            assertFalse(blocks(door));
        });
        closeLevels(engine);
    }

    @Test
    void aBoxCarriedOnThePlateOpensTheGateByTheBus(TestEngine engine) {
        engine.run(() -> {
            EntitiesLevel level = level(engine);
            // The walker patrols between the door and the gate: not in this test
            level.world().find("walker").removeFromWorld();
            tick(level, 1);
            Entity gate = level.world().find("gate");
            Entity plate = level.world().find("plate");
            Entity box = level.world().find("box");
            assertTrue(blocks(gate));
            assertEquals(1, level.world().signals().subscriberCount("gate"));

            // The lever opens the door in the way, then the box is picked up
            standAt(level, 9.8f, 15);
            tick(level, 2);
            interact(level);
            standAt(level, 5.5f, 15);
            tick(level, 2);
            interact(level);
            assertSame(level.player(), box.carrier(), "carried by the player");
            assertSame(box, level.carried());
            walkRight(level, 24f);
            assertEquals(level.player().x() + (level.player().width() - box.width()) / 2, box.x(), 1e-4,
                    "above the head, at each tick");
            assertEquals(level.player().y() - box.height(), box.y(), 1e-4);

            // On the plate, the player itself presses it
            walkRight(level, 26.2f);
            assertFalse(blocks(gate), "the plate published true");

            // The box dropped on the plate keeps it down when the player leaves it
            interact(level);
            assertNull(box.carrier());
            assertNull(level.carried());
            tickUntil(level, () -> Math.abs(box.y() + box.height() - 15f) < 1e-3, "the box on the floor");
            walkLeft(level, 24f);
            assertFalse(blocks(gate), "pressed by the box alone");

            // The box taken again: the gate closes when the player leaves the plate
            walkRight(level, 26.3f);
            interact(level);
            assertSame(box, level.carried());
            walkLeft(level, 24f);
            assertTrue(blocks(gate), "the plate is free");
        });
        closeLevels(engine);
    }

    @Test
    void aBoxCarriedWhenTheRoomIsMadeAgainLeavesNoBody(TestEngine engine) {
        engine.run(() -> {
            EntitiesLevel level = level(engine);
            tick(level, 1);
            Entity box = level.world().find("box");
            standAt(level, 5.5f, 15);
            tick(level, 2);
            interact(level);
            assertSame(box, level.carried());

            // R makes the room again: the box carried leaves with its group, its body with it
            level.resetRoom();
            tick(level, 1);
            assertFalse(box.component(ArcadeBodyComponent.class).body().isInWorld(), "no body without entity");
            assertNull(level.carried());
            long boxes = level.physics().bodies().stream().filter(body -> "box".equals(body.name())).count();
            assertEquals(1, boxes, "the box of the new room only");
        });
        closeLevels(engine);
    }

    @Test
    void theExitLeadsToTheNextRoomAndBack(TestEngine engine) {
        engine.run(() -> {
            EntitiesLevel level = level(engine);
            Entity door = level.world().find("door");
            Entity lever = level.world().find("lever");
            assertTrue(blocks(door));
            standAt(level, 9.8f, 15);
            tick(level, 2);
            interact(level);
            assertFalse(blocks(door));

            // To the exit (the player is put past the walker)
            standAt(level, 36.5f, 15);
            leaveBy(level, true, B);
            tick(level, 2);
            assertEquals(B, level.room());
            assertNull(level.world().find(new EntityId(A, 5)), "the room left is out of the world");
            assertNotNull(level.world().find(new EntityId(B, 4)), "a walker");
            assertEquals(4f - 0.375f, level.player().x(), 1e-3, "at the point Entry");
            Walker walker = (Walker) level.world().find(new EntityId(B, 4));

            // The gems of the room B: taken, then not made again
            assertEquals(0, level.gems());
            assertNotNull(level.world().find(new EntityId(B, 5)));
            standAt(level, 18.5f, 15);
            tick(level, 2);
            assertEquals(1, level.gems());
            assertNull(level.world().find(new EntityId(B, 5)));
            assertTrue(level.states().isRemovedForGood(new EntityId(B, 5)));

            // Back to A: the door and the lever as they were left
            standAt(level, 4f, 15);
            leaveBy(level, false, A);
            tick(level, 2);
            assertEquals(A, level.room());
            Entity door2 = level.world().find(new EntityId(A, 5));
            assertNotNull(door2);
            assertNotSame(door, door2, "made again from the map");
            assertFalse(blocks(door2), "the door kept open");
            assertTrue(level.world().find(new EntityId(A, 4)).state().getBool("on", false));
            assertNotSame(lever, level.world().find(new EntityId(A, 4)));
            assertEquals(35f - 0.375f, level.player().x(), 1e-3, "at the point Back");
            assertNotNull(level.world().find(new EntityId(A, 10)), "the gem of A is still there");

            // Again in B: the walker is made again, the gem taken is not
            standAt(level, 36.5f, 15);
            leaveBy(level, true, B);
            tick(level, 2);
            assertEquals(B, level.room());
            Walker again = (Walker) level.world().find(new EntityId(B, 4));
            assertNotSame(walker, again, "the walker comes back at each entry");
            assertEquals(14f, again.x(), 0.5f);
            assertNull(level.world().find(new EntityId(B, 5)), "a gem taken is not made again");
            assertNotNull(level.world().find(new EntityId(B, 6)), "the other gem was not taken");
            assertEquals(1, level.gems());
        });
        closeLevels(engine);
    }

    // The bottom of an entity, in units
    private static float bottom(Entity entity) {
        return entity.y() + entity.height();
    }

    @Test
    void theRoomBLeadsToTheRoomCAndBack(TestEngine engine) {
        engine.run(() -> {
            EntitiesLevel level = level(engine);
            standAt(level, 36.5f, 15);
            leaveBy(level, true, B);
            tick(level, 2);

            // The exit at the right of B, past the walker
            standAt(level, 20.5f, 15);
            leaveBy(level, true, C);
            tick(level, 2);
            assertEquals(C, level.room());
            assertNull(level.world().find(new EntityId(B, 4)), "the room left is out of the world");
            assertEquals(7.5f - 0.375f, level.player().x(), 1e-3, "at the point Entry");

            // The exit at the left of C, back to B at the point Back
            standAt(level, 2.5f, 16);
            leaveBy(level, false, B);
            tick(level, 2);
            assertEquals(B, level.room());
            assertEquals(20f - 0.375f, level.player().x(), 1e-3, "at the point Back");
        });
        closeLevels(engine);
    }

    // The scene plays the change through a fade: the level waits for it, a change asked meanwhile is dropped
    @Test
    void aTransitionPlaysTheChangeOfRoom(TestEngine engine) {
        engine.run(() -> {
            EntitiesLevel level = level(engine);
            List<String> asked = new ArrayList<>();
            List<Runnable> enters = new ArrayList<>();
            level.setTransition((room, enter) -> {
                asked.add(room);
                enters.add(enter);
            });

            level.requestRoom(C, "Entry");
            tick(level, 1);
            assertEquals(A, level.room(), "not before the transition enters it");
            assertTrue(level.isChangingRoom());
            level.requestRoom(B, "Entry");
            tick(level, 1);
            assertEquals(List.of(C), asked, "asked once while it plays");

            enters.get(0).run();
            assertEquals(C, level.room());
            assertFalse(level.isChangingRoom());
        });
        closeLevels(engine);
    }

    @Test
    void theCratesOfTheRoomCRestOnPartialTilesAndAreCarried(TestEngine engine) {
        engine.run(() -> {
            EntitiesLevel level = level(engine);
            level.requestRoom(C, "Entry");
            tick(level, 1);
            assertEquals(C, level.room());
            // The template crate.tj (class Box): ids 1 to 10, the boxes of the game
            for (int id = 1; id <= 10; ++id)
                assertTrue(level.world().find(new EntityId(C, id)) instanceof Box, "crate " + id);
            tick(level, 120);

            assertEquals(15.5f, bottom(level.world().find(new EntityId(C, 1))), 1e-3, "on a half tile");
            assertEquals(15.5f, bottom(level.world().find(new EntityId(C, 3))), 1e-3, "on a quarter");
            assertEquals(14.5f, bottom(level.world().find(new EntityId(C, 5))), 1e-3, "on a half tile of a step");
            assertEquals(11f, bottom(level.world().find(new EntityId(C, 6))), 1e-3, "on a one-way plank");
            assertEquals(8f, bottom(level.world().find(new EntityId(C, 8))), 1e-3, "on a half tile flipped up");
            Entity flipped = level.world().find(new EntityId(C, 10));
            assertEquals(15.5f, bottom(flipped), 1e-3, "on a quarter flipped left");

            standAt(level, 25.4f, 16);
            tick(level, 2);
            interact(level);
            assertSame(flipped, level.carried(), "a crate of the template is carried");
        });
        closeLevels(engine);
    }

    @Test
    void theObjectsOfTheRoomCAreBetweenTwoSlices(TestEngine engine) {
        engine.run(() -> {
            EntitiesLevel level = level(engine);
            level.requestRoom(C, "Entry");
            tick(level, 1);
            TileMap map = level.map();
            assertEquals(2, map.slices().size(), "Background and Ground, then Front");
            int objects = level.world().find(new EntityId(C, 1)).layer();
            assertTrue(map.slices().get(0).lastLayerIndex() < objects, "over the ground");
            assertTrue(objects < map.slices().get(1).firstLayerIndex(), "under the grass in front");
            assertEquals(objects, level.player().layer(), "the player with the entities of the room");

            level.requestRoom(A, "Start");
            tick(level, 1);
            assertEquals(level.world().find("lever").layer(), level.player().layer(), "and in another room");
        });
        closeLevels(engine);
    }

    @Test
    void theRoomsAAndBHaveABackgroundInParallax(TestEngine engine) {
        engine.run(() -> {
            for (String room : new String[]{A, B}) {
                TileMap map = engine.resources().getResource(TileMap.class, room);
                List<TileMapSlice> slices = map.slices();
                assertEquals(4, slices.size(), "Sky, Hills, Ground, then Front after the objects");
                assertEquals("entitiesSky", slices.get(0).imageLayer().image().getDataName());
                assertTrue(slices.get(0).imageLayer().repeatsX());
                assertEquals(0.25f, slices.get(0).parallaxX());
                assertEquals(0.5f, slices.get(1).parallaxX());
                assertFalse(slices.get(2).usesDrawingAttributes(), "the ground, on the grid of its collisions");
                assertEquals(3, FrontCover.sliceOf(map, FrontCover.coverOf(map)));
            }
            assertNull(FrontCover.coverOf(engine.resources().getResource(TileMap.class, C)), "its grass stays");
        });
    }

    @Test
    void theWallInFrontCoversThePlayerBehindIt(TestEngine engine) {
        engine.run(() -> {
            EntitiesLevel level = level(engine);
            tick(level, 1);
            TileMap map = level.map();
            TileLayer wall = FrontCover.coverOf(map);
            standAt(level, 10, 15);
            assertFalse(FrontCover.isBehind(map, wall, level.player()), "before it");
            standAt(level, 15, 15);
            assertTrue(FrontCover.isBehind(map, wall, level.player()), "behind it");
            standAt(level, 15, 12);
            assertFalse(FrontCover.isBehind(map, wall, level.player()), "on the planks over it");
        });
        closeLevels(engine);
    }

    @Test
    void aWalkerSendsThePlayerBackToTheStart(TestEngine engine) {
        engine.run(() -> {
            EntitiesLevel level = level(engine);
            // The player is put on the walker: back at the point Start
            Entity walker = level.world().find("walker");
            standAt(level, walker.centerX(), 15);
            tick(level, 1);
            assertEquals(1.625f, level.player().x(), 1e-3);
        });
        closeLevels(engine);
    }

    @Test
    void theStatesAreWrittenFoundAgainAndForgottenByTheKey(TestEngine engine) {
        PlayerData data = engine.engine().playerData();
        engine.run(() -> {
            EntitiesLevel level = level(engine);
            standAt(level, 9.8f, 15);
            tick(level, 2);
            interact(level);
            standAt(level, 36.5f, 15);
            leaveBy(level, true, B);
            tick(level, 2);
            standAt(level, 10.5f, 12);
            tick(level, 3);
            assertEquals(1, level.gems());
            level.save();
            level.unload();
        });
        assertTrue(engine.supply(() -> data.exists(EntitiesLevel.SAVE_PATH)));

        engine.run(() -> {
            // A new level reads them: the lever and the door of A, the gem of B
            EntitiesLevel level = level(engine);
            assertEquals(A, level.room());
            assertEquals(1, level.gems());
            Entity door = level.world().find("door");
            assertFalse(blocks(door), "open as it was left");
            standAt(level, 36.5f, 15);
            leaveBy(level, true, B);
            tick(level, 2);
            assertEquals(B, level.room());
            assertNull(level.world().find(new EntityId(B, 6)), "the gem taken stays taken");
            assertNotNull(level.world().find(new EntityId(B, 5)));

            // The key makes the room new again: what it remembered is forgotten
            level.resetRoom();
            assertNotNull(level.world().find(new EntityId(B, 6)), "the gem is back");
            standAt(level, 4f, 15);
            leaveBy(level, false, A);
            tick(level, 2);
            assertEquals(A, level.room());
            level.resetRoom();
            assertTrue(blocks(level.world().find("door")), "the door closed again");
            assertFalse(level.world().find("lever").state().getBool("on", false));
            level.unload();
        });
    }

    @Test
    void aTickAllocatesNothing(TestEngine engine) {
        engine.run(() -> {
            EntitiesLevel level = level(engine);
            // The player runs back and forth on the floor among the entities of the room
            Allocations.assertNoAllocationPerOperation(count -> {
                for (int i = 0; i < count; ++i) {
                    input.clear().setRight((i / 120) % 2 == 0).setLeft((i / 120) % 2 == 1);
                    level.tick(input);
                }
            }, 2400);
            input.clear();
            assertTrue(level.world().size() > 8);
        });
        closeLevels(engine);
    }

    @Test
    void theBoxesAreTheOnlyBodiesThePlayerPushes(TestEngine engine) {
        engine.run(() -> {
            EntitiesLevel level = level(engine);
            level.world().find("walker").removeFromWorld();
            Entity box = level.world().find("box");
            standAt(level, 4f, 15);
            tick(level, 2);
            walkRight(level, 6.5f);
            assertTrue(box.x() > 6f, "pushed by the player");
            assertTrue(level.world().all(Box.class, new ArrayList<>()).contains(box));
        });
        closeLevels(engine);
    }
}
