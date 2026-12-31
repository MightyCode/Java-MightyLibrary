package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;

// The example of the page about combat, without window: a strike hits the slime once, pushes it and the slime does not
// walk against its knockback, it is invincible for a while, the hit stops the
// game
class SwordFightTest {
    private static final float TICK = 1 / 60f;

    @Test
    void aClosedDoorStopsTheSword() {
        try (TestEngine engine = MightyTest.headless(SwordFight.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            engine.run(() -> {
                ArcadeWorld2D physics = new ArcadeWorld2D("fight").setPixelsPerUnit(16);
                EntityWorld world = SwordFight.room(physics);
                SwordFight.Knight knight = new SwordFight.Knight(physics, 5);
                SwordFight.Slime slime = new SwordFight.Slime(physics, "slime", 6.5f);
                // Between the two: the knight ends at 6, the slime begins at 6.5
                ArcadeBody door = physics.createKinematic(6.125f, 2, 0.25f, 2);
                world.add(knight);
                world.add(slime);
                SwordFight.wallsStopTheBlows(world, physics);
                world.update(0);
                knight.strike();
                physics.step(TICK);
                world.update(TICK);
                assertEquals(0, slime.damageTaken(), "behind the door");

                physics.remove(door);
                knight.strike();
                physics.step(TICK);
                world.update(TICK);
                assertEquals(2, slime.damageTaken(), "the door is open");
                world.clear();
                world.unregister();
                physics.unregister();
            });
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }

    @Test
    void aFilterOfTheGameRefusesAHit() {
        try (TestEngine engine = MightyTest.headless(SwordFight.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            engine.run(() -> {
                ArcadeWorld2D physics = new ArcadeWorld2D("fight").setPixelsPerUnit(16);
                EntityWorld world = SwordFight.room(physics);
                SwordFight.Knight knight = new SwordFight.Knight(physics, 5);
                SwordFight.Slime ghost = new SwordFight.Slime(physics, "ghost", 6.5f);
                world.add(knight);
                world.add(ghost);
                SwordFight.ghostsAreImmune(world);
                world.update(0);
                knight.strike();
                physics.step(TICK);
                world.update(TICK);
                assertEquals(0, ghost.damageTaken(), "the filter of the game: no sword on a ghost");
                world.clear();
                world.unregister();
                physics.unregister();
            });
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }

    @Test
    void aStrikeHitsOncePushesAndFreezes() {
        try (TestEngine engine = MightyTest.headless(SwordFight.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            engine.run(() -> {
                ArcadeWorld2D physics = new ArcadeWorld2D("fight").setPixelsPerUnit(16);
                EntityWorld world = SwordFight.room(physics);
                SwordFight.Knight knight = new SwordFight.Knight(physics, 5);
                SwordFight.Slime slime = new SwordFight.Slime(physics, "slime", 6.5f);
                world.add(knight);
                world.add(slime);
                world.update(0);

                knight.strike();
                physics.step(TICK);
                world.update(TICK);
                assertEquals(2, slime.damageTaken(), "the damage of the sword");
                assertEquals(1, knight.landed());
                assertTrue(slime.hurtbox().isInvincible());
                assertTrue(slime.hurtbox().knockbackRemaining() > 0);
                assertTrue(SwordFight.bodyOf(slime).velocityX() > 0, "pushed away from the knight");
                assertTrue(Engine.current().time().game().isFrozen(), "the hit stop");
                assertEquals(0, knight.hurtbox().invincibleRemaining(), "the knight was not hit");

                // The sword stays active for 0.1 s: still one hit for this strike
                for (int tick = 0; tick < 5; ++tick) {
                    physics.step(TICK);
                    world.update(TICK);
                }
                assertEquals(2, slime.damageTaken(), "one hit per entity and per strike");
                assertTrue(SwordFight.bodyOf(slime).velocityX() > 0, "the slime does not walk during the knockback");

                // Once the knockback is over the slime walks again; once its invincibility is over a strike hits
                for (int tick = 0; tick < 60; ++tick) {
                    physics.step(TICK);
                    world.update(TICK);
                }
                assertFalse(slime.hurtbox().isInvincible());
                assertTrue(SwordFight.bodyOf(slime).velocityX() <= 0, "walking again");
                world.clear();
                world.unregister();
                physics.unregister();
            });
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }
}
