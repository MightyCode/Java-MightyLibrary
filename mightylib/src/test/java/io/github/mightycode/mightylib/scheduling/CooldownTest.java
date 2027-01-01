package io.github.mightycode.mightylib.scheduling;

import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.ManualClock;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

// The times are sums of powers of two: exact
class CooldownTest {
    private final ManualClock clock = new ManualClock().tick(10);
    private final Cooldown cooldown = new Cooldown(2, clock);

    @Test
    void readyAtFirst() {
        assertTrue(cooldown.isReady());
        assertEquals(0, cooldown.remaining());
        assertEquals(1, cooldown.progress());
        assertEquals(2, cooldown.duration());
    }

    @Test
    void aUseIsRefusedDuringTheWait() {
        assertTrue(cooldown.tryUse());
        assertFalse(cooldown.tryUse(), "in the same tick");
        clock.tick(1.5f);
        assertFalse(cooldown.tryUse());
        clock.tick(0.5f);
        assertTrue(cooldown.isReady());
        assertTrue(cooldown.tryUse());
        assertFalse(cooldown.isReady());
    }

    @Test
    void theWaitIsReadAsSecondsAndAsProgress() {
        cooldown.start();
        assertEquals(2, cooldown.remaining());
        assertEquals(0, cooldown.progress());
        clock.tick(0.5f);
        assertEquals(1.5f, cooldown.remaining());
        assertEquals(0.25f, cooldown.progress());
        clock.tick(5);
        assertEquals(0, cooldown.remaining());
        assertEquals(1, cooldown.progress());
    }

    @Test
    void aStartBeginsTheWaitAgainAndAResetEndsIt() {
        cooldown.start();
        clock.tick(1);
        cooldown.start();
        assertEquals(2, cooldown.remaining());
        cooldown.reset();
        assertTrue(cooldown.isReady());
        assertEquals(1, cooldown.progress());
        assertEquals(0, cooldown.remaining());
    }

    @Test
    void aPauseOfTheClockStopsTheWait() {
        cooldown.start();
        clock.setPaused(true).tick(5);
        assertEquals(2, cooldown.remaining());
        clock.setPaused(false).tick(2);
        assertTrue(cooldown.isReady());
    }

    @Test
    void aSlowedClockMakesTheWaitLonger() {
        AtomicLong nanos = new AtomicLong();
        GameTime time = MainUtilsAccess.time().create(nanos::get, 1);
        Clock slow = time.game().child();
        slow.setScale(0.5f);
        MainUtilsAccess.time().tick(time);

        Cooldown ofTheGame = new Cooldown(2, time.game());
        Cooldown slowed = new Cooldown(2, slow);
        ofTheGame.start();
        slowed.start();
        nanos.addAndGet(2_000_000_000L);
        MainUtilsAccess.time().tick(time);
        assertTrue(ofTheGame.isReady());
        assertEquals(1, slowed.remaining(), 1e-6);
        assertEquals(0.5f, slowed.progress(), 1e-6);

        nanos.addAndGet(2_000_000_000L);
        MainUtilsAccess.time().tick(time);
        assertTrue(slowed.isReady());
    }

    @Test
    void anotherDurationCountsFromTheNextUse() {
        cooldown.start();
        cooldown.setDuration(4);
        assertEquals(2, cooldown.remaining());
        clock.tick(2);
        assertTrue(cooldown.tryUse());
        assertEquals(4, cooldown.remaining());
    }

    @Test
    void aReducedWaitAdvancesAsIfTheTimeHadPassed() {
        cooldown.start();
        cooldown.reduce(0.5f);
        assertEquals(1.5f, cooldown.remaining());
        assertEquals(0.25f, cooldown.progress());
        clock.tick(0.5f);
        cooldown.reduce(0.5f);
        assertEquals(0.5f, cooldown.remaining());
        assertEquals(0.75f, cooldown.progress());
        clock.tick(0.5f);
        assertTrue(cooldown.tryUse());
        assertEquals(2, cooldown.remaining(), "the next wait is whole");
        assertEquals(0, cooldown.progress());
    }

    @Test
    void reducedByMoreThanWhatIsLeftItIsReady() {
        cooldown.start();
        cooldown.reduce(5);
        assertTrue(cooldown.isReady());
        assertEquals(0, cooldown.remaining());
        assertEquals(1, cooldown.progress());
    }

    @Test
    void aReductionWhenReadyIsNotKeptForTheNextWait() {
        cooldown.reduce(1);
        assertTrue(cooldown.tryUse());
        assertEquals(2, cooldown.remaining());
        clock.tick(3);
        cooldown.reduce(1);
        assertTrue(cooldown.isReady());
        cooldown.start();
        assertEquals(2, cooldown.remaining());
    }

    @Test
    void withoutDurationItIsAlwaysReady() {
        cooldown.setDuration(0);
        assertTrue(cooldown.tryUse());
        assertTrue(cooldown.tryUse());
        assertEquals(1, cooldown.progress());
    }

    @Test
    void theDurationIsChecked() {
        for (float seconds : new float[]{-1, Float.NaN, Float.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> new Cooldown(seconds, clock));
            assertThrows(IllegalArgumentException.class, () -> cooldown.setDuration(seconds));
            assertThrows(IllegalArgumentException.class, () -> cooldown.reduce(seconds));
        }
        assertEquals(2, cooldown.duration());
        assertThrows(NullPointerException.class, () -> new Cooldown(1, null));
    }

    @Test
    void withoutEngineTheClockIsNeeded() {
        assertThrows(IllegalStateException.class, () -> new Cooldown(1));
    }
}
