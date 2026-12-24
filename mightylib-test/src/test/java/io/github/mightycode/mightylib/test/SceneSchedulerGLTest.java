package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.TemplateSceneLoading;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The scheduler and the phases of a scene: moved by the engine before the update of the scene, whatever its update
 * calls, once it is loaded and out of a pause, and cancelled when it is left, the exit of its phase not called.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class SceneSchedulerGLTest {
    private enum EStep { FIRST, SECOND }

    private enum EOther { ONLY }

    // Its update does not call super.update()
    static final class ScheduledScene extends Scene {
        private final List<String> events;
        private final TemplateSceneLoading loading;

        ScheduledScene(List<String> events, TemplateSceneLoading loading) {
            this.events = events;
            this.loading = loading;
        }

        @Override
        protected TemplateSceneLoading createLoadingScene(String[] args) {
            return loading;
        }

        @Override
        public void init(String[] args) {
            scheduler().after(0, () -> events.add("action"));
            phases(EStep.class).phase(EStep.FIRST)
                    .onUpdate(seconds -> events.add("phase"))
                    .onExit(() -> events.add("exit"));
            phases(EStep.class).go(EStep.FIRST);
        }

        void leave() {
            sceneManager().setNewScene(new EmptyTestScene(), new String[0]);
        }

        @Override
        public void update() {
            events.add("update");
        }

        @Override
        public void unload() {
            events.add("unload");
            scheduler().after(0, () -> events.add("asked by unload"));
            // As an entity removed by unload would do
            phases(EStep.class).phase(EStep.FIRST).onEnter(() -> events.add("entered by unload"));
            phases(EStep.class).go(EStep.FIRST);
            phases(EStep.class).scheduler().after(0, () -> events.add("asked to a phase by unload"));
            phases(EOther.class).phase(EOther.ONLY).onEnter(() -> events.add("entered by unload"));
            phases(EOther.class).go(EOther.ONLY);
            super.unload();
        }
    }

    // A loading scene that waits for its gate, with an action at each tick
    static final class ScheduledLoading extends TemplateSceneLoading {
        private final List<String> events;
        boolean open;

        ScheduledLoading(List<String> events) {
            this.events = events;
            addElementToLoad(() -> open);
        }

        @Override
        public void launch(String[] args) {
            scheduler().every(1e-3, () -> {
                if (!events.contains("loading"))
                    events.add("loading");
            }).named("dots");
        }

        @Override
        public void display() {}

        @Override
        public void unload() {
            events.add("loading unload " + scheduler().size());
            super.unload();
        }
    }

    @Test
    void theEngineMovesThemBeforeTheUpdateOfTheScene(SceneRunner runner) {
        List<String> events = new ArrayList<>();
        runner.start(() -> new ScheduledScene(events, null)).untilLoaded();
        events.clear();
        runner.frames(1);
        assertTrue(events.equals(List.of("action", "phase", "update")) || events.equals(List.of("phase", "update")),
                events.toString());

        events.clear();
        runner.frames(2);
        assertEquals(List.of("phase", "update", "phase", "update"), events);
    }

    @Test
    void eachEnumHasItsOwnPhases(SceneRunner runner) {
        ScheduledScene scene = new ScheduledScene(new ArrayList<>(), null);
        runner.start(() -> scene).untilLoaded();
        assertSame(scene.phases(EStep.class), scene.phases(EStep.class));
        assertSame(scene.scheduler(), scene.scheduler());
        assertNull(scene.phases(EOther.class).current());
        scene.phases(EOther.class).go(EOther.ONLY);
        assertTrue(scene.phases(EStep.class).is(EStep.FIRST));
    }

    @Test
    void theCommandReadsTheCurrentScene(SceneRunner runner) {
        ScheduledScene scene = new ScheduledScene(new ArrayList<>(), null);
        runner.start(() -> scene).untilLoaded().frames(1);
        scene.scheduler().after(1000, () -> { }).named("far");

        CommandResult command = runner.execute("scheduler");
        assertTrue(command.isSuccess(), command.getMessage());
        JSONObject action = command.getData().getJSONArray("actions").getJSONObject(0);
        assertEquals("far", action.getString("name"));
        assertEquals("FIRST", command.getData().getJSONArray("phases").getJSONObject(0).getString("current"));
    }

    @Test
    void nothingIsCalledInAPause(SceneRunner runner) {
        List<String> events = new ArrayList<>();
        ScheduledScene scene = new ScheduledScene(events, null);
        runner.start(() -> scene).untilLoaded();
        runner.frames(1);

        runner.engine().engine().time().game().pause();
        runner.frames(1);
        events.clear();
        scene.scheduler().after(0, () -> events.add("due"));
        runner.frames(2);
        assertEquals(List.of("update", "update"), events);

        runner.engine().engine().time().game().resume();
        runner.frames(1);
        assertEquals(List.of("update", "update", "due", "phase", "update"), events);
    }

    @Test
    void nothingIsCalledWhileTheSceneLoadsAndTheLoadingSceneHasItsOwn(SceneRunner runner) {
        List<String> events = new ArrayList<>();
        ScheduledLoading loading = new ScheduledLoading(events);
        runner.start(() -> new ScheduledScene(events, loading)).frames(5);
        assertEquals(List.of("loading"), events);

        CommandResult command = runner.execute("scheduler");
        assertFalse(command.isSuccess());
        assertTrue(command.getMessage().contains("still loading"), command.getMessage());

        loading.open = true;
        runner.untilLoaded().frames(1);
        assertEquals(List.of("loading", "loading unload 0", "action", "phase", "update"), events.subList(0, 5));
    }

    @Test
    void aSceneLeftByOneOfItsPhasesCallsNothingAnyMore(SceneRunner runner) {
        List<String> events = new ArrayList<>();
        ScheduledScene scene = new ScheduledScene(events, null);
        runner.start(() -> scene).untilLoaded().frames(1);

        scene.phases(EStep.class).phase(EStep.SECOND).onEnter(() -> scene.phases(EStep.class).scheduler()
                        .after(0, scene::leave))
                .onExit(() -> events.add("exit of the second"));
        scene.phases(EStep.class).go(EStep.SECOND);
        scene.scheduler().after(1e6, () -> events.add("never"));
        events.clear();
        runner.frames(5);

        assertEquals(List.of("update", "unload"), events, "neither the exit nor what unload asked");
        assertNull(scene.phases(EStep.class).current());
        assertNull(scene.phases(EOther.class).current(), "made by unload");
        assertEquals(1, scene.scheduler().size(), "what unload asked, never moved");
    }

    @Test
    void aPhaseEnteredByAnActionOfTheSceneMovesFromTheNextTick(SceneRunner runner) {
        List<String> events = new ArrayList<>();
        ScheduledScene scene = new ScheduledScene(events, null);
        runner.start(() -> scene).untilLoaded().frames(1);

        scene.phases(EStep.class).phase(EStep.SECOND).onUpdate(seconds -> events.add("second"));
        scene.scheduler().after(0, () -> scene.phases(EStep.class).go(EStep.SECOND));
        events.clear();
        runner.frames(1);
        assertEquals(List.of("exit", "update"), events);
        assertEquals(0, scene.phases(EStep.class).elapsed());
        runner.frames(1);
        assertEquals(List.of("exit", "update", "second", "update"), events);
    }

    @Test
    void aSceneSetAgainHasItsPhasesAgain(SceneRunner runner) {
        List<String> events = new ArrayList<>();
        ScheduledScene scene = new ScheduledScene(events, null);
        runner.start(() -> scene).untilLoaded().frames(1);
        scene.leave();
        runner.frames(2).untilLoaded();

        events.clear();
        runner.start(() -> scene).untilLoaded().frames(2);
        assertTrue(events.contains("phase"), events.toString());
        assertTrue(scene.phases(EStep.class).is(EStep.FIRST));
        assertFalse(events.contains("asked by unload"), events.toString());
        assertFalse(events.contains("asked to a phase by unload"), events.toString());
    }
}
