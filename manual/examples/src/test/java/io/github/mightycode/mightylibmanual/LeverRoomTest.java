package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityId;
import io.github.mightycode.mightylib.entities.EntityStates;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.RouteComponent;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of the page about entities: the lever and the door of a room of Tiled, without window; the lever sends
// its signal along the link of the map, the signal arrives at the update, the door keeps what it is told in the
// states of the world, a room made again finds it
class LeverRoomTest {
    private static TileMap map(TestEngine engine) {
        TileMap map = engine.resources().getResource(TileMap.class, "lever");
        assertNotNull(map);
        engine.loadUntilDone();
        return map;
    }

    @Test
    void theSawFollowsTheRouteOfItsObject() {
        try (TestEngine engine = MightyTest.headless(LeverRoom.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            TileMap map = engine.supply(() -> map(engine));
            engine.run(() -> {
                EntityWorld world = LeverRoom.enter(map);
                Entity saw = world.find("saw");
                RouteComponent route = saw.component(RouteComponent.class);
                assertNotNull(route);
                assertEquals(4, route.follower().speed(), 1e-6, "RouteSpeed of the object over the code");
                assertEquals(0.5f, saw.centerX(), 1e-4, "its center on the first point");
                for (int tick = 0; tick < 30; ++tick)
                    world.update(1f / 60f);
                assertEquals(2.5f, saw.centerX(), 1e-3, "4 units per second");
                world.unregister();
            });
        }
    }

    @Test
    void theLeverOpensTheDoorAndTheWorldRemembersIt() {
        try (TestEngine engine = MightyTest.headless(LeverRoom.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            TileMap map = engine.supply(() -> map(engine));
            engine.run(() -> {
                EntityWorld world = LeverRoom.enter(map);
                LeverRoom.Lever lever = (LeverRoom.Lever) world.find(new EntityId("lever", 1));
                LeverRoom.Door door = (LeverRoom.Door) world.find("door");
                assertNotNull(lever);
                assertSame(door, lever.link("target"));
                assertEquals(4f, door.x(), "the map in units, 16 pixels per unit");

                LeverRoom.pull(world, 1f / 60f);
                assertTrue(lever.isOn());
                assertTrue(door.isOpen());

                // The world remembers it; a room made again finds the door open
                EntityStates states = world.states();
                assertTrue(states.of(door.id()).getBool("open", false));
                world.removeGroup(door.group());
                world.spawnMap(world.instance(map), 0, 0);
                world.update(0);
                assertTrue(((LeverRoom.Door) world.find("door")).isOpen());

                LeverRoom.pull(world, 1f / 60f);
                assertFalse(((LeverRoom.Door) world.find("door")).isOpen());
                world.unregister();
            });
        }
    }

    @Test
    void theRoomIsFoundAgainInTheSaveOfThePlayer() throws Exception {
        try (TestEngine engine = MightyTest.headless(LeverRoom.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            TileMap map = engine.supply(() -> map(engine));
            GameSaves saves = engine.engine().saves();
            GameSave created = LeverRoom.play(saves, "slot1");
            engine.run(() -> {
                EntityWorld world = LeverRoom.enter(map, created);
                LeverRoom.pull(world, 1f / 60f);
                world.unregister();
            });
            LeverRoom.write(saves).get();

            GameSave read = LeverRoom.play(saves, "slot1");
            assertNotSame(created, read);
            assertEquals(1, read.section("lever").values().getInt("visits", 0));
            assertTrue(read.states().of(new EntityId("lever", 2)).getBool("open", false));

            // A later version of the game wrote the slot: kept
            engine.engine().playerData().write("saves/slot1.json", "{\"format\": 999}").get();
            assertNull(LeverRoom.play(saves, "slot1"));
        }
    }
}
