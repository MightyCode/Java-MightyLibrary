package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.EntityId;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of the page about entity scripts, without window: the scripts named by the classes of the project of
// Tiled are loaded with the map, a lever opens its door, a lever of the kind once moves once, the world remembers it
class LuaLeversTest {
    private static TileMap map(TestEngine engine) {
        TileMap map = engine.resources().getResource(TileMap.class, "scripted");
        assertNotNull(map);
        engine.loadUntilDone();
        return map;
    }

    @Test
    void leversInLuaOpenTheirDoors() {
        try (TestEngine engine = MightyTest.headless(LuaLevers.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            TileMap map = engine.supply(() -> map(engine));
            engine.run(() -> {
                EntityWorld world = LuaLevers.enter(map);
                assertEquals(4, world.size(), "an entity per object that names a script, by its class");
                assertNull(LuaLevers.failure(world.find("lever")));
                assertFalse(LuaLevers.isOpen(world, "door"));

                assertTrue(LuaLevers.pull(world, "lever"));
                world.update(1f / 60f);
                assertTrue(LuaLevers.isOpen(world, "door"));
                assertTrue(LuaLevers.pull(world, "lever"));
                world.update(1f / 60f);
                assertFalse(LuaLevers.isOpen(world, "door"), "a toggle lever");

                assertTrue(LuaLevers.pull(world, "once"));
                assertFalse(LuaLevers.pull(world, "once"), "Kind once, given by the object over its class");
                world.update(1f / 60f);
                assertTrue(LuaLevers.isOpen(world, "gate"));

                // The world remembers it: a room made again finds the gate open
                assertTrue(world.states().of(new EntityId("scripted", 4)).getBool("open", false));
                world.removeGroup(world.find("gate").group());
                world.spawnMap(map, 0, 0);
                world.update(0);
                assertTrue(LuaLevers.isOpen(world, "gate"));
                world.clear();
                world.unregister();
            });
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }
}
