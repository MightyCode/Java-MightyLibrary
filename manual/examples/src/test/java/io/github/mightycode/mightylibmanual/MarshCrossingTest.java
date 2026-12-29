package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.TilesComponent;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of what fills the objects of a map, without window: no batch, the tiles and the effect are loaded with
// the map and its scripts; one script for both bridges, the fog there at once, the gate exactly at its place while the
// view is elsewhere
class MarshCrossingTest {
    private static void run(TestEngine engine, EntityWorld world, ArcadeWorld2D physics, float seconds) {
        int ticks = (int) Math.ceil(seconds / engine.engine().time().fixedDeltaTime());
        for (int i = 0; i < ticks; ++i) {
            engine.step();
            engine.run(() -> {
                world.update();
                physics.step();
            });
        }
    }

    @Test
    void theObjectsOfTheMapAreFilled() {
        try (TestEngine engine = MightyTest.headless(MarshCrossing.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            engine.run(() -> engine.resources().preload(TileMap.class, "marsh", "test"));
            engine.loadUntilDone();
            TileMap map = engine.supply(() -> engine.resources().getResource(TileMap.class, "marsh"));
            assertNotNull(map);
            EntityWorld world = engine.supply(() -> MarshCrossing.enter(map));
            ArcadeWorld2D physics = world.physics();

            run(engine, world, physics, 0);
            engine.step();
            engine.run(world::update);
            assertEquals(3, world.find("short bridge").component(TilesComponent.class).width());
            assertEquals(11, world.find("long bridge").component(TilesComponent.class).width());
            // 1 per second and per square unit over 6 x 2, half of it over 16 x 4, 5 seconds of life
            int fog = engine.supply(() -> world.particles().aliveCount());
            assertEquals((12 + 0.5f * 64) * 5, fog, 40);

            // The view goes far to the left, the gate still arrives
            Entity gate = world.find("gate");
            float closed = gate.y();
            engine.run(() -> {
                world.setActiveArea(-100, 0, 10, 10);
                world.signals().send(gate, "open", null, null);
            });
            run(engine, world, physics, 2);
            assertEquals(closed - 3, gate.y(), 1e-4f);
            assertFalse(gate.isAlwaysActive());
            run(engine, world, physics, 1);
            assertEquals(closed - 3, gate.y(), 1e-4f, "its body stays");
            engine.run(world::clear);
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }

    // A pixel is not a round part of a unit in float: the last move leaves a tiny rest
    @ParameterizedTest
    @ValueSource(ints = {10, 12, 24})
    void theGateArrivesAtAnyScale(int pixelsPerUnit) {
        try (TestEngine engine = MightyTest.headless(MarshCrossing.config().setPixelsPerUnit(pixelsPerUnit)
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            engine.run(() -> engine.resources().preload(TileMap.class, "marsh", "test"));
            engine.loadUntilDone();
            TileMap map = engine.supply(() -> engine.resources().getResource(TileMap.class, "marsh"));
            for (float shift : new float[]{0, 0.1f, 1 / 3f}) {
                EntityWorld world = engine.supply(() -> {
                    EntityWorld shifted = new EntityWorld("marsh").setPhysics(new ArcadeWorld2D());
                    shifted.spawnMap(shifted.instance(map), 0, shift);
                    return shifted;
                });
                Entity gate = world.find("gate");
                float open = gate.y() - gate.height();
                engine.run(() -> world.signals().send(gate, "open", null, null));
                run(engine, world, world.physics(), 3);
                assertEquals(open, gate.y(), 1e-3f, "shift " + shift);
                assertFalse(gate.isAlwaysActive(), "arrived, shift " + shift);
                engine.run(world::clear);
            }
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }
}
