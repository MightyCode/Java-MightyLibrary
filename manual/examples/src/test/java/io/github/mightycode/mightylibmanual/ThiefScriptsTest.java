package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The thief declared in Lua, without window: its body made from its script, it turns back at the wall; the player
// that runs into it is stopped, the thief walks through the player; the plate declared in Lua, pressed once by several
// entities and released by the last one, also when they disappear on it
class ThiefScriptsTest {
    private static final float TICK = 1 / 60f;

    @Test
    void theThiefTurnsBackAtTheWallAndStopsThePlayer() {
        try (TestEngine engine = MightyTest.headless(ThiefScripts.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            engine.run(() -> engine.resources().loadBatch("thief"));
            engine.loadUntilDone();
            engine.run(() -> {
                ArcadeWorld2D physics = new ArcadeWorld2D("thief").setPixelsPerUnit(16);
                EntityWorld world = ThiefScripts.room(physics);
                Entity thief = ThiefScripts.thief(world, 16);
                Entity player = ThiefScripts.player(world, physics, 13);
                world.update(0);
                assertFalse(thief.component(ScriptComponent.class).isDisabled(),
                        thief.component(ScriptComponent.class).failure());
                assertNotNull(thief.component(ArcadeBodyComponent.class), "the body its script declares");
                player.component(ArcadeBodyComponent.class).body().setVelocityX(8);

                float farthest = 0;
                boolean stopped = false;
                for (int tick = 0; tick < 120; ++tick) {
                    float before = thief.x();
                    physics.step(TICK);
                    world.update(TICK);
                    farthest = Math.max(farthest, thief.x());
                    // While the thief goes right, the faster player runs into it and is stopped; back, the thief
                    // walks through the player (its mask sees the solids only)
                    if (thief.x() > before) {
                        assertTrue(player.x() + player.width() <= thief.x() + 1e-3f,
                                "the player never enters the thief, tick " + tick);
                        // Its run stops when it hits the thief
                        stopped |= player.component(ArcadeBodyComponent.class).body().velocityX() == 0;
                    }
                }
                assertTrue(stopped, "the player was stopped against the thief");
                assertEquals(19, farthest, 1e-3f, "up to the wall");
                assertTrue(thief.x() < 19, "then back: " + thief.x());
                world.clear();
                world.unregister();
                physics.unregister();
            });
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }

    @Test
    void thePlateIsReleasedByTheLastOne() {
        try (TestEngine engine = MightyTest.headless(ThiefScripts.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            engine.run(() -> engine.resources().loadBatch("thief"));
            engine.loadUntilDone();
            engine.run(() -> {
                ArcadeWorld2D physics = new ArcadeWorld2D("thief").setPixelsPerUnit(16);
                EntityWorld world = ThiefScripts.room(physics);
                List<Object> told = new ArrayList<>();
                world.signals().subscribe("plate", (topic, value, sender) -> told.add(value));
                Entity plate = ThiefScripts.plate(world, 10);
                Entity player = ThiefScripts.player(world, physics, 9.5f);
                Entity other = ThiefScripts.player(world, physics, 10.5f);
                world.update(0);
                assertFalse(plate.component(ScriptComponent.class).isDisabled(),
                        plate.component(ScriptComponent.class).failure());
                tick(physics, world);
                assertEquals(List.of(true), told, "pressed once by two");

                // Both disappear at the same tick: released once
                player.removeFromWorld();
                other.removeFromWorld();
                tick(physics, world);
                assertEquals(List.of(true, false), told);
                world.clear();
                world.unregister();
                physics.unregister();
            });
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }

    private static void tick(ArcadeWorld2D physics, EntityWorld world) {
        for (int i = 0; i < 2; ++i) {
            physics.step(TICK);
            world.update(TICK);
        }
    }
}
