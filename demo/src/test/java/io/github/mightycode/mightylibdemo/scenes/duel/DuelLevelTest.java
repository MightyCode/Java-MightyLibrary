package io.github.mightycode.mightylibdemo.scenes.duel;

import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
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
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The rules of Duel2D without window: both players hold the same actions, each one drives their tank only
class DuelLevelTest {
    private final List<Integer> hits = new ArrayList<>();
    private TestEngine engine;
    private int ticksPerSecond;
    private Phases<EDuelPhase> phases;
    private DuelLevel level;

    @BeforeEach
    void setUp() {
        engine = MightyTest.headless(new DemoTestConfig().get()).start();
        ticksPerSecond = Math.round(1 / engine.engine().time().fixedDeltaTime());
        engine.run(() -> engine.resources().loadBatch(DuelLevel.BATCH));
        engine.loadUntilDone();
        phases = new Phases<>(EDuelPhase.class);
        level = engine.supply(() -> new DuelLevel(phases,
                engine.resources().getResource(AnimationSetData.class, DuelLevel.BURSTS),
                engine.player(0).inputs(), engine.player(1).inputs(),
                engine.engine().random().game(), engine.engine().random().effects()));
        level.setHitListener(hits::add);
    }

    @AfterEach
    void tearDown() {
        engine.run(level::close);
        engine.close();
    }

    // As the engine moves a scene: its phases when the time of the game advances, then its update
    private void ticks(int count) {
        for (int i = 0; i < count; ++i) {
            engine.step();
            engine.run(() -> {
                if (engine.engine().time().game().advanced())
                    phases.update(GameTime.DeltaTime());
                level.update();
            });
        }
    }

    private void seconds(double seconds) {
        ticks((int) Math.round(seconds * ticksPerSecond));
    }

    // Ticks until this is true, a failure after ten seconds
    private int until(BooleanSupplier condition, String what) {
        for (int i = 0; i < 10 * ticksPerSecond; ++i) {
            if (condition.getAsBoolean())
                return i;
            ticks(1);
        }
        throw new AssertionError("Never: " + what + ", phase " + phases.current());
    }

    private void fight() {
        engine.run(level::start);
        until(() -> phases.is(EDuelPhase.FIGHT), "the fight");
    }

    private int count(Class<? extends Entity> type) {
        return level.world().count(type);
    }

    private int effects() {
        int effects = 0;
        for (Entity entity : level.world().entities()) {
            if (entity.component(AnimationComponent.class) != null)
                ++effects;
        }
        return effects;
    }

    @Test
    void thePhasesFollowOneAnother() {
        seconds(1);
        assertTrue(phases.is(EDuelPhase.WAITING));
        assertEquals("Press fire to join", level.message());

        engine.run(level::start);
        assertTrue(phases.is(EDuelPhase.COUNTDOWN));
        List<String> shown = new ArrayList<>();
        int countdown = 0;
        while (phases.is(EDuelPhase.COUNTDOWN) && countdown < 10 * ticksPerSecond) {
            ticks(1);
            ++countdown;
            if (!level.message().isEmpty() && !shown.contains(level.message()))
                shown.add(level.message());
        }
        assertEquals(List.of("3", "2", "1"), shown);
        assertEquals(DuelLevel.COUNTDOWN_SECONDS * ticksPerSecond, countdown, 2);
        assertTrue(phases.is(EDuelPhase.FIGHT));

        // Started once: a call during the fight changes nothing
        engine.run(level::start);
        assertTrue(phases.is(EDuelPhase.FIGHT));

        engine.player(0).hold("duel_fire");
        until(() -> phases.is(EDuelPhase.RESULT), "the result");
        engine.player(0).release("duel_fire");
        int result = until(() -> phases.is(EDuelPhase.COUNTDOWN), "the next round");
        assertEquals(DuelLevel.RESULT_SECONDS * ticksPerSecond, result, 2);
    }

    @Test
    void aPlayerDrivesTheirTankOnly() {
        fight();
        float leftX = level.tank(0).x(), leftY = level.tank(0).y();
        float rightX = level.tank(1).x(), rightY = level.tank(1).y();
        engine.player(1).hold("duel_up").hold("duel_left");
        ticks(10);
        assertEquals(leftX, level.tank(0).x());
        assertEquals(leftY, level.tank(0).y());
        assertTrue(level.tank(1).x() < rightX);
        assertTrue(level.tank(1).y() < rightY);
        float diagonal = (float) Math.hypot(level.tank(1).x() - rightX, level.tank(1).y() - rightY);
        engine.player(1).release("duel_up").release("duel_left");

        engine.player(0).hold("duel_right");
        ticks(10);
        assertEquals(diagonal, level.tank(0).x() - leftX, 1e-3f, "not faster in diagonal");
        assertEquals(leftY, level.tank(0).y());
    }

    @Test
    void theTanksDoNothingOutOfTheFight() {
        float x = level.tank(0).x();
        engine.player(0).hold("duel_right").hold("duel_fire");
        seconds(1);
        engine.run(level::start);
        seconds(1);
        assertTrue(phases.is(EDuelPhase.COUNTDOWN));
        assertEquals(x, level.tank(0).x());
        assertEquals(0, count(DuelShell.class));
    }

    @Test
    void aTankStaysInItsHalf() {
        fight();
        engine.player(0).hold("duel_right").hold("duel_down");
        engine.player(1).hold("duel_left").hold("duel_up");
        seconds(4);
        assertEquals(DuelLevel.WIDTH / 2 - DuelTank.SIZE, level.tank(0).x(), 1e-4f);
        assertEquals(DuelLevel.HEIGHT - DuelTank.SIZE, level.tank(0).y(), 1e-4f);
        assertEquals(DuelLevel.WIDTH / 2, level.tank(1).x(), 1e-4f);
        assertEquals(DuelLevel.TOP, level.tank(1).y(), 1e-4f);

        engine.releaseInputs();
        engine.player(0).hold("duel_left");
        engine.player(1).hold("duel_right");
        seconds(4);
        assertEquals(0, level.tank(0).x(), 1e-4f);
        assertEquals(DuelLevel.WIDTH - DuelTank.SIZE, level.tank(1).x(), 1e-4f);
    }

    @Test
    void theFireHeldShootsAtEachReload() {
        fight();
        engine.player(0).hold("duel_fire");
        ticks(1);
        assertEquals(1, count(DuelShell.class));
        assertTrue(level.tank(0).reload() < 1);
        seconds(DuelTank.RELOAD_SECONDS - 0.1);
        assertEquals(1, count(DuelShell.class));
        seconds(0.2);
        assertEquals(2, count(DuelShell.class));
    }

    @Test
    void aShellHitsOnceThenLeavesWithABurst() {
        fight();
        engine.player(0).press("duel_fire", 1);
        until(() -> !hits.isEmpty(), "a hit");
        assertEquals(List.of(1), hits, "the other tank, not the one that shot");
        assertEquals(DuelTank.LIVES - 1, level.tank(1).lives());
        assertEquals(DuelTank.LIVES, level.tank(0).lives());
        assertEquals(0, count(DuelShell.class));
        assertEquals(1, effects());

        seconds(1);
        assertEquals(List.of(1), hits);
        assertEquals(0, effects(), "gone at the end of its clip");
    }

    @Test
    void aShellThatMissesLeavesTheField() {
        fight();
        // Away from the closest side of the field: far enough from the shell wherever the round starts
        boolean low = level.tank(1).y() > (DuelLevel.TOP + DuelLevel.HEIGHT) / 2;
        engine.player(1).hold(low ? "duel_up" : "duel_down");
        seconds(1);
        engine.player(0).press("duel_fire", 1);
        ticks(1);
        assertEquals(1, count(DuelShell.class));
        seconds(2);
        assertEquals(0, count(DuelShell.class));
        assertEquals(List.of(), hits);
        assertEquals(0, effects());
    }

    @Test
    void theLastLifeEndsTheRoundThenAnotherOneStarts() {
        fight();
        engine.player(0).hold("duel_fire").hold("duel_down");
        engine.player(1).hold("duel_down");
        until(() -> phases.is(EDuelPhase.RESULT), "the result");
        assertEquals(List.of(1, 1, 1), hits);
        assertTrue(level.tank(1).isDestroyed());
        assertEquals("Player 1 wins the round", level.message());
        assertEquals(1, level.score(0));
        assertEquals(0, level.score(1));
        assertEquals(0, count(DuelShell.class), "no shell goes on after the round");

        // The bursts of the tank, one after the other
        int most = 0;
        for (int i = 0; i < ticksPerSecond; ++i) {
            ticks(1);
            most = Math.max(most, effects());
        }
        assertTrue(most > 1, "bursts at once: " + most);
        engine.releaseInputs();

        until(() -> phases.is(EDuelPhase.COUNTDOWN), "the next round");
        assertEquals(DuelTank.LIVES, level.tank(1).lives());
        assertEquals(level.tank(0).y(), level.tank(1).y());
        assertEquals(1, level.score(0));
        assertEquals(0, count(DuelShell.class));
        assertEquals(0, effects());
    }

    // What two rounds give, player 1 moving and shooting, player 2 moving
    private List<String> twoRounds(boolean moreEffects) {
        List<String> told = new ArrayList<>();
        engine.run(level::start);
        for (int round = 0; round < 2; ++round) {
            until(() -> phases.is(EDuelPhase.FIGHT), "the fight");
            told.add("start " + level.tank(0).y());
            engine.player(0).hold("duel_fire").hold("duel_down");
            engine.player(1).hold("duel_down").hold("duel_left");
            for (int i = 0; i < 10 * ticksPerSecond && !phases.is(EDuelPhase.RESULT); ++i) {
                if (moreEffects)
                    engine.engine().random().effects().nextFloat();
                ticks(1);
                for (int side = 0; side < 2; ++side)
                    told.add(level.tank(side).x() + " " + level.tank(side).y() + " " + level.tank(side).lives());
            }
            told.add(level.score(0) + " - " + level.score(1));
            engine.releaseInputs();
        }
        return told;
    }

    // A new duel in a new engine, as at each test
    private void again() {
        tearDown();
        hits.clear();
        setUp();
    }

    @Test
    void theSameSeedAndTheSameInputsGiveTheSameDuel() {
        List<String> first = twoRounds(false);
        assertTrue(first.contains("2 - 0"), "the second round is played: " + first.get(first.size() - 1));
        again();
        assertEquals(first, twoRounds(false));
        again();
        assertEquals(first, twoRounds(true), "a draw for what is only seen changes nothing");
        again();
        engine.engine().random().setSeed(TestEngine.RANDOM_SEED + 1);
        assertNotEquals(first.get(0), twoRounds(false).get(0), "another height");
    }

    @Test
    void bothTanksDestroyedAtTheSameTickMakeADraw() {
        fight();
        engine.player(0).hold("duel_fire");
        engine.player(1).hold("duel_fire");
        until(() -> phases.is(EDuelPhase.RESULT), "the result");
        assertEquals(6, hits.size());
        assertEquals("Draw", level.message());
        assertEquals(0, level.score(0));
        assertEquals(0, level.score(1));
    }

    @Test
    void nothingMovesInAPause() {
        fight();
        engine.player(0).hold("duel_fire").hold("duel_up");
        seconds(0.2);
        assertEquals(1, count(DuelShell.class));
        float x = level.world().first(DuelShell.class).x();
        float y = level.tank(0).y();
        float reload = level.tank(0).reload();

        engine.run(() -> engine.engine().time().game().pause());
        seconds(3);
        assertEquals(1, count(DuelShell.class));
        assertEquals(x, level.world().first(DuelShell.class).x());
        assertEquals(y, level.tank(0).y());
        assertEquals(reload, level.tank(0).reload());

        engine.run(() -> engine.engine().time().game().resume());
        ticks(2);
        assertTrue(level.world().first(DuelShell.class).x() > x);
        assertFalse(level.tank(0).y() >= y);
        assertTrue(engine.player(0).inputs().getState(ActionId.DUEL_FIRE));
    }
}
