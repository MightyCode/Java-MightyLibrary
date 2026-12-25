package io.github.mightycode.mightylib.main.utils;

import io.github.mightycode.mightylib.registry.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// A clock of the game moved by hand: one tick = 20 ms of real time, the cap at 4 ticks
class ClockTest {
    private static final long TICK = 20_000_000L;
    private static final float TICK_SECONDS = 0.02f;
    private static final float CAP = 0.08f;

    private static final Identifier MENU = Identifier.of("game", "menu");
    private static final Identifier PAD_LOST = Identifier.of("game", "pad_lost");

    private final Clock game = new Clock(null);

    private void tick() {
        game.advance(TICK, CAP, TICK_SECONDS);
    }

    @Test
    void aRunningClockMovesWithTheRealTime() {
        assertTrue(game.isRunning());
        assertFalse(game.advanced());
        tick();
        tick();
        assertEquals(TICK_SECONDS, game.delta(), 1e-6);
        assertTrue(game.advanced());
        assertEquals(0.04, game.now(), 1e-6);
    }

    // The tick already moved keeps its delta: the key that pauses does not stop the tick in which it was pressed
    @Test
    void aPauseStopsTheClockFromTheNextTick() {
        tick();
        game.pause();
        assertTrue(game.isPaused());
        assertFalse(game.isRunning());
        assertEquals(TICK_SECONDS, game.delta(), 1e-6);

        tick();
        tick();
        assertEquals(0f, game.delta());
        assertFalse(game.advanced());
        assertEquals(0.02, game.now(), 1e-6);

        game.resume();
        assertEquals(0f, game.delta());
        tick();
        assertEquals(TICK_SECONDS, game.delta(), 1e-6);
        assertEquals(0.04, game.now(), 1e-6);
    }

    // A menu opened over a lost gamepad: the first that lifts its pause does not lift the other
    @Test
    void pausesOfDifferentNamesAddUp() {
        game.pause(PAD_LOST);
        game.pause(MENU);
        game.pause();
        assertEquals(List.of(PAD_LOST, MENU, Clock.DEFAULT_PAUSE), game.pauses());

        game.resume(PAD_LOST);
        assertFalse(game.isPausedBy(PAD_LOST));
        assertTrue(game.isPausedBy(MENU));
        game.resume();
        assertTrue(game.isPaused());
        tick();
        assertFalse(game.advanced());

        game.resume(MENU);
        assertFalse(game.isPaused());
        tick();
        assertTrue(game.advanced());
    }

    // A pause asked at each tick is one pause; a name that does not pause lifts nothing
    @Test
    void aPauseAskedTwiceIsLiftedOnce() {
        game.pause(MENU);
        game.pause(MENU);
        game.resume(PAD_LOST);
        game.resume();
        assertEquals(List.of(MENU), game.pauses());
        game.resume(Identifier.of("game", "menu"));
        assertFalse(game.isPaused());
        assertThrows(NullPointerException.class, () -> game.pause(null));
        assertThrows(NullPointerException.class, () -> game.resume(null));
    }

    @Test
    void everyPauseLiftedAtOnceLeavesTheOneOfTheParent() {
        Clock child = game.child();
        game.pause(MENU);
        child.pause();
        child.pause(PAD_LOST);
        assertFalse(child.isPausedBy(MENU), "the pause of its parent is not its own");
        child.resumeAll();
        assertTrue(child.pauses().isEmpty());
        assertTrue(child.isPaused());
        game.resumeAll();
        assertFalse(child.isPaused());
    }

    @Test
    void theStepsLeftStayWhileAPauseIsLeft() {
        game.pause(MENU);
        game.pause(PAD_LOST);
        game.step(3);
        game.resume(MENU);
        assertEquals(3, game.stepsLeft());
        tick();
        assertTrue(game.advanced());
        game.resume(PAD_LOST);
        assertEquals(0, game.stepsLeft());

        game.pause(MENU);
        game.step(2);
        game.resumeAll();
        assertEquals(0, game.stepsLeft());
    }

    @Test
    void theScaleMultipliesTheDelta() {
        game.setScale(0.5f);
        assertEquals(0.5f, game.scale());
        tick();
        assertEquals(0.01f, game.delta(), 1e-6);

        game.setScale(2);
        tick();
        assertEquals(0.04f, game.delta(), 1e-6);

        // Stopped without a pause: not moved, but running
        game.setScale(0);
        tick();
        assertFalse(game.advanced());
        assertTrue(game.isRunning());
    }

    @Test
    void aScaleMustBePositiveAndFinite() {
        assertThrows(IllegalArgumentException.class, () -> game.setScale(-1));
        assertThrows(IllegalArgumentException.class, () -> game.setScale(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> game.setScale(Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> game.freeze(-0.1f));
        assertThrows(IllegalArgumentException.class, () -> game.freeze(Float.NaN));
        assertEquals(1f, game.scale());
    }

    // A long tick (a hitch) moves the game by the cap at most, then by the scale
    @Test
    void theDeltaIsCappedBeforeTheScale() {
        game.setScale(0.5f);
        game.advance(10 * TICK, CAP, TICK_SECONDS);
        assertEquals(0.04f, game.delta(), 1e-6);
    }

    @Test
    void aFreezeStopsTheClockForItsRealDuration() {
        game.freeze(0.06f);
        assertTrue(game.isFrozen());
        assertFalse(game.isRunning());
        // Not a pause: what follows the pause (sounds, rumble) goes on
        assertFalse(game.isPaused());
        assertEquals(0.06f, game.freezeLeft(), 1e-6);

        tick();
        tick();
        tick();
        assertEquals(0, game.now(), 1e-9);
        assertFalse(game.isFrozen());
        assertEquals(0f, game.freezeLeft());

        tick();
        assertEquals(TICK_SECONDS, game.delta(), 1e-6);
    }

    // Counted in real time: a slowed game is not frozen longer
    @Test
    void aFreezeIsCountedInRealTimeWhateverTheScale() {
        game.setScale(0.25f);
        game.freeze(0.04f);
        tick();
        tick();
        tick();
        assertEquals(0.005f, game.delta(), 1e-6);
    }

    // Two hits close together: the stop that ends the latest wins, they do not add up
    @Test
    void overlappingFreezesKeepTheLongest() {
        game.freeze(0.06f);
        tick();
        game.freeze(0.02f);
        assertEquals(0.04f, game.freezeLeft(), 1e-6);
        game.freeze(0.1f);
        assertEquals(0.1f, game.freezeLeft(), 1e-6);
    }

    // The freeze ends in the middle of a tick: the rest of the tick moves
    @Test
    void aFreezeThatEndsDuringATickMovesTheRest() {
        game.freeze(0.015f);
        tick();
        assertEquals(0.005f, game.delta(), 1e-6);
        assertFalse(game.isFrozen());
    }

    // A freeze that ends in a tick longer than the cap (a hitch): the rest of the tick moves up to the cap, not the
    // share of the capped delta
    @Test
    void aFreezeThatEndsDuringALongTickMovesTheRestUpToTheCap() {
        Clock child = game.child();
        game.freeze(0.5f);
        game.advance(1_000_000_000L, CAP, TICK_SECONDS);
        assertEquals(CAP, game.delta(), 1e-6);
        assertEquals(CAP, child.delta(), 1e-6);

        game.freeze(0.98f);
        game.advance(1_000_000_000L, CAP, TICK_SECONDS);
        assertEquals(0.02f, game.delta(), 1e-6);
    }

    @Test
    void aFreezeCanBeEnded() {
        game.freeze(1);
        game.unfreeze();
        assertFalse(game.isFrozen());
        tick();
        assertTrue(game.advanced());
    }

    @Test
    void aFreezeIsCountedDuringAPause() {
        game.pause();
        game.freeze(0.04f);
        tick();
        tick();
        game.resume();
        tick();
        assertEquals(TICK_SECONDS, game.delta(), 1e-6);
    }

    @Test
    void aChildFollowsThePauseTheFreezeAndTheScaleOfItsParent() {
        Clock child = game.child();
        child.setScale(0.5f);
        game.setScale(2);
        tick();
        assertEquals(0.02f, child.delta(), 1e-6);

        game.pause();
        assertTrue(child.isPaused());
        tick();
        assertFalse(child.advanced());
        game.resume();

        game.freeze(0.02f);
        assertTrue(child.isFrozen());
        assertEquals(0f, child.freezeLeft());
        tick();
        assertFalse(child.advanced());

        tick();
        assertEquals(0.02f, child.delta(), 1e-6);
        assertEquals(0.04, child.now(), 1e-6);
    }

    // A world paused alone: its clock stops, the game goes on
    @Test
    void thePauseOfAChildLeavesItsParent() {
        Clock child = game.child();
        Clock grandChild = child.child();
        child.pause();
        tick();
        assertFalse(game.isPaused());
        assertTrue(game.advanced());
        assertFalse(child.advanced());
        assertTrue(grandChild.isPaused());
        assertFalse(grandChild.advanced());
    }

    @Test
    void aRestartSetsTheTimeOfTheClockAndItsChildrenToZero() {
        Clock child = game.child();
        game.pause();
        tick();
        game.resume();
        tick();
        game.restart();
        assertEquals(0, game.now());
        assertEquals(0, child.now());
        assertEquals(0f, child.delta());
    }

    // Tick by tick in a pause: each step moves by one tick, the clock stays paused
    @Test
    void aPausedClockStepsTickByTick() {
        Clock child = game.child();
        assertThrows(IllegalStateException.class, () -> game.step(1));
        game.pause();
        assertThrows(IllegalArgumentException.class, () -> game.step(0));
        game.setScale(0.5f);
        game.step(2);
        assertEquals(2, game.stepsLeft());

        tick();
        assertEquals(0.01f, game.delta(), 1e-6);
        assertEquals(0.01f, child.delta(), 1e-6);
        assertTrue(game.isPaused());
        tick();
        tick();
        assertFalse(game.advanced());
        assertEquals(0.02, game.now(), 1e-6);

        game.step(3);
        game.resume();
        assertEquals(0, game.stepsLeft());
    }

    // A manual source that goes back, a huge freeze: the clock never goes back nor overflows
    @Test
    void aSourceThatGoesBackOrAHugeFreezeAreHarmless() {
        tick();
        game.advance(-TICK, CAP, TICK_SECONDS);
        assertEquals(0f, game.delta());
        assertEquals(0.02, game.now(), 1e-6);
        game.freeze(Float.MAX_VALUE);
        // A day at most
        assertEquals(24 * 3600f, game.freezeLeft(), 1f);
    }

    // Outside of a frame (no time of the frame given to the root): 0 whatever its settings
    @Test
    void noTimeSinceTheAdvanceOutsideOfAFrame() {
        Clock child = game.child();
        tick();
        assertEquals(0f, game.sinceAdvance());
        assertEquals(0f, child.sinceAdvance());

        game.setFrameSeconds(0.01f);
        assertEquals(0.01f, game.sinceAdvance(), 1e-6f);
        assertEquals(0.01f, child.sinceAdvance(), 1e-6f);
        game.restart();
        assertEquals(0f, game.sinceAdvance(), "a restart ends the frame");
    }
}
