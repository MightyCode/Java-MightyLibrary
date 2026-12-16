package io.github.mightycode.mightylib.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TimerTest {
    // Half a second per update
    private static final float FRAME = 0.5f;

    private final Timer timer = new Timer();

    @Test
    void aNewTimerIsNotStartedAndDoesNotAdvance() {
        assertFalse(timer.isStarted());
        timer.update(FRAME);
        assertEquals(0f, timer.getElapsedTime());
        assertFalse(timer.isFinished());
    }

    @Test
    void startedTimerAdvancesByTheFrameDurationUntilItsAimedTime() {
        timer.start(2f);
        assertTrue(timer.isStarted());
        assertEquals(2f, timer.getAimedTime());

        timer.update(FRAME);
        timer.update(FRAME);
        timer.update(FRAME);
        assertEquals(1.5f, timer.getElapsedTime(), 1e-6);
        assertFalse(timer.isFinished());

        timer.update(FRAME);
        assertEquals(2f, timer.getElapsedTime(), 1e-6);
        assertTrue(timer.isFinished());
    }

    @Test
    void elapsedTimeIsCappedByDefaultAndStopsAdvancingOnceFinished() {
        timer.start(0.75f);

        timer.update(FRAME);
        timer.update(FRAME);
        assertEquals(0.75f, timer.getElapsedTime(), 1e-6, "1 s elapsed, capped to the aimed time");
        timer.update(FRAME);
        assertEquals(0.75f, timer.getElapsedTime(), 1e-6);
    }

    @Test
    void withoutTheCapTheOvershootIsKept() {
        timer.setElapsedTimeCapped(false);
        timer.start(0.75f);

        timer.update(FRAME);
        timer.update(FRAME);

        assertEquals(1f, timer.getElapsedTime(), 1e-6);
        assertTrue(timer.isFinished());
    }

    @Test
    void stoppedTimerKeepsItsTimeUntilRestarted() {
        timer.start(10f);
        timer.update(FRAME);

        timer.stop();
        assertTrue(timer.isStopped());
        timer.update(FRAME);
        assertEquals(0.5f, timer.getElapsedTime(), 1e-6);

        timer.restart();
        timer.update(FRAME);
        assertEquals(1f, timer.getElapsedTime(), 1e-6);
    }

    @Test
    void resetStartBeginsAgain() {
        timer.start(1f);
        timer.update(FRAME);
        timer.update(FRAME);
        assertTrue(timer.isFinished());

        timer.resetStart();

        assertFalse(timer.isFinished());
        assertEquals(0f, timer.getElapsedTime());
        assertTrue(timer.isStarted());
    }

    @Test
    void resetStopLeavesTheTimerStoppedAndNotStarted() {
        timer.start(1f);
        timer.update(FRAME);

        timer.resetStop();

        assertFalse(timer.isStarted());
        assertTrue(timer.isStopped());
        assertEquals(0f, timer.getElapsedTime());
        timer.update(FRAME);
        assertEquals(0f, timer.getElapsedTime());
    }

    @Test
    void timeCanBeForced() {
        timer.start(10f);
        timer.forceTime(3f);
        assertEquals(3f, timer.getElapsedTime());
    }

    @Test
    void randomTimeStaysInsideTheDuration() {
        timer.start(4f);
        for (int i = 0; i < 100; ++i) {
            timer.forceRandomTime();
            assertTrue(timer.getElapsedTime() >= 0f && timer.getElapsedTime() < 4f);
        }
    }

    @Test
    void aTimerAimingAtZeroFinishesAtTheFirstUpdate() {
        timer.start(0f);
        timer.update(FRAME);
        assertTrue(timer.isFinished());
    }
}
