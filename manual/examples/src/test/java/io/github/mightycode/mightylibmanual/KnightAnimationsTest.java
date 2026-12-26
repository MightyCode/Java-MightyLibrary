package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The example of the page about animations, without window: the export of Aseprite read (tags, slices, events), the
// state machine and the events of the frames heard in their order
class KnightAnimationsTest {
    private static final float TICK = 1 / 60f;

    @Test
    void theStateMachinePlaysTheClipsAndTheEventsAreHeard() {
        try (TestEngine engine = MightyTest.headless(KnightAnimations.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            AnimationSetData set = engine.supply(() -> engine.resources().getResource(AnimationSetData.class,
                    "knight"));
            assertNotNull(set);
            engine.run(engine::loadUntilDone);
            engine.run(() -> {
                assertTrue(set.isLoaded());
                assertEquals(List.of("idle", "walk", "attack"), set.clipNames());
                AnimationClip attack = set.clip("attack");
                assertTrue(attack.boxIndex("hit") >= 0);
                assertTrue(attack.pointIndex("hand") >= 0);
                assertEquals(1, attack.repeat());

                KnightAnimations knight = new KnightAnimations(set);
                knight.update(false, false, TICK);
                assertEquals("idle", knight.state());
                for (int i = 0; i < 40; ++i)
                    knight.update(true, false, TICK);
                assertEquals("walk", knight.state());
                knight.update(false, true, TICK);
                assertEquals("attack", knight.state());
                for (int i = 0; i < 40; ++i)
                    knight.update(false, false, TICK);
                assertEquals("idle", knight.state());

                List<String> heard = knight.heard();
                assertTrue(heard.contains("walk step"), heard.toString());
                int swing = heard.indexOf("attack swing");
                int hit = heard.indexOf("attack hit");
                int end = heard.indexOf("attack end");
                assertTrue(0 <= swing && swing < hit && hit < end, heard.toString());
            });
        }
    }

    // The sword hurts the entities of the box that can be hurt, code-made ones (no identifier) included, and only them
    @Test
    void theSwordHurtsWhatCanBeHurtInItsBox() {
        EntityWorld world = new EntityWorld();
        KnightAnimations.Knight knight = new KnightAnimations.Knight();
        knight.setBox(0, 0, 2, 2);
        Enemy near = new Enemy();
        near.setBox(3, 0, 1, 1);
        Enemy far = new Enemy();
        far.setBox(10, 0, 1, 1);
        Entity crate = new Entity().setBox(3, 0, 1, 1);
        world.add(knight);
        world.add(near);
        world.add(far);
        world.add(crate);

        knight.hurtEnemiesIn(2, 0, 2, 2);
        assertEquals(1, near.hurts);
        assertEquals(0, far.hurts);
    }

    // The flash and the shake of what is hurt end at their time
    @Test
    void theHeroFlashesWhenItIsHurt() {
        EntityWorld world = new EntityWorld();
        KnightAnimations.Hero hero = new KnightAnimations.Hero();
        world.add(hero);
        assertFalse(hero.isFlashing());
        hero.hurt();
        for (int i = 0; i < 5; ++i)
            world.update(TICK);
        assertTrue(hero.isFlashing());
        world.update(TICK);
        assertFalse(hero.isFlashing());
        assertTrue(hero.isShaking());
        world.update(0.25f);
        assertFalse(hero.isShaking());

        hero.protect(0.5f);
        world.update(0.4f);
        assertTrue(hero.isFlashing());
        world.update(0.1f);
        assertFalse(hero.isFlashing());
    }

    private static final class Enemy extends Entity implements KnightAnimations.IHurtable {
        int hurts;

        @Override
        public void hurt() {
            ++hurts;
        }
    }
}
