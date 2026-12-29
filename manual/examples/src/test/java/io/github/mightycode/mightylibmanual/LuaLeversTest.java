package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.RouteComponent;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of the page about entity scripts, without window: the scripts named by the classes of the project of
// Tiled are loaded with the map (their animations with them); the player script calls onInteract of the lever it
// reaches, the door plays its transition and announces its end, a lever of the kind once moves once; with Saved, a
// room made again finds the lever and the door as left, posed without transition nor announce
class LuaLeversTest {
    private static final float TICK = 1f / 60f;

    private static TileMap map(TestEngine engine) {
        TileMap map = engine.resources().getResource(TileMap.class, "scripted");
        assertNotNull(map);
        engine.loadUntilDone();
        return map;
    }

    private static String clip(EntityWorld world, String name) {
        return world.find(name).component(AnimationComponent.class).animator().getCurrentName();
    }

    // A second of the world: the transitions are over
    private static void second(EntityWorld world) {
        for (int tick = 0; tick < 60; ++tick)
            world.update(TICK);
    }

    @Test
    void thePlayerUsesTheLeversAndTheRoomIsFoundAsLeft() {
        try (TestEngine engine = MightyTest.headless(LuaLevers.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            TileMap map = engine.supply(() -> map(engine));
            engine.run(() -> {
                EntityWorld world = LuaLevers.enter(map);
                AtomicInteger announced = new AtomicInteger();
                world.signals().subscribe("door", (topic, value, sender) -> announced.incrementAndGet());
                assertEquals(7, world.size(), "an entity per object that names a script, by its class");
                assertNull(LuaLevers.failure(world.find("lever")));
                assertFalse(LuaLevers.isOpen(world, "door"));

                assertTrue(LuaLevers.use(world), "the player reaches the lever");
                world.update(TICK);
                assertTrue(LuaLevers.isOpen(world, "door"));
                assertEquals("opening", clip(world, "door"));
                assertEquals(0, announced.get(), "not before the end of the transition");
                second(world);
                assertEquals("open", clip(world, "door"));
                assertEquals(1, announced.get());

                assertTrue(LuaLevers.use(world));
                second(world);
                assertFalse(LuaLevers.isOpen(world, "door"), "a toggle lever");
                assertEquals(2, announced.get());

                Entity player = world.find("player");
                player.setPosition(4, player.y());
                assertTrue(LuaLevers.use(world), "the player reaches the once lever");
                assertFalse(LuaLevers.use(world), "Kind once, given by the object over its class");
                second(world);
                assertTrue(LuaLevers.isOpen(world, "gate"));

                player.setPosition(0, player.y());
                assertTrue(LuaLevers.use(world));
                second(world);
                int announces = announced.get();

                // A room made again: the lever and the door (Saved) as left, posed; the gate and its lever as new
                world.removeGroup(world.find("door").group());
                world.spawnMap(world.instance(map), 0, 0);
                world.update(0);
                assertTrue(LuaLevers.isOpen(world, "door"));
                assertEquals("open", clip(world, "door"));
                assertEquals("on", clip(world, "lever"));
                second(world);
                assertEquals(announces, announced.get(), "nothing announced: no reactivation");
                assertFalse(LuaLevers.isOpen(world, "gate"), "without Saved, as at the start");
                world.clear();
                world.unregister();
            });
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }

    // The panel, drawn by the tile of its object: the clips of its tile set played once each way, the two doors of its
    // list opened then closed
    @Test
    void thePanelDrawnByItsTileOpensTheDoorsOfItsList() {
        try (TestEngine engine = MightyTest.headless(LuaLevers.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            TileMap map = engine.supply(() -> map(engine));
            engine.run(() -> {
                EntityWorld world = LuaLevers.enter(map);
                Entity panel = world.find("panel");
                assertNull(LuaLevers.failure(panel));
                assertEquals("leverTiles", panel.mapObject().tileSet().getDataName(), "its tile set");
                second(world);
                assertEquals("switchOff", clip(world, "panel"), "posed at the end of switchOff: off, still");
                assertTrue(world.find("panel").component(AnimationComponent.class).animator().getCurrentAnimation()
                        .isAnimationFinished());

                Entity player = world.find("player");
                player.setPosition(panel.x(), player.y());
                assertTrue(LuaLevers.use(world), "the player reaches the panel");
                second(world);
                assertTrue(LuaLevers.isOpen(world, "door"));
                assertTrue(LuaLevers.isOpen(world, "gate"), "every door of the list");

                assertTrue(LuaLevers.use(world));
                assertEquals("switchOff", clip(world, "panel"));
                second(world);
                assertFalse(LuaLevers.isOpen(world, "door"));
                assertFalse(LuaLevers.isOpen(world, "gate"));
                world.clear();
                world.unregister();
            });
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }

    @Test
    void theSawFollowsTheRouteOfItsObject() {
        try (TestEngine engine = MightyTest.headless(LuaLevers.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            TileMap map = engine.supply(() -> map(engine));
            engine.run(() -> {
                EntityWorld world = LuaLevers.enter(map);
                Entity saw = world.find("saw");
                RouteComponent route = saw.component(RouteComponent.class);
                assertNotNull(route, LuaLevers.failure(saw));
                assertEquals(3, route.route().pointCount(), "the points of its list");
                assertEquals(1.5, saw.centerX(), 1e-4, "its center on the first point");
                second(world);
                assertEquals(3.5, saw.centerX(), 1e-3, "2 units in a second");
                // 4 units to the point with a pause, half a second there, 3 to the end, 7 back: 7.5 seconds
                for (int i = 0; i < 7; ++i)
                    second(world);
                ScriptComponent script = saw.component(ScriptComponent.class);
                IScriptCall count = script.function("reachedCount").call().arg(script.self());
                assertTrue(count.invoke(1));
                assertEquals(3, count.integer(0), "the three points, once each");
            });
        }
    }

    // @start region=headless
    // No window: the action of the player is simulated, its script reads it, the door plays its animation (no
    // renderer, no drawing: its frames, its events and its end all the same)
    @Test
    void theKeyOfThePlayerOpensTheDoorWithoutWindow() {
        try (TestEngine engine = MightyTest.headless(LuaLevers.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            TileMap map = engine.supply(() -> map(engine));
            EntityWorld world = engine.supply(() -> LuaLevers.enter(map));

            // Pressed at the next tick, for that tick: one update of the world per tick, as in the game
            engine.press(LuaLevers.USE, 1);
            for (int tick = 0; tick < 60; ++tick) {
                engine.step();
                engine.run(() -> world.update(TICK));
            }

            assertTrue(engine.supply(() -> LuaLevers.isOpen(world, "door")));
            assertEquals("open", engine.supply(() -> clip(world, "door")), "the transition is over");
            engine.run(() -> {
                world.clear();
                world.unregister();
            });
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }
    // @end
}
