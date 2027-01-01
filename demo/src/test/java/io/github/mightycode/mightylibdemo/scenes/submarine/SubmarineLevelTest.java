package io.github.mightycode.mightylibdemo.scenes.submarine;

import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.scheduling.Phases;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The rules of Submarine2D without window: a whole dive, the lives, the rock that is dug, the places of everything
class SubmarineLevelTest {
    // A dive of 90 seconds, and the time to start
    private static final int LONGEST_DIVE = 70 * 95;

    private TestEngine engine;
    private Phases<EDivePhase> phases;
    private SubmarineLevel level;

    @BeforeEach
    void setUp() {
        engine = MightyTest.headless(new DemoTestConfig().get()).start();
        open(3);
    }

    @AfterEach
    void tearDown() {
        engine.run(level::unload);
        engine.close();
    }

    private void open(long seed) {
        engine.run(() -> {
            if (level != null)
                level.unload();
            phases = new Phases<>(EDivePhase.class);
            level = new SubmarineLevel(phases, engine.player(0).inputs(), new SeededRandom(seed));
        });
    }

    private void tick() {
        engine.step();
        engine.run(() -> {
            if (engine.engine().time().game().advanced())
                phases.update(GameTime.DeltaTime());
        });
    }

    private void ticks(int count) {
        for (int i = 0; i < count; ++i)
            tick();
    }

    private void hold(InputAction action, boolean held) {
        if (held)
            engine.player(0).hold(action);
        else
            engine.player(0).release(action);
    }

    // Fires all the time, and goes to the middle of the free water a little ahead of it
    private void steer() {
        float ahead = level.distance() + level.subX(1) + 1.5f;
        SubmarineRock rock = level.rock();
        float ceiling = Math.max(1, rock.ceiling((int) ahead)), ground = rock.ground((int) ahead);
        float wanted = (ceiling + ground) / 2;
        if (level.phase() == EDivePhase.BOSS)
            wanted = level.boss().y(level.distance());
        float gap = wanted - level.subY(1);
        hold(ActionId.SUBMARINE_DOWN, gap > 0.2f);
        hold(ActionId.SUBMARINE_UP, gap < -0.2f);
        hold(ActionId.SUBMARINE_FIRE, true);
    }

    private void releaseAll() {
        hold(ActionId.SUBMARINE_DOWN, false);
        hold(ActionId.SUBMARINE_UP, false);
        hold(ActionId.SUBMARINE_FIRE, false);
    }

    private List<String> play(long seed) {
        open(seed);
        List<String> trace = new ArrayList<>();
        int mostHoles = 0;
        for (int i = 0; i < LONGEST_DIVE && level.phase() != EDivePhase.RESULT; ++i) {
            steer();
            tick();
            trace.add(level.trace());
            mostHoles = Math.max(mostHoles, level.rock().zones().zones().size());
        }
        releaseAll();
        assertEquals(EDivePhase.RESULT, level.phase());
        assertTrue(mostHoles > 0 && mostHoles < 60, "the holes behind the view are forgotten: " + mostHoles);
        return trace;
    }

    @Test
    void aDiveIsPlayedToItsResult() {
        List<String> trace = play(3);
        assertTrue(trace.stream().anyMatch(line -> line.startsWith("BOSS")), trace.get(trace.size() - 1));
        assertTrue(level.isWon());
        assertFalse(level.boss().isAlive());
        assertTrue(level.score() > 1000 + 10 * SubmarineLevel.BOSS);
    }

    @Test
    void theSameDrawsAndTheSameKeysGiveTheSameDive() {
        List<String> first = play(5);
        assertEquals(first, play(5));
        assertNotEquals(first, play(6));
    }

    @Test
    void theDiveWaitsThenGoesOnByItself() {
        ticks(30);
        assertEquals(EDivePhase.READY, level.phase());
        assertEquals(0, level.distance());
        ticks(90);
        assertEquals(EDivePhase.DIVE, level.phase());
        float from = level.distance();
        float step = SubmarineLevel.SPEED * engine.engine().time().fixedDeltaTime();
        ticks(60);
        assertEquals(60 * step, level.distance() - from, 0.01f);
        assertEquals(level.distance() - step / 2, level.distance(0.5f), 0.001f);
        engine.run(level::hold);
        assertEquals(level.distance(), level.distance(0));
    }

    @Test
    void theRockTakesTheLivesOneByOne() {
        engine.run(() -> level.placeAt(96));
        hold(ActionId.SUBMARINE_UP, true);
        int ticks = 0;
        for (; ticks < 240 && level.lives() == SubmarineLevel.LIVES; ++ticks)
            tick();
        assertEquals(2, level.lives());
        assertEquals(1, level.explosions());
        // It goes through the rock for a moment, then loses the next one
        ticks(60);
        assertEquals(2, level.lives());
        assertTrue(level.safeSeconds() > 0);
        ticks(300);
        assertEquals(0, level.lives());
        assertEquals(EDivePhase.RESULT, level.phase());
        assertFalse(level.isWon());
        float stopped = level.distance();
        ticks(10);
        assertEquals(stopped, level.distance());
        hold(ActionId.SUBMARINE_UP, false);
    }

    @Test
    void aHoleLetsTheSubmarineThrough() {
        SubmarineRock rock = level.rock();
        int wall = SubmarineRock.CAVE_LEFT;
        while (!SubmarineRock.isWall(wall))
            ++wall;
        float y = (rock.ceiling(wall) + rock.ground(wall)) / 2f;
        assertTrue(rock.touches(wall + 1, y, 0.75f, 0.35f));
        assertFalse(rock.touches(wall - 2, y, 0.75f, 0.35f));
        engine.run(() -> {
            rock.dig(wallPlace(), y);
            rock.dig(wallPlace() + 2, y);
        });
        assertFalse(rock.touches(wall + 1, y, 0.75f, 0.35f), "dug through");
        assertTrue(rock.touches(wall + 1, y + 3, 0.75f, 0.35f), "the rock around the hole stays");

        rock.forgetBefore(wall);
        assertEquals(2, rock.zones().zones().size(), "still in view");
        rock.forgetBefore(wall + 2);
        assertEquals(1, rock.zones().zones().size());
        rock.forgetBefore(wall + 10);
        assertEquals(0, rock.zones().zones().size());
    }

    private static int wallPlace() {
        int wall = SubmarineRock.CAVE_LEFT;
        while (!SubmarineRock.isWall(wall))
            ++wall;
        return wall;
    }

    @Test
    void aTorpedoDigsTheWall() {
        float before = wallPlace() - 10;
        engine.run(() -> {
            level.placeAt(before);
            level.enemies().forEach(SubmarineEnemy::die);
        });
        hold(ActionId.SUBMARINE_FIRE, true);
        ticks(2);
        hold(ActionId.SUBMARINE_FIRE, false);
        assertEquals(1, level.torpedoes().size());
        ticks(60);
        assertEquals(0, level.torpedoes().size());
        assertEquals(1, level.explosions());
        assertEquals(1, level.rock().zones().zones().size());
    }

    @Test
    void theEnemiesAreInTheView() {
        for (long seed = 0; seed < 40; ++seed) {
            open(seed);
            for (SubmarineEnemy enemy : level.enemies())
                assertTrue(enemy.y(enemy.x()) >= 2 && enemy.y(enemy.x()) < SubmarineLevel.VIEW_HEIGHT,
                        "seed " + seed + ": " + enemy.x() + "," + enemy.y(enemy.x()));
        }
    }

    // Moved back, the view shows five units more on each side
    @Test
    void aHoleIsKeptAsLongAsItIsSeen() {
        engine.run(() -> {
            level.placeAt(190);
            level.rock().dig(187, 16);
        });
        tick();
        assertEquals(0.75f, level.zoom());
        assertEquals(1, level.rock().zones().zones().size());
        ticks(200);
        assertEquals(0, level.rock().zones().zones().size());
    }

    @Test
    void aTorpedoHitsNothingOutOfTheView() {
        engine.run(() -> {
            level.placeAt(8);
            level.enemies().forEach(SubmarineEnemy::die);
        });
        // Fired up from the top, so that it does not fall on the ground first
        hold(ActionId.SUBMARINE_UP, true);
        ticks(90);
        hold(ActionId.SUBMARINE_FIRE, true);
        ticks(2);
        releaseAll();
        float farthest = 0;
        while (!level.torpedoes().isEmpty()) {
            farthest = Math.max(farthest, level.torpedoes().get(0).x() - level.distance());
            tick();
        }
        assertTrue(farthest > SubmarineLevel.VIEW_WIDTH - 1 && farthest <= SubmarineLevel.VIEW_WIDTH, "" + farthest);
    }

    @Test
    void theLastHitsEndAfterTheDive() {
        engine.run(() -> level.placeAt(96));
        hold(ActionId.SUBMARINE_UP, true);
        for (int i = 0; i < 600 && level.phase() != EDivePhase.RESULT; ++i)
            tick();
        hold(ActionId.SUBMARINE_UP, false);
        assertEquals(EDivePhase.RESULT, level.phase());
        assertTrue(level.safeSeconds() > 0);
        engine.run(() -> level.boss().hit());
        ticks(150);
        assertEquals(0, level.safeSeconds());
        assertFalse(level.boss().isHurt());
    }

    @Test
    void placedInAWallTheSubmarineGoesThroughIt() {
        engine.run(() -> level.placeAt(wallPlace() - 6));
        assertTrue(level.safeSeconds() > 0);
        ticks(100);
        assertEquals(SubmarineLevel.LIVES, level.lives());
    }

    // What the images at rest of the two surfaces need (SubmarineAcceptanceGLTest)
    @Test
    void everythingIsOnAWholePixelAtAnEvenPlace() {
        for (float place : new float[]{32, 96, 158}) {
            engine.run(() -> level.placeAt(place));
            assertEquals(place, level.distance());
            assertEquals(1f, level.zoom());
            assertWhole(level.subX(0.3f));
            assertWhole(level.subY(0.3f));
            assertWhole(level.boss().x(place));
            assertWhole(level.boss().y(place));
            for (SubmarineEnemy enemy : level.enemies()) {
                assertWhole(enemy.x());
                assertWhole(enemy.y(place));
                assertEquals(enemy.x() >= place, enemy.isAlive());
            }
            assertFalse(level.rock().touches(place + level.subX(1), level.subY(1), 0.75f, 0.35f));
        }
    }

    private static void assertWhole(float units) {
        float pixels = units * SubmarineLevel.PPU;
        assertEquals(Math.round(pixels), pixels, 0.01f);
    }

    @Test
    void theViewMovesBackInFrontOfTheLargeEnemy() {
        engine.run(() -> level.placeAt(SubmarineLevel.BOSS));
        assertEquals(EDivePhase.BOSS, level.phase());
        assertEquals(1f, level.zoom());
        float last = 1;
        for (int i = 0; i < 350; ++i) {
            tick();
            assertTrue(level.zoom() <= last);
            last = level.zoom();
        }
        assertEquals(0.75f, last);
    }
}
