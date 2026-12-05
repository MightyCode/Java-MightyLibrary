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
        assertEquals(0, time.currentTime());
        assertEquals(0f, time.deltaTime());
        assertEquals(0f, time.sinceLastTick());

        now.addAndGet(SECOND / 4);
        assertEquals(0.25f, time.sinceLastTick(), 1e-6);
        // Not moved before the tick
        assertEquals(0, time.currentTime());
        tick();
        assertEquals(0.25f, time.deltaTime(), 1e-6);
        assertEquals(0.25, time.currentTime(), 1e-9);
        assertEquals(0f, time.sinceLastTick());

        // A tick without time passed
        tick();
        assertEquals(0f, time.deltaTime());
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

        assertEquals(0, time.currentTime());
        assertEquals(0f, time.deltaTime());
        other.addAndGet(SECOND / 2);
        tick();
        assertEquals(0.5f, time.deltaTime(), 1e-6);
        // Counted from the new clock as it was given
        assertEquals(0.5, time.currentTime(), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> time.setClock(null));
    }

    // The end of the setup: what passed before is not the duration of the first tick
    @Test
    void aRestartForgetsTheTimePassedBeforeIt() {
        now.addAndGet(5 * SECOND);
        tick();
        now.addAndGet(2 * SECOND);

        MainUtilsAccess.time().restart(time);

        assertEquals(0, time.currentTime());
        assertEquals(0f, time.deltaTime());
        assertEquals(0f, time.sinceLastTick());
        now.addAndGet(SECOND / 10);
        tick();
        assertEquals(0.1f, time.deltaTime(), 1e-6);
        // Counted from the restart
        assertEquals(0.1, time.currentTime(), 1e-9);
    }

    // The clock of the machine: nanoseconds since its own origin, often the boot, here a year of uptime
    @Test
    void theTimeStaysPreciseFarFromTheOriginOfTheClock() {
        AtomicLong clock = new AtomicLong(365L * 24 * 3600 * SECOND);
        GameTime far = MainUtilsAccess.time().create(clock::get, 1f / 50f);

        // Ten days of play, then one millisecond and one nanosecond
        clock.addAndGet(10L * 24 * 3600 * SECOND);
        MainUtilsAccess.time().tick(far);
        double tenDays = far.currentTime();
        assertEquals(10.0 * 24 * 3600, tenDays);

        clock.addAndGet(SECOND / 1000 + 1);
        MainUtilsAccess.time().tick(far);
        assertEquals(0.001000001, far.currentTime() - tenDays, 1e-9);
        // The delta stays a float (the difference is computed in nanoseconds, then converted)
        assertEquals(0.001f, far.deltaTime(), 1e-6);
    }

    @Test
    void twoTimesAreIndependent() {
        AtomicLong other = new AtomicLong(0);
        GameTime second = MainUtilsAccess.time().create(other::get, 1f / 60f);

        now.addAndGet(SECOND);
        tick();

        assertEquals(1f, time.deltaTime(), 1e-6);
        assertEquals(0f, second.deltaTime());
        assertEquals(1f / 60f, second.fixedDeltaTime());
    }

    // The test runs outside any engine
    @Test
    void theConveniencesNeedAnEngineOnTheThread() {
        assertThrows(IllegalStateException.class, GameTime::DeltaTime);
        assertThrows(IllegalStateException.class, GameTime::FixedDeltaTime);
        assertThrows(IllegalStateException.class, GameTime::CurrentTime);
        assertThrows(IllegalStateException.class, GameTime::SinceLastTick);
    }
}
