package io.github.mightycode.mightylib.scheduling;

import io.github.mightycode.mightylib.main.utils.ManualClock;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.type.FloatTweening;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/*
 * A duration of a whole number of ticks ends at its last tick, whatever the rounding of the delta: 50 ticks of 0.02f
 * are 0.99999998 seconds. The deltas are those of the engine, a tick being a whole number of nanoseconds.
 */
class RoundDurationsTest {
    private final Scheduler scheduler = new Scheduler();
    private final List<String> calls = new ArrayList<>();
    private int tick;

    @BeforeEach
    void setUp() {
        tick = 0;
    }

    private static float delta(int tps) {
        return (float) (Math.round(1e9 / tps) / 1e9);
    }

    private void updateTicks(int count, float delta) {
        for (int i = 0; i < count; ++i) {
            ++tick;
            scheduler.update(delta);
        }
    }

    private Runnable call(String name) {
        return () -> calls.add(name + "@" + tick);
    }

    @ParameterizedTest
    @ValueSource(ints = {10, 20, 25, 30, 48, 50, 60, 64, 75, 90, 100, 120, 144, 165, 200, 240, 360, 1000})
    void aSecondIsTheTicksOfASecond(int tps) {
        scheduler.after(1, call("after"));
        scheduler.sequence().delay(1).run(call("delay")).start();
        scheduler.play(new FloatTweening().initTwoValue(1, 0f, 5f), value -> { }, call("tweening"));
        ScheduledAction every = scheduler.every(1, call("every"));

        updateTicks(tps, delta(tps));
        assertEquals(List.of("after@" + tps, "every@" + tps, "delay@" + tps, "tweening@" + tps), calls);

        calls.clear();
        updateTicks(tps, delta(tps));
        assertEquals(List.of("every@" + 2 * tps), calls);
        every.cancel();
    }

    @ParameterizedTest
    @ValueSource(ints = {30, 50, 60, 100, 144})
    void aLongWaitToo(int tps) {
        scheduler.after(600, call("ten minutes"));
        updateTicks(600 * tps, delta(tps));
        assertEquals(List.of("ten minutes@" + 600 * tps), calls);
    }

    @ParameterizedTest
    @ValueSource(ints = {30, 50, 60, 100, 144})
    void aCooldownIsReadyAtItsLastTickAndStaysSoInAPause(int tps) {
        ManualClock clock = new ManualClock();
        Cooldown cooldown = new Cooldown(1, clock);
        cooldown.start();
        for (int i = 1; i < tps; ++i)
            clock.tick(delta(tps));
        assertFalse(cooldown.isReady());
        assertTrue(cooldown.remaining() > 0);

        clock.tick(delta(tps));
        assertTrue(cooldown.isReady());
        assertEquals(0, cooldown.remaining());
        assertEquals(1, cooldown.progress());
        clock.setPaused(true).tick(1);
        assertTrue(cooldown.isReady());
    }

    // The time is just before that of both: the action asked for now comes first in the queue, it hides nothing
    @Test
    void anActionAskedForNowDoesNotDelayThoseDue() {
        scheduler.after(1, () -> {
            call("first").run();
            scheduler.after(0, call("asked"));
        });
        scheduler.after(1, call("second"));
        scheduler.every(0.5, call("every"));

        updateTicks(51, delta(50));
        assertEquals(List.of("every@25", "first@50", "second@50", "every@50", "asked@51"), calls);
    }

    @Test
    void aTweeningThatComesBackTurnsAtItsLastTickAndALoopKeepsItsRhythm() {
        FloatTweening back = new FloatTweening();
        back.setTweeningOption(ETweeningOption.DirectReversed);
        back.initTwoValue(1, 0f, 1f);
        FloatTweening loop = new FloatTweening();
        loop.setTweeningOption(ETweeningOption.Loop);
        loop.initTwoValue(1, 0f, 1f);
        for (int i = 0; i < 50; ++i) {
            back.update(delta(50));
            loop.update(delta(50));
        }
        assertEquals(1f, back.value(), 1e-6);
        assertFalse(back.finished());
        for (int i = 0; i < 50; ++i) {
            back.update(delta(50));
            loop.update(delta(50));
            assertTrue(loop.value() >= 0 && loop.value() <= 1, "within its range: " + loop.value());
        }
        assertTrue(back.finished());
        assertEquals(0f, back.value(), 1e-6);
        assertEquals(0f, back.overshoot());
    }
}
