package io.github.mightycode.mightylibdemo.scenes.throwing;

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
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The rules of Throw2D without window: the turns, the flight, the ranking and the draws
class ThrowLevelTest {
    // A wind that a test chooses, from -1 to 1
    private static final class FixedWind extends Random {
        private static final long serialVersionUID = 1;
        private float side;

        @Override
        public float nextFloat() {
            return (side + 1) / 2;
        }
    }

    private final FixedWind wind = new FixedWind();
    private TestEngine engine;
    private Phases<EThrowPhase> phases;
    private ThrowLevel level;

    @BeforeEach
    void setUp() {
        engine = MightyTest.headless(new DemoTestConfig().get()).start();
        level = level(wind, new SeededRandom(3));
    }

    @AfterEach
    void tearDown() {
        engine.close();
    }

    private ThrowLevel level(Random winds, Random bumps) {
        phases = new Phases<>(EThrowPhase.class);
        return new ThrowLevel(phases, player -> engine.player(player).inputs(), winds, bumps);
    }

    // As the engine moves a scene: its phases when the time of the game advances, then its update
    private void ticks(int count) {
        for (int i = 0; i < count; ++i) {
            engine.step();
            engine.run(() -> {
                if (engine.engine().time().game().advanced())
                    phases.update(GameTime.DeltaTime());
            });
        }
    }

    private void until(EThrowPhase phase) {
        for (int i = 0; i < 2000 && !phases.is(phase); ++i)
            ticks(1);
        assertTrue(phases.is(phase), () -> "Never " + phase + ", in " + phases.current());
    }

    // The player whose turn it is throws, until it lands
    private float throwIt(boolean heavy, float strength) {
        engine.run(() -> level.choose(heavy));
        assertEquals(EThrowPhase.AIM, level.phase());
        int player = level.player();
        engine.player(player).hold(ActionId.THROW);
        ticks(2);
        assertTrue(level.isCharging());
        level.setStrength(strength);
        engine.player(player).release(ActionId.THROW);
        ticks(1);
        assertEquals(EThrowPhase.FLIGHT, level.phase());
        until(EThrowPhase.LANDED);
        List<Float> distances = level.distances(player);
        return distances.get(distances.size() - 1);
    }

    private void start(int players) {
        engine.run(() -> level.start(players));
    }

    private void nextTurn() {
        for (int i = 0; i < 2000 && phases.is(EThrowPhase.LANDED); ++i)
            ticks(1);
    }

    @Test
    void thePlayersThrowInTurnThreeTimesEach() {
        assertEquals(EThrowPhase.MENU, level.phase());
        start(3);
        List<Integer> turns = new ArrayList<>();
        while (phases.is(EThrowPhase.CHOICE)) {
            assertEquals(turns.size() / 3, level.round());
            turns.add(level.player());
            throwIt(false, 0.2f);
            nextTurn();
        }
        assertEquals(List.of(0, 1, 2, 0, 1, 2, 0, 1, 2), turns);
        assertEquals(EThrowPhase.RESULT, level.phase());
        assertEquals(ThrowLevel.ROUNDS, level.distances(2).size());
    }

    @Test
    void theBestThrowCounts() {
        start(1);
        float first = throwIt(false, 0.5f);
        assertTrue(level.isNewRecord());
        nextTurn();
        float best = throwIt(false, 1);
        assertTrue(best > first);
        assertTrue(level.isNewRecord());
        nextTurn();
        assertTrue(throwIt(false, 0.3f) < first);
        assertFalse(level.isNewRecord());
        assertEquals(best, level.best(0));
        assertEquals(best, level.record());
    }

    @Test
    void theWindPushesItsWayAndTheHeavyOneLess() {
        start(1);
        float light = throwIt(false, 1);
        nextTurn();
        float heavy = throwIt(true, 1);
        assertTrue(heavy < light);

        wind.side = 1;
        start(1);
        assertEquals(ThrowLevel.MAX_WIND, level.wind());
        float lightWith = throwIt(false, 1);
        nextTurn();
        float heavyWith = throwIt(true, 1);

        wind.side = -1;
        start(1);
        float lightAgainst = throwIt(false, 1);
        nextTurn();
        float heavyAgainst = throwIt(true, 1);

        assertTrue(lightWith > light + 5 && lightAgainst < light - 5, lightAgainst + " " + light + " " + lightWith);
        assertTrue(heavyWith > heavy && heavyAgainst < heavy);
        assertTrue(heavyWith - heavyAgainst < (lightWith - lightAgainst) / 2);
        assertTrue(heavyAgainst > lightAgainst, "the heavy one is worth it against the wind");
    }

    @Test
    void theHeavyOneServesOncePerPlayer() {
        start(2);
        throwIt(true, 0.2f);
        assertFalse(level.heavyLeft(0));
        assertTrue(level.heavyLeft(1));
        nextTurn();
        throwIt(false, 0.2f);
        nextTurn();
        engine.run(() -> level.choose(true));
        assertEquals(EThrowPhase.CHOICE, level.phase());

        // Chosen but not thrown, it is kept
        throwIt(false, 0.2f);
        nextTurn();
        engine.run(() -> level.choose(true));
        engine.run(level::pass);
        assertTrue(level.heavyLeft(1));
        // Given back by the next game
        start(1);
        assertTrue(level.heavyLeft(0));
    }

    @Test
    void equalThrowsShareTheirPlace() {
        start(4);
        for (float strength : new float[]{0.4f, 1, 0.4f, 0.1f}) {
            throwIt(false, strength);
            nextTurn();
        }
        assertEquals(level.best(0), level.best(2));
        assertEquals(List.of(1, 0, 2, 3), level.ranking());
        assertEquals(1, level.place(1));
        assertEquals(2, level.place(0));
        assertEquals(2, level.place(2));
        assertEquals(4, level.place(3));
    }

    @Test
    void aTurnPassedCountsForZero() {
        start(2);
        engine.run(level::pass);
        assertEquals(EThrowPhase.LANDED, level.phase());
        assertTrue(level.isPassed());
        assertFalse(level.isNewRecord());
        assertEquals(List.of(0f), level.distances(0));
        // Once: a throw that has landed is not passed
        engine.run(level::pass);
        assertEquals(List.of(0f), level.distances(0));
        nextTurn();
        assertEquals(1, level.player());
        assertFalse(level.isPassed());
    }

    // The winds and the ground of a game, all its turns passed
    private String drawn(long winds, long bumps) {
        level = level(new SeededRandom(winds), new SeededRandom(bumps));
        start(2);
        StringBuilder drawn = new StringBuilder();
        for (int x = 0; x < 100; x += 2)
            drawn.append(level.ground(x)).append(' ');
        while (!phases.is(EThrowPhase.RESULT)) {
            drawn.append(level.wind()).append(' ');
            engine.run(level::pass);
            nextTurn();
        }
        return drawn.toString();
    }

    @Test
    void theSeedsGiveTheWindsAndTheGround() {
        String game = drawn(5, 6);
        assertEquals(game, drawn(5, 6));
        assertNotEquals(game, drawn(7, 6));
        assertNotEquals(game, drawn(5, 7));
    }

    @Test
    void theGroundIsFlatThenBumpy() {
        start(1);
        assertEquals(0, level.ground(0));
        assertEquals(0, level.ground(-10));
        float highest = 0;
        for (float x = 0; x < 200; x += ThrowLevel.BUMP_WIDTH) {
            assertTrue(level.ground(x) >= 0 && level.ground(x) <= ThrowLevel.MAX_BUMP);
            highest = Math.max(highest, level.ground(x));
        }
        assertTrue(highest > 0.5f);
        assertTrue(throwIt(false, 1) > 20);
        assertEquals(level.ground(level.x()), level.height());
    }

    @Test
    void nothingMovesInAPause() {
        start(1);
        engine.run(() -> level.choose(false));
        engine.player(0).hold(ActionId.THROW);
        ticks(2);
        level.setStrength(1);
        engine.player(0).release(ActionId.THROW);
        ticks(10);
        assertEquals(EThrowPhase.FLIGHT, level.phase());
        engine.run(() -> engine.engine().time().game().pause());
        // The pause acts from the next tick on
        ticks(1);
        String trace = level.trace();
        ticks(200);
        assertEquals(trace, level.trace());
        engine.run(() -> engine.engine().time().game().resume());
        until(EThrowPhase.LANDED);
    }

    // The key that chose the projectile is still held, then let go: neither charges nor throws
    @Test
    void onlyAPressOfTheAimCharges() {
        start(1);
        engine.player(0).hold(ActionId.THROW);
        ticks(1);
        engine.run(() -> level.choose(false));
        ticks(20);
        assertFalse(level.isCharging());
        engine.player(0).release(ActionId.THROW);
        ticks(5);
        assertEquals(EThrowPhase.AIM, level.phase());
        engine.player(0).hold(ActionId.THROW);
        ticks(2);
        assertTrue(level.isCharging());
    }

    @Test
    void aChargeForgottenDoesNotThrow() {
        start(1);
        engine.run(() -> level.choose(false));
        engine.player(0).hold(ActionId.THROW);
        ticks(2);
        level.setStrength(0.7f);
        engine.run(level::cancelCharge);
        assertEquals(0, level.strength());
        level.setStrength(0.7f);
        assertEquals(0, level.strength(), "no strength out of a charge");
        engine.player(0).release(ActionId.THROW);
        ticks(5);
        assertEquals(EThrowPhase.AIM, level.phase());
    }

    @Test
    void theGameIsLeftAtAnyTime() {
        start(2);
        engine.run(() -> level.choose(true));
        engine.run(level::toMenu);
        ticks(300);
        assertEquals(EThrowPhase.MENU, level.phase());
        assertThrows(IllegalArgumentException.class, () -> level.start(0));
        assertThrows(IllegalArgumentException.class, () -> level.start(ThrowLevel.MAX_PLAYERS + 1));
    }
}
