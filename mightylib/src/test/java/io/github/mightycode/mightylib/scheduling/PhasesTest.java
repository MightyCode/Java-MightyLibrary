package io.github.mightycode.mightylib.scheduling;

import io.github.mightycode.mightylib.physics.tweenings.type.FloatTweening;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The times are sums of powers of two: exact
class PhasesTest {
    private enum EStep { A, B, C }

    private final Phases<EStep> phases = new Phases<>(EStep.class);
    private final List<String> calls = new ArrayList<>();

    @BeforeEach
    void everyPhaseSaysWhatIsCalled() {
        for (EStep step : EStep.values()) {
            phases.phase(step).onEnter(() -> calls.add("+" + step)).onUpdate(seconds -> calls.add(step + " " + seconds))
                    .onExit(() -> calls.add("-" + step));
        }
    }

    private List<String> update(float seconds) {
        calls.clear();
        phases.update(seconds);
        return List.copyOf(calls);
    }

    private List<String> go(EStep step) {
        calls.clear();
        phases.go(step);
        return List.copyOf(calls);
    }

    @Test
    void nothingHappensBeforeTheFirstPhase() {
        assertNull(phases.current());
        assertFalse(phases.is(EStep.A));
        assertEquals(0, phases.elapsed());
        assertThrows(IllegalStateException.class, phases::scheduler);
        assertEquals(List.of(), update(1));
    }

    @Test
    void aPhaseIsEnteredUpdatedAndLeft() {
        assertEquals(List.of("+A"), go(EStep.A), "at once, outside the callbacks");
        assertTrue(phases.is(EStep.A));
        assertEquals(List.of("A 0.5"), update(0.5f));
        update(0.25f);
        assertEquals(0.75, phases.elapsed());

        assertEquals(List.of("-A", "+B"), go(EStep.B));
        assertSame(EStep.B, phases.current());
        assertEquals(0, phases.elapsed());
        assertEquals(List.of("B 1.0"), update(1));
    }

    @Test
    void theCurrentPhaseIsLeftAndEnteredAgain() {
        go(EStep.A);
        phases.scheduler().after(1, () -> calls.add("old"));
        update(0.5f);
        assertEquals(List.of("-A", "+A"), go(EStep.A));
        assertEquals(0, phases.elapsed());
        assertEquals(List.of("A 1.0"), update(1), "its actions are cancelled too");
    }

    @Test
    void aPhaseWithoutCallbackIsAPhase() {
        Phases<EStep> bare = new Phases<>(EStep.class);
        bare.go(EStep.C);
        bare.update(1);
        assertTrue(bare.is(EStep.C));
        assertEquals(1, bare.elapsed());
    }

    @Test
    void aCallbackSetAgainReplacesTheOneBefore() {
        phases.phase(EStep.A).onEnter(() -> calls.add("other"));
        assertEquals(List.of("other"), go(EStep.A));
    }

    @Test
    void theActionsOfAPhaseComeBeforeItsUpdateAndGoWithIt() {
        go(EStep.A);
        Scheduler ofA = phases.scheduler();
        ofA.every(1, () -> calls.add("each"));
        assertEquals(List.of("each", "A 1.0"), update(1));

        go(EStep.B);
        assertNotSame(ofA, phases.scheduler());
        assertEquals(0, ofA.size());
        assertEquals(List.of("B 1.0"), update(1));
    }

    @Test
    void whatIsAskedToThePhaseWhileItIsLeftIsCancelled() {
        go(EStep.A);
        Scheduler ofA = phases.scheduler();
        phases.phase(EStep.A).onExit(() -> phases.scheduler().after(0, () -> calls.add("from the exit")));
        go(EStep.B);
        ofA.after(0, () -> calls.add("from outside"));
        go(EStep.A);
        assertEquals(List.of("A 1.0"), update(1));
    }

    @Test
    void anActionThatChangesThePhaseIsTheLastOneOfThePhase() {
        go(EStep.A);
        phases.scheduler().after(1, () -> {
            phases.go(EStep.B);
            calls.add("after go");
        });
        phases.scheduler().after(1, () -> calls.add("never"));
        phases.scheduler().sequence().run(() -> calls.add("never")).start();

        assertEquals(List.of("after go", "-A", "+B"), update(1), "in the same update, the update of B at the next one");
        assertEquals(List.of("B 1.0"), update(1));
    }

    @Test
    void aStepThatChangesThePhaseIsTheLastOneOfItsSequence() {
        go(EStep.A);
        phases.scheduler().sequence().run(() -> phases.go(EStep.B)).run(() -> calls.add("never")).start();
        assertEquals(List.of("-A", "+B"), update(1));

        phases.scheduler().play(new FloatTweening().initTwoValue(1, 0f, 1f), value -> phases.go(EStep.C),
                () -> calls.add("never"));
        assertEquals(List.of("-B", "+C"), update(1));
    }

    @Test
    void anUpdateMayChangeThePhaseAndTheLastOneAskedWins() {
        phases.phase(EStep.A).onUpdate(seconds -> {
            phases.go(EStep.B);
            assertTrue(phases.is(EStep.A), "once the callback returns");
            phases.go(EStep.C);
        });
        go(EStep.A);
        assertEquals(List.of("-A", "+C"), update(1));
    }

    @Test
    void anEntryMayGoOnToAnotherPhase() {
        phases.phase(EStep.A).onEnter(() -> {
            calls.add("+A");
            phases.go(EStep.B);
            assertTrue(phases.is(EStep.A));
        });
        assertEquals(List.of("+A", "-A", "+B"), go(EStep.A));
    }

    @Test
    void anExitMayChooseAnotherPhase() {
        phases.phase(EStep.A).onExit(() -> {
            calls.add("-A");
            assertTrue(phases.is(EStep.A));
            phases.go(EStep.C);
        });
        go(EStep.A);
        assertEquals(List.of("-A", "+C"), go(EStep.B));
    }

    @Test
    void aPhaseEnteredAgainInTheSameUpdateWaitsForTheNextOne() {
        phases.phase(EStep.B).onEnter(() -> phases.go(EStep.A));
        go(EStep.A);
        phases.phase(EStep.A).onEnter(() -> phases.scheduler().after(0, () -> calls.add("of the second entry")));
        phases.scheduler().after(0, () -> phases.go(EStep.B));

        assertEquals(List.of("-A", "-B"), update(1));
        assertTrue(phases.is(EStep.A));
        assertEquals(List.of("of the second entry", "A 1.0"), update(1));
    }

    @Test
    void phasesThatSendEachOtherBackAreStopped() {
        phases.phase(EStep.A).onEnter(() -> phases.go(EStep.B));
        phases.phase(EStep.B).onEnter(() -> phases.go(EStep.A));

        String message = assertThrows(IllegalStateException.class, () -> phases.go(EStep.A)).getMessage();
        assertTrue(message.contains("B and A"), message);

        phases.phase(EStep.C).onEnter(() -> calls.add("+C"));
        assertTrue(go(EStep.C).contains("+C"), "usable afterwards");
        assertTrue(phases.is(EStep.C));
    }

    @Test
    void aHundredChangesInARowAreAllowed() {
        int[] count = {0};
        phases.phase(EStep.A).onEnter(() -> {
            if (++count[0] < 100)
                phases.go(EStep.A);
        });
        phases.go(EStep.A);
        assertEquals(100, count[0]);
    }

    @Test
    void aCancelDropsThePhaseWithoutItsExit() {
        go(EStep.A);
        Scheduler ofA = phases.scheduler();
        ofA.after(0, () -> calls.add("never"));
        calls.clear();
        phases.cancel();
        phases.cancel();

        assertEquals(List.of(), calls);
        assertNull(phases.current());
        assertEquals(0, ofA.size());
        assertEquals(List.of(), update(1));
        assertEquals(List.of("+A"), go(EStep.A), "used again: no exit of the phase cancelled");
    }

    @Test
    void aCallbackMayCancel() {
        go(EStep.A);
        phases.scheduler().after(0, () -> {
            phases.go(EStep.B);
            phases.cancel();
        });
        assertEquals(List.of(), update(1), "neither the change asked before nor the update");
        assertNull(phases.current());

        phases.phase(EStep.A).onExit(phases::cancel);
        go(EStep.A);
        assertEquals(List.of(), go(EStep.B));
        assertNull(phases.current());
    }

    @Test
    void anExceptionGoesUpAndForgetsTheChangeAsked() {
        go(EStep.A);
        phases.scheduler().after(0, () -> {
            phases.go(EStep.B);
            throw new IllegalArgumentException("broken");
        });
        assertThrows(IllegalArgumentException.class, () -> phases.update(1));
        assertEquals(List.of("A 1.0"), update(1));
        assertTrue(phases.is(EStep.A));
    }

    @Test
    void aCallbackCannotUpdateThePhases() {
        phases.phase(EStep.B).onEnter(() -> assertThrows(IllegalStateException.class, () -> phases.update(1)));
        phases.go(EStep.B);
        phases.phase(EStep.B).onUpdate(seconds -> {
            assertThrows(IllegalStateException.class, () -> phases.update(1));
            calls.add("done");
        });
        assertEquals(List.of("done"), update(1));
    }

    @Test
    void theSecondsAreChecked() {
        for (float seconds : new float[]{-1, Float.NaN, Float.POSITIVE_INFINITY})
            assertThrows(IllegalArgumentException.class, () -> phases.update(seconds));
        assertThrows(NullPointerException.class, () -> phases.go(null));
    }
}
