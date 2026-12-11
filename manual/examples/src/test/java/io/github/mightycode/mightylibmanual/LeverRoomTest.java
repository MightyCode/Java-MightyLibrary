package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.EntityId;
import io.github.mightycode.mightylib.entities.EntityStates;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
                world.spawnMap(map, 0, 0);
                world.update(0);
                assertTrue(((LeverRoom.Door) world.find("door")).isOpen());

                LeverRoom.pull(world, 1f / 60f);
                assertFalse(((LeverRoom.Door) world.find("door")).isOpen());
                world.unregister();
            });
        }
    }

    @Test
    void theStatesGoToTheDataOfThePlayer() throws Exception {
        try (TestEngine engine = MightyTest.headless(LeverRoom.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            TileMap map = engine.supply(() -> map(engine));
            PlayerData data = engine.engine().playerData();
            engine.run(() -> {
                EntityWorld world = LeverRoom.enter(map);
                LeverRoom.pull(world, 1f / 60f);
                LeverRoom.save(world, data);
                world.unregister();
            });

            EntityStates read = LeverRoom.load(data);
            assertTrue(read.of(new EntityId("lever", 2)).getBool("open", false));
        }
    }
}
