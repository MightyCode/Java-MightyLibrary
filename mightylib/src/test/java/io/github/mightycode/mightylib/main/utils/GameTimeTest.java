package io.github.mightycode.mightylib.main.utils;

import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

// The time of one engine, on a manual clock; the engine moves it by its access
class GameTimeTest {
    private static final long SECOND = 1_000_000_000L;

    private final AtomicLong now = new AtomicLong(10 * SECOND);
    private final GameTime time = MainUtilsAccess.time().create(now::get, 1f / 50f);

    private void tick() {
        MainUtilsAccess.time().tick(time);
    }

    @Test
    void theTimeStartsAtZeroAtItsCreationAndOnlyMovesWithTheClock() {
        assertEquals(0, time.realTime());
        assertEquals(0f, time.realDeltaTime());
        assertEquals(0f, time.sinceLastTick());

        now.addAndGet(SECOND / 4);
        assertEquals(0.25f, time.sinceLastTick(), 1e-6);
        // Not moved before the tick
        assertEquals(0, time.realTime());
        tick();
        assertEquals(0.25f, time.realDeltaTime(), 1e-6);
        assertEquals(0.25, time.realTime(), 1e-9);
        assertEquals(0f, time.sinceLastTick());

        // A tick without time passed
        tick();
        assertEquals(0f, time.realDeltaTime());
    }

    @Test
    void theDurationOfATickIsTheOneGivenThenTheOneSetByTheEngine() {
        assertEquals(1f / 50f, time.fixedDeltaTime());

        MainUtilsAccess.time().setFixedDeltaTime(time, 0.1f);
        assertEquals(0.1f, time.fixedDeltaTime());
    }

    @Test
    void anotherClockRestartsTheTimeFromIt() {
        now.addAndGet(SECOND);
        tick();

        AtomicLong other = new AtomicLong(3 * SECOND);
        time.setClock(other::get);

        assertEquals(0, time.realTime());
        assertEquals(0f, time.realDeltaTime());
        other.addAndGet(SECOND / 2);
        tick();
        assertEquals(0.5f, time.realDeltaTime(), 1e-6);
        // Counted from the new clock as it was given
        assertEquals(0.5, time.realTime(), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> time.setClock(null));
    }

    // The end of the setup: what passed before is not the duration of the first tick
    @Test
    void aRestartForgetsTheTimePassedBeforeIt() {
        now.addAndGet(5 * SECOND);
        tick();
        now.addAndGet(2 * SECOND);

        MainUtilsAccess.time().restart(time);

        assertEquals(0, time.realTime());
        assertEquals(0f, time.realDeltaTime());
        assertEquals(0f, time.sinceLastTick());
        now.addAndGet(SECOND / 10);
        tick();
        assertEquals(0.1f, time.realDeltaTime(), 1e-6);
        // Counted from the restart
        assertEquals(0.1, time.realTime(), 1e-9);
    }

    // The clock of the machine: nanoseconds since its own origin, often the boot, here a year of uptime
    @Test
    void theTimeStaysPreciseFarFromTheOriginOfTheClock() {
        AtomicLong clock = new AtomicLong(365L * 24 * 3600 * SECOND);
        GameTime far = MainUtilsAccess.time().create(clock::get, 1f / 50f);

        // Ten days of play, then one millisecond and one nanosecond
        clock.addAndGet(10L * 24 * 3600 * SECOND);
        MainUtilsAccess.time().tick(far);
        double tenDays = far.realTime();
        assertEquals(10.0 * 24 * 3600, tenDays);

        clock.addAndGet(SECOND / 1000 + 1);
        MainUtilsAccess.time().tick(far);
        assertEquals(0.001000001, far.realTime() - tenDays, 1e-9);
        // The delta stays a float (the difference is computed in nanoseconds, then converted)
        assertEquals(0.001f, far.realDeltaTime(), 1e-6);
    }

    @Test
    void twoTimesAreIndependent() {
        AtomicLong other = new AtomicLong(0);
        GameTime second = MainUtilsAccess.time().create(other::get, 1f / 60f);

        now.addAndGet(SECOND);
        tick();

        assertEquals(1f, time.realDeltaTime(), 1e-6);
        assertEquals(0f, second.realDeltaTime());
        assertEquals(1f / 60f, second.fixedDeltaTime());
    }

    // Without a setting, the game is the real time, until the cap
    @Test
    void theGameFollowsTheRealTimeCappedToFourTicks() {
        now.addAndGet(SECOND / 50);
        tick();
        assertEquals(time.realDeltaTime(), time.deltaTime());
        assertSame(time.game(), time.game());
        assertEquals(time.realDeltaTime(), time.real().delta());
        assertEquals(time.realTime(), time.real().now());

        // A hitch of one second: the game moves by 4 ticks, the real time stays exact
        assertEquals(4f / 50f, time.maxGameDelta(), 1e-6);
        now.addAndGet(SECOND);
        tick();
        assertEquals(1f, time.realDeltaTime(), 1e-6);
        assertEquals(0.08f, time.deltaTime(), 1e-6);
        assertEquals(0.1, time.currentTime(), 1e-6);
        assertEquals(1.02, time.realTime(), 1e-6);

        MainUtilsAccess.time().setMaxGameDelta(time, 0.5f);
        now.addAndGet(SECOND);
        tick();
        assertEquals(0.5f, time.deltaTime(), 1e-6);
    }

    // The real clock is never paused: what reads it keeps moving
    @Test
    void thePauseOfTheGameLeavesTheRealTime() {
        time.game().pause();
        now.addAndGet(SECOND / 50);
        tick();
        assertEquals(0f, time.deltaTime());
        assertFalse(time.game().advanced());
        assertEquals(0.02f, time.realDeltaTime(), 1e-6);
        assertTrue(time.real().advanced());
        assertTrue(time.real().isRunning());
        assertEquals(1f, time.real().scale());
        assertFalse(time.real() instanceof Clock);
    }

    @Test
    void aRestartStartsTheGameAgainWithItsSettings() {
        time.game().setScale(0.5f);
        now.addAndGet(SECOND / 50);
        tick();
        MainUtilsAccess.time().restart(time);
        assertEquals(0, time.currentTime());
        assertEquals(0f, time.deltaTime());
        assertEquals(0.5f, time.game().scale());
    }

    // The test runs outside any engine
    @Test
    void theConveniencesNeedAnEngineOnTheThread() {
        assertThrows(IllegalStateException.class, GameTime::DeltaTime);
        assertThrows(IllegalStateException.class, GameTime::FixedDeltaTime);
        assertThrows(IllegalStateException.class, GameTime::CurrentTime);
        assertThrows(IllegalStateException.class, GameTime::SinceLastTick);
        assertThrows(IllegalStateException.class, GameTime::RealDeltaTime);
        assertThrows(IllegalStateException.class, GameTime::RealTime);
    }

    // A manual source that goes back: the real time waits for it, never a negative delta
    @Test
    void aSourceThatGoesBackNeverMovesTheRealTimeBackward() {
        now.addAndGet(SECOND);
        tick();
        now.addAndGet(-SECOND / 2);
        assertEquals(0f, time.sinceLastTick());
        tick();
        assertEquals(0f, time.realDeltaTime());
        assertEquals(1, time.realTime(), 1e-9);
        assertEquals(0f, time.deltaTime());

        // Back to where it was, then on
        now.addAndGet(SECOND / 2 + SECOND / 4);
        tick();
        assertEquals(0.25f, time.realDeltaTime(), 1e-6);
        assertEquals(1.25, time.realTime(), 1e-9);
    }

    private void beginFrame(boolean interpolate) {
        MainUtilsAccess.time().beginFrame(time, interpolate);
    }

    private void endFrame() {
        MainUtilsAccess.time().endFrame(time);
    }

    // The real time since the last tick, kept at the start of the frame: the same value for the whole frame
    @Test
    void aFrameKeepsTheTimeSinceTheLastTick() {
        now.addAndGet(SECOND / 50);
        tick();
        now.addAndGet(SECOND / 200);
        beginFrame(true);
        now.addAndGet(SECOND / 200);
        assertTrue(time.isInterpolating());
        assertEquals(0.25f, time.tickFraction(), 1e-5f, "a quarter of a tick, read at the start of the frame");
        assertEquals(0.005f, time.real().sinceAdvance(), 1e-6f);
        assertEquals(0.005f, time.game().sinceAdvance(), 1e-6f);
        assertEquals(0.01f, time.sinceLastTick(), 1e-6f, "read from the source now");

        endFrame();
        assertFalse(time.isInterpolating());
        assertEquals(1f, time.tickFraction(), "the state of the tick outside of a frame");
        assertEquals(0f, time.real().sinceAdvance());
        assertEquals(0f, time.game().sinceAdvance());
    }

    @Test
    void theTickFractionIsBoundedAndTheTickEndsTheFrame() {
        tick();
        now.addAndGet(SECOND);
        beginFrame(true);
        assertEquals(1f, time.tickFraction(), "a late frame");
        assertEquals(time.maxGameDelta(), time.game().sinceAdvance(), 1e-6f, "capped as the delta of the game");
        assertEquals(1f, time.real().sinceAdvance(), 1e-6f, "the real time is not capped");

        tick();
        assertFalse(time.isInterpolating(), "a tick is outside of a frame");
        assertEquals(0f, time.game().sinceAdvance());
    }

    // Off (EngineConfig.setInterpolation, the tweak): the state of the tick, the time of the frame still measured
    @Test
    void aFrameWithoutInterpolationDrawsTheStateOfTheTick() {
        tick();
        now.addAndGet(SECOND / 100);
        beginFrame(false);
        assertFalse(time.isInterpolating());
        assertEquals(1f, time.tickFraction());
        assertEquals(0.01f, time.game().sinceAdvance(), 1e-6f);
    }

    // The time of the game since its advance: scaled with its children, 0 in a pause or a freeze
    @Test
    void theTimeOfTheGameSinceItsAdvanceFollowsItsSettings() {
        Clock child = time.game().child();
        child.setScale(0.5f);
        time.game().setScale(0.5f);
        tick();
        now.addAndGet(SECOND / 100);
        beginFrame(true);
        assertEquals(0.005f, time.game().sinceAdvance(), 1e-6f);
        assertEquals(0.0025f, child.sinceAdvance(), 1e-6f, "the scales of its parent and its own");

        child.pause();
        assertEquals(0f, child.sinceAdvance());
        child.resume();
        time.game().freeze(1f);
        assertEquals(0f, time.game().sinceAdvance());
        assertEquals(0f, child.sinceAdvance(), "frozen with its parent");
        time.game().unfreeze();
        time.game().pause();
        assertEquals(0f, child.sinceAdvance(), "paused with its parent");
        assertEquals(0.01f, time.real().sinceAdvance(), 1e-6f, "the real time goes on");
    }

    // Without the engine of the thread, nothing measures the frame (with it: DrawnValueTest)
    @Test
    void aClockOfTheGameGivesNoTimeSinceItsAdvanceWithoutEngine() {
        IClock replay = new IClock() {
            @Override public float delta() { return 0.02f; }
            @Override public double now() { return 1; }
            @Override public float scale() { return 1; }
            @Override public boolean isPaused() { return false; }
            @Override public boolean isFrozen() { return false; }
        };
        assertEquals(0f, replay.sinceAdvance());
    }

    @Test
    void theTicksMovedByAClockAreItsDeltaOverTheOneOfTheGameAtTheNormalSpeed() {
        Clock game = time.game();
        Clock slow = game.child();
        slow.setScale(0.5f);
        assertEquals(1.0, time.ticksMoved(game), "a tick without real time (the first): one");

        now.addAndGet(SECOND / 50 + SECOND / 200);
        tick();
        assertEquals(1.0, time.ticksMoved(game), 1e-6, "a tick a bit long: one");
        assertEquals(0.5, time.ticksMoved(slow), 1e-6, "a child at half speed: half a tick");

        now.addAndGet(2 * SECOND);
        tick();
        assertEquals(1.0, time.ticksMoved(game), 1e-6, "a hiccup, the game capped: one");
        assertEquals(2f / time.maxGameDelta(), time.ticksMoved(time.real()), 1e-3, "the real clock: all of it");

        game.pause();
        now.addAndGet(SECOND / 50);
        tick();
        assertEquals(0.0, time.ticksMoved(game));
        assertEquals(0.0, time.ticksMoved(slow), "paused with its parent");
        game.resume();

        game.freeze(1.5f / 50f);
        now.addAndGet(SECOND / 50);
        tick();
        assertEquals(0.0, time.ticksMoved(game), "frozen");
        now.addAndGet(SECOND / 50);
        tick();
        assertEquals(0.5, time.ticksMoved(game), 1e-4, "the half of the tick left after the freeze");
    }
}
