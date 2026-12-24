package io.github.mightycode.mightylib.scheduling;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.utils.ManualClock;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The times are sums of powers of two: exact
class SchedulerTest {
    private final Scheduler scheduler = new Scheduler();
    private final List<String> calls = new ArrayList<>();

    private Runnable call(String name) {
        return () -> calls.add(name);
    }

    private List<String> update(float seconds) {
        calls.clear();
        scheduler.update(seconds);
        return List.copyOf(calls);
    }

    @Test
    void anActionIsCalledOnceItsTimeHasPassed() {
        ScheduledAction action = scheduler.after(1, call("a"));

        assertEquals(List.of(), update(0.5f));
        assertTrue(action.isPending());
        assertEquals(0.5, action.remaining());
        assertEquals(List.of("a"), update(0.5f));
        assertFalse(action.isPending());
        assertEquals(0, action.remaining());
        assertEquals(List.of(), update(5));
        assertEquals(0, scheduler.size());
    }

    @Test
    void aTimeOfZeroIsTheNextUpdate() {
        scheduler.after(0, call("a"));
        assertEquals(List.of("a"), update(0));
    }

    @Test
    void theTimesAreChecked() {
        for (double seconds : new double[]{-1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> scheduler.after(seconds, call("a")));
            assertThrows(IllegalArgumentException.class, () -> scheduler.every(seconds, call("a")));
            assertThrows(IllegalArgumentException.class, () -> scheduler.update((float) seconds));
        }
        assertThrows(IllegalArgumentException.class, () -> scheduler.every(0, call("a")));
        assertThrows(IllegalArgumentException.class, () -> scheduler.every(1e-17, call("a")), "would never end");
        assertThrows(NullPointerException.class, () -> scheduler.after(1, null));
        assertEquals(0, scheduler.size());
    }

    @Test
    void theActionsDueAreCalledByTimeThenByRequest() {
        scheduler.after(0.5, call("late"));
        scheduler.after(0.25, call("first"));
        scheduler.after(0.25, call("second"));
        scheduler.every(0.25, call("each"));

        assertEquals(List.of("first", "second", "each", "late", "each"), update(0.5f));
    }

    @Test
    void anActionAskedDuringAnUpdateWaitsForTheNextOne() {
        scheduler.after(0, () -> {
            calls.add("a");
            scheduler.after(0, call("b"));
        });
        scheduler.after(0, call("c"));

        assertEquals(List.of("a", "c"), update(1));
        assertEquals(List.of("b"), update(0));
    }

    @Test
    void aRepeatedActionCatchesUpEachPeriod() {
        ScheduledAction action = scheduler.every(0.25, call("a"));

        assertEquals(List.of(), update(0.125f));
        assertEquals(List.of("a"), update(0.25f));
        assertEquals(0.125, action.remaining());
        assertEquals(List.of("a", "a", "a", "a"), update(1));
        assertTrue(action.isPending());
        assertTrue(action.cancel());
        assertEquals(List.of(), update(1));
    }

    @Test
    void aRepeatedActionMayCancelItself() {
        ScheduledAction[] action = new ScheduledAction[1];
        action[0] = scheduler.every(0.25, () -> {
            calls.add("a");
            assertTrue(action[0].cancel());
        });

        assertEquals(List.of("a"), update(1));
        assertEquals(0, scheduler.size());
    }

    @Test
    void anActionIsDoneDuringItsOwnCall() {
        ScheduledAction[] action = new ScheduledAction[1];
        action[0] = scheduler.after(0, () -> {
            assertFalse(action[0].isPending());
            assertFalse(action[0].cancel());
            assertEquals(0, scheduler.size());
            calls.add("a");
        });
        assertEquals(List.of("a"), update(1));
    }

    @Test
    void whatIsCancelledBeforeItsTurnIsNotCalled() {
        ScheduledAction[] second = new ScheduledAction[1];
        scheduler.after(0, () -> assertTrue(second[0].cancel()));
        second[0] = scheduler.after(0, call("second"));
        scheduler.after(0, call("third"));

        assertEquals(List.of("third"), update(1));
        assertFalse(second[0].cancel());
    }

    @Test
    void anActionMayCancelAllAndAskOthers() {
        scheduler.after(0, () -> {
            calls.add("a");
            scheduler.cancelAll();
            scheduler.after(0, call("next"));
        });
        ScheduledAction dropped = scheduler.after(0, call("b"));
        scheduler.every(0.25, call("c"));

        assertEquals(List.of("a"), update(1));
        assertFalse(dropped.isPending());
        assertEquals(1, scheduler.size());
        assertEquals(List.of("next"), update(0));
    }

    @Test
    void anActionCannotUpdateItsScheduler() {
        Scheduler clocked = new Scheduler(new ManualClock().tick(1));
        clocked.after(0, () -> assertThrows(IllegalStateException.class, clocked::update));
        clocked.after(0, () -> assertThrows(IllegalStateException.class, () -> clocked.update(1)));
        clocked.after(0, call("done"));

        clocked.update();
        assertEquals(List.of("done"), calls);
    }

    @Test
    void anActionThatThrowsIsForgottenAndTheOthersAreKept() {
        IllegalArgumentException thrown = new IllegalArgumentException("broken");
        scheduler.after(0, () -> {
            throw thrown;
        });
        ScheduledAction repeated = scheduler.every(0.5, () -> {
            throw thrown;
        });
        scheduler.after(0.5, call("kept"));

        assertSame(thrown, assertThrows(IllegalArgumentException.class, () -> scheduler.update(1)));
        assertSame(thrown, assertThrows(IllegalArgumentException.class, () -> scheduler.update(0)));
        assertFalse(repeated.isPending());
        assertEquals(List.of("kept"), update(0));
        assertEquals(0, scheduler.size());
    }

    @Test
    void theClockMovesItOncePerTick() {
        ManualClock clock = new ManualClock();
        Scheduler clocked = new Scheduler(clock);
        clocked.every(1, call("a"));

        clock.tick(1);
        clocked.update();
        clocked.update();
        assertEquals(List.of("a"), calls);

        clock.setPaused(true).tick(1);
        clocked.after(0, call("b"));
        clocked.update();
        assertEquals(List.of("a"), calls, "nothing is called in a pause, what is due included");

        clock.setPaused(false).tick(1);
        clocked.update();
        assertEquals(List.of("a", "b", "a"), calls);
    }

    @Test
    void anUpdateByHandAlwaysMovesIt() {
        Scheduler clocked = new Scheduler(new ManualClock());
        clocked.after(1, call("a"));
        clocked.update();
        clocked.update(1);
        assertEquals(List.of("a"), calls);
    }

    @Test
    void withoutClockItIsMovedByHand() {
        assertThrows(IllegalStateException.class, scheduler::update);
    }

    @Test
    void theActionsAreListedInTheOrderOfTheirCalls() {
        ScheduledAction late = scheduler.after(2, call("late")).named("late");
        ScheduledAction soon = scheduler.every(1, call("soon"));

        List<ScheduledAction> actions = scheduler.actions();
        assertEquals(List.of(soon, late), actions);
        assertEquals("late", late.name());
        assertNull(soon.name());
        scheduler.cancelAll();
        assertEquals(2, actions.size(), "a copy");
        assertEquals(List.of(), scheduler.actions());
        assertFalse(late.cancel());
    }

    @Test
    void nothingIsAllocatedWhileNothingIsDue() {
        for (int i = 0; i < 20; ++i)
            scheduler.after(1e9 + i, call("a"));
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                scheduler.update(0.016f);
        }, 5000);
    }
}
