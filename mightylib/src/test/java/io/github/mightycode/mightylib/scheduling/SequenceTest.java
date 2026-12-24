package io.github.mightycode.mightylib.scheduling;

import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.Tweening;
import io.github.mightycode.mightylib.physics.tweenings.type.FloatTweening;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The times are sums of powers of two: exact
class SequenceTest {
    private final Scheduler scheduler = new Scheduler();
    private final List<String> calls = new ArrayList<>();
    private final List<Float> values = new ArrayList<>();

    private Runnable call(String name) {
        return () -> calls.add(name);
    }

    // From 0 to this value at one unit per second
    private static Tweening<Float> to(float end) {
        return new FloatTweening().initTwoValue(end, 0f, end);
    }

    private static Tweening<Float> loop() {
        return to(1).setTweeningOption(ETweeningOption.Loop);
    }

    @Test
    void aTweeningGivesItsValuesThenItsEnd() {
        ScheduledAction action = scheduler.play(to(1), values::add, () -> {
            calls.add("end at " + values.get(values.size() - 1));
            assertEquals(0, scheduler.size(), "done during its last call");
        });

        scheduler.update(0.5f);
        assertEquals(List.of(0.5f), values);
        assertTrue(action.isPending());
        assertTrue(Double.isNaN(action.remaining()));
        assertEquals(List.of(), calls);

        scheduler.update(0.75f);
        assertEquals(List.of(0.5f, 1f), values, "the last value is the final one");
        assertEquals(List.of("end at 1.0"), calls);
        assertFalse(action.isPending());
        assertEquals(0, action.remaining());

        scheduler.update(1);
        assertEquals(2, values.size());
        assertEquals(1, calls.size());
    }

    @Test
    void aTweeningWithoutEndCallbackLeavesTheScheduler() {
        ScheduledAction action = scheduler.play(to(1), values::add);
        scheduler.update(1);
        assertFalse(action.isPending());
        assertEquals(0, scheduler.size());
        assertEquals(List.of(1f), values);
    }

    @Test
    void aTweeningInALoopIsPlayedUntilItIsCancelled() {
        ScheduledAction action = scheduler.play(loop(), values::add, call("end"));
        for (int i = 0; i < 5; ++i)
            scheduler.update(0.75f);
        assertEquals(List.of(0.75f, 0.5f, 0.25f, 0f, 0.75f), values);
        assertTrue(action.cancel());
        scheduler.update(0.75f);
        assertEquals(5, values.size());
        assertEquals(List.of(), calls);
    }

    @Test
    void aTweeningCancelledByItsLastValueDoesNotCallItsEnd() {
        ScheduledAction[] action = new ScheduledAction[1];
        action[0] = scheduler.play(to(1), value -> assertTrue(action[0].cancel()), call("end"));
        scheduler.update(2);
        assertEquals(List.of(), calls);
        assertEquals(0, scheduler.size());
    }

    @Test
    void theStepsFollowOneAnotherWithoutLosingTime() {
        double[] time = new double[1];
        List<Double> ends = new ArrayList<>();
        ScheduledAction action = scheduler.sequence()
                .run(() -> ends.add(time[0]))
                .delay(1)
                .play(to(2), values::add)
                .run(() -> ends.add(time[0]))
                .delay(0.5)
                .run(() -> ends.add(time[0]))
                .start();

        // Steps of irregular lengths: the call after the tweening is due at 3 s, the last one at 3.5 s
        for (float step : new float[]{0.25f, 1.25f, 0.125f, 1.25f, 0.375f, 0.125f, 0.0625f, 0.0625f}) {
            time[0] += step;
            scheduler.update(step);
        }
        assertEquals(List.of(0.25, 3.25, 3.5), ends);
        assertEquals(List.of(0.5f, 0.625f, 1.875f, 2f), values);
        assertFalse(action.isPending());
    }

    @Test
    void severalStepsEndInOneUpdate() {
        List<Float> second = new ArrayList<>();
        scheduler.sequence().delay(0.5).run(call("a")).play(to(1), values::add).run(call("b"))
                .delay(0).play(to(1), second::add).run(call("c")).start();

        scheduler.update(1.75f);

        assertEquals(List.of("a", "b"), calls);
        assertEquals(List.of(1f), values);
        assertEquals(List.of(0.25f), second, "the time past the first tweening moves the second one");
        scheduler.update(0.75f);
        assertEquals(List.of("a", "b", "c"), calls);
    }

    @Test
    void nothingIsPlayedBeforeTheStartNorInTheUpdateOfTheStart() {
        Sequence sequence = scheduler.sequence().run(call("a"));
        scheduler.update(1);
        assertEquals(0, scheduler.size());

        scheduler.after(0, sequence::start);
        scheduler.update(1);
        assertEquals(List.of(), calls);
        assertEquals(1, scheduler.size());
        scheduler.update(0);
        assertEquals(List.of("a"), calls);
    }

    @Test
    void anEmptySequenceEndsAtTheNextUpdate() {
        ScheduledAction action = scheduler.sequence().start();
        assertTrue(action.isPending());
        scheduler.update(0);
        assertFalse(action.isPending());
    }

    @Test
    void aCancelledSequenceStopsWhereItIs() {
        ScheduledAction action = scheduler.sequence().play(to(1), values::add).run(call("a")).start();
        scheduler.update(0.5f);
        assertTrue(action.cancel());
        assertFalse(action.cancel());
        scheduler.update(1);
        assertEquals(List.of(0.5f), values);
        assertEquals(List.of(), calls);
    }

    @Test
    void aStepMayCancelItsSequence() {
        ScheduledAction[] action = new ScheduledAction[1];
        action[0] = scheduler.sequence().run(call("a")).run(() -> assertTrue(action[0].cancel())).run(call("b")).start();
        scheduler.update(1);
        assertEquals(List.of("a"), calls);
        assertEquals(0, scheduler.size());
    }

    @Test
    void aStepMayCancelAllAndStartAnother() {
        scheduler.sequence().run(() -> {
            scheduler.cancelAll();
            scheduler.sequence().run(call("next")).start();
        }).run(call("a")).start();
        scheduler.sequence().run(call("b")).start();

        scheduler.update(1);
        assertEquals(List.of(), calls);
        assertEquals(1, scheduler.size());
        scheduler.update(0);
        assertEquals(List.of("next"), calls);
    }

    @Test
    void theActionsComeBeforeTheTweeningsAndTheSequencesInTheOrderOfTheirStart() {
        scheduler.sequence().run(call("sequence")).start();
        scheduler.play(to(1), value -> calls.add("tweening"));
        scheduler.after(1, call("action"));
        assertEquals(3, scheduler.size());
        assertEquals(3, scheduler.actions().size());

        scheduler.update(1);
        assertEquals(List.of("action", "sequence", "tweening"), calls);
    }

    @Test
    void whatNeverEndsOrComesAfterTheStartIsRefused() {
        Sequence sequence = scheduler.sequence();
        assertThrows(IllegalArgumentException.class, () -> sequence.play(loop(), values::add));
        assertThrows(IllegalArgumentException.class, () -> sequence.delay(-1));
        assertThrows(IllegalArgumentException.class, () -> sequence.delay(Double.NaN));
        sequence.run(call("a")).start();
        assertThrows(IllegalStateException.class, () -> sequence.run(call("b")));
        assertThrows(IllegalStateException.class, () -> sequence.delay(1));
        assertThrows(IllegalStateException.class, sequence::start);
        scheduler.update(1);
        assertEquals(List.of("a"), calls);
    }

    @Test
    void aStepThatThrowsForgetsItsSequenceAndTheOthersAreKept() {
        scheduler.sequence().run(() -> {
            throw new IllegalArgumentException("broken");
        }).run(call("a")).start();
        scheduler.sequence().run(call("b")).start();

        assertThrows(IllegalArgumentException.class, () -> scheduler.update(1));
        assertEquals(1, scheduler.size());
        scheduler.update(0);
        assertEquals(List.of("b"), calls);
    }

    @Test
    void theTimeOfAnUpdateThatThrowsIsNotLost() {
        scheduler.after(1, () -> {
            throw new IllegalArgumentException("broken");
        });
        scheduler.sequence().delay(1).run(() -> {
            throw new IllegalStateException("broken too");
        }).start();
        scheduler.sequence().delay(1.5).run(call("b")).start();
        scheduler.play(to(2), values::add);

        assertThrows(IllegalArgumentException.class, () -> scheduler.update(1));
        assertThrows(IllegalStateException.class, () -> scheduler.update(0.25f));
        assertEquals(List.of(), values);
        scheduler.update(0.25f);
        assertEquals(List.of("b"), calls);
        assertEquals(List.of(1.5f), values);
    }

    @Test
    void anUpdateWithoutTimeKeepsTheTweeningWhereItIs() {
        ScheduledAction action = scheduler.play(to(1), values::add).named("fade");
        assertEquals("fade", action.name());
        scheduler.update(0);
        assertEquals(List.of(0f), values);
        assertTrue(action.isPending());
    }
}
