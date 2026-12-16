package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.entities.combat.Hitbox;
import io.github.mightycode.mightylib.entities.combat.Hurtbox;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;

// The goblin declared in Lua, without window: its boxes are made from its script, the knight hits it (it is pushed and
// the hit stops the game), its contact hurts the knight once per second of the knight's invincibility, and its life
// ends with its removal
class LuaGoblinTest {
    private static final float TICK = 1 / 60f;

    @Test
    void theGoblinHurtsAndIsHurt() {
        try (TestEngine engine = MightyTest.headless(LuaGoblin.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            engine.run(() -> engine.resources().loadBatch("goblin"));
            engine.loadUntilDone();
            engine.run(() -> {
                ArcadeWorld2D physics = new ArcadeWorld2D("goblin").setPixelsPerUnit(16);
                EntityWorld world = SwordFight.room(physics);
                SwordFight.Knight knight = new SwordFight.Knight(physics, 5);
                world.add(knight);
                Entity goblin = LuaGoblin.goblin(world, 8);
                world.update(0);
                ScriptComponent script = goblin.component(ScriptComponent.class);
                assertFalse(script.isDisabled(), script.failure());
                assertNotNull(goblin.component(Hurtbox.class), "the hurtbox its script declares");
                assertNotNull(goblin.component(Hitbox.class), "the hitbox its script declares");

                // Walks to the knight, whose contact hurts it: one hit per second of invincibility of the knight
                int knightHits = 0;
                boolean wasInvincible = false;
                for (int tick = 0; tick < 240 && knightHits < 2; ++tick) {
                    physics.step(TICK);
                    world.update(TICK);
                    boolean invincible = knight.hurtbox().isInvincible();
                    if (invincible && !wasInvincible)
                        ++knightHits;
                    wasInvincible = invincible;
                }
                assertEquals(2, knightHits, "the contact repeats, spaced by the invincibility of the knight");

                // The sword hits the goblin: its script takes the hit, the game stops
               
                for (int tick = 0; tick < 120 && !goblin.component(Hurtbox.class).isInvincible(); ++tick) {
                    knight.strike();
                    physics.step(TICK);
                    world.update(TICK);
                }
                assertTrue(goblin.component(Hurtbox.class).isInvincible(), "the goblin was hit by the sword");
                assertTrue(Engine.current().time().game().isFrozen(), "the hit stop of its onHit");
                world.clear();
                world.unregister();
                physics.unregister();
            });
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }
}
