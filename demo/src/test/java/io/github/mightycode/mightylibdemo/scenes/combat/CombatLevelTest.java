package io.github.mightycode.mightylibdemo.scenes.combat;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.entities.combat.Hurtbox;
import io.github.mightycode.mightylib.test.MightyEngineTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The tour of Combat2D replayed without GL: the lever struck opens the door, the enemy struck is knocked back and
// invincible, its contact hurts the player spaced by its invincibility, the dummy hits the player with the box of its
// frames (its animation without renderer), the same tour gives the same steps
@MightyEngineTest(config = DemoTestConfig.class)
class CombatLevelTest {
    private CombatLevel level;

    @BeforeEach
    void loadTheScripts(TestEngine engine) {
        engine.run(() -> engine.resources().loadBatch(CombatLevel.BATCH));
        engine.loadUntilDone();
        level = engine.supply(() -> new CombatLevel((entity, kind) -> { }));
    }

    @AfterEach
    void unloadTheScripts(TestEngine engine) {
        engine.run(() -> {
            level.close();
            engine.resources().unloadBatch(CombatLevel.BATCH);
        });
        engine.loadUntilDone();
    }

    // Steps until the end of this phase of the tour
    private void runThrough(TestEngine engine, String phase) {
        int end = level.script().phaseEnd(phase);
        engine.run(() -> {
            while (level.steps() < end)
                level.step(null);
        });
    }

    private String state(TestEngine engine) {
        return engine.supply(() -> {
            int[] enemy = level.enemyStats();
            CombatPlayer player = level.player();
            return "step " + level.steps() + ", player at " + player.x() + ", " + player.y() + " taken "
                    + player.hitsTaken() + " landed " + player.hitsLanded() + " (" + player.lastTarget()
                    + "), enemy at " + level.enemy().x() + " taken " + enemy[0] + " landed " + enemy[1] + ", lever "
                    + level.isLeverOn() + ", door " + level.door().isOpen();
        });
    }

    private void assertScriptsRun(TestEngine engine) {
        engine.run(() -> {
            for (Entity entity : new Entity[]{level.enemy(), level.lever(), level.dummy()}) {
                ScriptComponent script = entity.component(ScriptComponent.class);
                assertFalse(script.isDisabled(), entity + ": " + script.failure());
            }
        });
    }

    @Test
    void theLeverStruckOpensTheDoor(TestEngine engine) {
        runThrough(engine, "lever");
        assertScriptsRun(engine);
        String state = state(engine);
        assertTrue(engine.supply(level::isLeverOn), state);
        assertTrue(engine.supply(() -> level.door().isOpen()), state);
        assertEquals("lever", engine.supply(() -> level.player().lastTarget()), state);
        assertEquals(0, engine.supply(level::enemyStats)[0], state);
    }

    @Test
    void theEnemyStruckIsKnockedBackAndItsContactHurtsThePlayer(TestEngine engine) {
        runThrough(engine, "enemy");
        String state = state(engine);
        assertTrue(engine.supply(level::enemyStats)[0] >= 1, "the enemy was struck: " + state);

        runThrough(engine, "contact");
        assertScriptsRun(engine);
        state = state(engine);
        int taken = engine.supply(() -> level.player().hitsTaken());
        assertTrue(taken >= 1, "the contact of the enemy: " + state);
        assertEquals("enemy", engine.supply(() -> level.player().lastAttacker()), state);
        // Spaced by one second of invincibility: never more hits than seconds plus one
        float seconds = engine.supply(() -> level.steps() * CombatLevel.STEP);
        assertTrue(taken <= seconds + 1, state);
    }

    @Test
    void aStrikeKnocksTheEnemyBackAndMakesItInvincible(TestEngine engine) {
        // Stepped until the first strike on the enemy, then one step at a time
        List<Float> velocities = new ArrayList<>();
        int end = level.script().phaseEnd("enemy");
        engine.run(() -> {
            int before = 0;
            while (level.steps() < end) {
                level.step(null);
                int taken = level.enemyStats()[0];
                if (taken != before) {
                    before = taken;
                    velocities.add(level.enemy().component(ArcadeBodyComponent.class).body().velocityX());
                    assertTrue(level.enemy().component(Hurtbox.class).isInvincible());
                }
            }
        });
        assertFalse(velocities.isEmpty(), state(engine));
        for (float velocity : velocities)
            assertTrue(velocity > 0, "knocked back to the right, away from the player: " + velocities);
    }

    @Test
    void theDummyHitsThePlayerWithTheBoxOfItsFrames(TestEngine engine) {
        runThrough(engine, "left");
        int before = engine.supply(() -> level.player().hitsTaken());
        runThrough(engine, "dummy");
        assertScriptsRun(engine);
        String state = state(engine);
        assertTrue(engine.supply(() -> level.player().hitsTaken()) > before, "the jab of the dummy: " + state);
        assertEquals("dummy", engine.supply(() -> level.player().lastAttacker()), state);
    }

    @Test
    void theSameTourGivesTheSameSteps(TestEngine engine) {
        List<String> first = trace(engine);
        engine.run(() -> level.close());
        level = engine.supply(() -> new CombatLevel((entity, kind) -> { }));
        assertEquals(first, trace(engine));
    }

    // The place of the player and of the enemy and the hits, every 30 steps of the whole tour
    private List<String> trace(TestEngine engine) {
        List<String> trace = new ArrayList<>();
        engine.run(() -> {
            while (level.isReplaying()) {
                level.step(null);
                if (level.steps() % 30 == 0) {
                    int[] enemy = level.enemyStats();
                    trace.add(level.player().x() + "," + level.player().y() + " " + level.enemy().x() + " "
                            + level.player().hitsTaken() + "/" + level.player().hitsLanded() + " " + enemy[0] + "/"
                            + enemy[1]);
                }
            }
        });
        return trace;
    }
}
