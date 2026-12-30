package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.physics.tweenings.type.FloatTweening;
import io.github.mightycode.mightylib.scheduling.Phases;
import io.github.mightycode.mightylib.scheduling.Scheduler;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The answer of the command scheduler: actions, phases (the scene itself: SceneSchedulerGLTest of the kit)
class SchedulerGenComTest {
    private enum EStep { COUNTDOWN, FIGHT }

    private enum EOther { ONLY }

    private enum ETwin { ONLY }

    private final Scheduler scheduler = new Scheduler();

    @Test
    void theActionsWithTheirKindAndTheTimeLeft() {
        scheduler.sequence().delay(1).start().named("intro");
        scheduler.play(new FloatTweening().initTwoValue(5, 0f, 1f), value -> { });
        scheduler.every(2, () -> { }).named("wave");
        scheduler.after(1.5, () -> { });
        scheduler.update(0.5f);

        CommandResult result = SchedulerGenCom.Describe("Arena", scheduler, List.of());

        assertTrue(result.isSuccess());
        assertEquals("Arena: 4 actions\n  (no name): after, 1.000 s\n  wave: every, 1.500 s\n  intro: sequence"
                + "\n  (no name): tween", result.getMessage());
        JSONArray actions = result.getData().getJSONArray("actions");
        assertTrue(actions.getJSONObject(0).isNull("name"));
        assertEquals("every", actions.getJSONObject(1).getString("kind"));
        assertEquals(1.5, actions.getJSONObject(1).getDouble("remaining"));
        assertTrue(actions.getJSONObject(2).isNull("remaining"));
        assertEquals(0, result.getData().getJSONArray("phases").length());
    }

    @Test
    void goesToAPhaseByItsName() {
        List<String> calls = new ArrayList<>();
        Phases<EStep> phases = new Phases<>(EStep.class);
        phases.phase(EStep.COUNTDOWN).onExit(() -> calls.add("exit"));
        phases.phase(EStep.FIGHT).onEnter(() -> calls.add("enter"));
        phases.go(EStep.COUNTDOWN);
        List<Phases<?>> all = List.of(phases, new Phases<>(EOther.class));

        CommandResult result = SchedulerGenCom.Go(all, "fight");
        assertTrue(result.isSuccess());
        assertEquals("phases EStep: COUNTDOWN -> FIGHT", result.getMessage());
        assertEquals("FIGHT", result.getData().getString("current"));
        assertEquals(List.of("exit", "enter"), calls, "as a go of the game");

        CommandResult unknown = SchedulerGenCom.Go(all, "PAUSE");
        assertFalse(unknown.isSuccess());
        assertEquals("No phase PAUSE: EStep.COUNTDOWN, EStep.FIGHT, EOther.ONLY", unknown.getMessage());
        assertFalse(SchedulerGenCom.Go(List.of(), "FIGHT").isSuccess());
    }

    // Two phases of the scene with a name in common: the name of the enum chooses
    @Test
    void aNameOfSeveralPhasesNeedsItsType() {
        Phases<EOther> only = new Phases<>(EOther.class);
        Phases<ETwin> twin = new Phases<>(ETwin.class);
        List<Phases<?>> all = List.of(only, twin);

        assertFalse(SchedulerGenCom.Go(all, "ONLY").isSuccess());
        assertNull(twin.current());
        assertTrue(SchedulerGenCom.Go(all, "ETwin.ONLY").isSuccess());
        assertEquals(ETwin.ONLY, twin.current());
        assertNull(only.current());
    }

    @Test
    void aSceneThatAskedForNoScheduler() {
        CommandResult result = SchedulerGenCom.Describe("Arena", null, List.of());

        assertEquals("Arena: no action", result.getMessage());
        assertEquals(0, result.getData().getJSONArray("actions").length());
    }

    @Test
    void thePhasesWithTheirTimeAndTheirActions() {
        Phases<EStep> phases = new Phases<>(EStep.class);
        phases.go(EStep.COUNTDOWN);
        phases.scheduler().after(3, () -> phases.go(EStep.FIGHT)).named("go");
        phases.update(1);

        CommandResult result = SchedulerGenCom.Describe("Arena", scheduler,
                List.of(phases, new Phases<>(EOther.class)));

        assertEquals("Arena: no action\nphases EStep: COUNTDOWN for 1.000 s, 1 action\n  go: after, 2.000 s"
                + "\nphases EOther: none", result.getMessage());
        JSONArray json = result.getData().getJSONArray("phases");
        JSONObject step = json.getJSONObject(0);
        assertEquals("EStep", step.getString("type"));
        assertEquals("COUNTDOWN", step.getString("current"));
        assertEquals(1, step.getDouble("elapsed"));
        assertEquals("go", step.getJSONArray("actions").getJSONObject(0).getString("name"));
        assertTrue(json.getJSONObject(1).isNull("current"));
        assertEquals(0, json.getJSONObject(1).getJSONArray("actions").length());
    }
}
