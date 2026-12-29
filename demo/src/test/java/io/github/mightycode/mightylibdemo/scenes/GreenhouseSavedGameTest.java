package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.main.GreenhouseOptions;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EBedState;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EGreenhousePhase;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseGame;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// Greenhouse2D with a save played: written when it is left and at the end of a season, gone on with in a pause (what the
// save holds is in GreenhouseSaveTest, without GL)
@MightySceneTest(config = DemoTestConfig.class)
class GreenhouseSavedGameTest {
    private static final String SLOT = "greenhouse-1", OTHER = "java-platformer";

    private SceneRunner runner;
    private GameSaves saves;

    private void with(SceneRunner runner) {
        this.runner = runner;
        saves = runner.engine().engine().saves();
        // A season left by another test would find another time
        runner.toEmptyScene();
    }

    // The engine is kept for the next test, and its player with it
    @AfterEach
    void tearDown() {
        if (saves == null)
            return;
        runner.toEmptyScene();
        runner.engine().run(() -> {
            saves.close();
            saves.setWriteOnExit(false).setExitSlot(null);
            runner.engine().engine().options().resetAll();
            runner.engine().engine().options().confirm();
        });
        for (String slot : new String[]{SLOT, OTHER})
            runner.engine().supply(() -> saves.delete(slot)).join();
    }

    private Greenhouse2D open() {
        runner.start("Greenhouse2D").untilLoaded();
        Greenhouse2D scene = assertInstanceOf(Greenhouse2D.class, runner.scene());
        runner.mouse(1279, 719).frames(2);
        return scene;
    }

    private void newGame() {
        runner.engine().run(() -> GreenhouseGame.Name(saves.create(SLOT), "Test house"));
    }

    private void load() {
        assertTrue(runner.engine().supply(() -> {
            try {
                return saves.load(SLOT);
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        }).hasSave());
    }

    private void press(int... keys) {
        for (int key : keys)
            runner.key(key, 1).ticks(2);
    }

    @Test
    void aGameLeftIsGoneOnWithInAPause(SceneRunner runner) {
        with(runner);
        // As another scene set it: this one writes in the slot of its game, never there
        runner.engine().run(() -> saves.setExitSlot(OTHER));
        newGame();
        Greenhouse2D scene = open();
        assertTrue(scene.screens().isEmpty(), "a new game starts at once");
        assertTrue(saves.isWriteOnExit());
        assertNull(saves.exitSlot());
        press(GLFW_KEY_RIGHT, GLFW_KEY_ENTER);
        runner.ticks(140);
        assertFalse(saves.exists(SLOT), "nothing written while it is played");
        runner.toEmptyScene();
        assertFalse(saves.hasCurrent());
        assertFalse(saves.isWriteOnExit(), "as before the scene");
        assertEquals(OTHER, saves.exitSlot());
        String left = scene.level().trace();

        load();
        assertEquals("Test house", saves.current().summary().values(GreenhouseGame.NAMESPACE)
                .getString(GreenhouseGame.TITLE, ""));
        Greenhouse2D again = open();
        MenuScreen pause = assertInstanceOf(MenuScreen.class, again.screens().top());
        assertEquals("Test house, season 1", pause.message());
        runner.ticks(70);
        assertEquals(left, again.level().trace());
        assertEquals(EBedState.GROWING, again.level().state(1));
        press(GLFW_KEY_ENTER);
        runner.ticks(70);
        assertTrue(again.screens().isEmpty());
        assertNotEquals(left, again.level().trace());
    }

    @Test
    void theEndOfASeasonIsWritten(SceneRunner runner) {
        with(runner);
        runner.engine().run(() -> runner.engine().engine().options().set(GreenhouseOptions.SEASON, 60));
        newGame();
        Greenhouse2D scene = open();
        runner.ticks(60 * 70 + 2);
        assertEquals(EGreenhousePhase.RESULT, scene.level().phase());
        assertTrue(saves.exists(SLOT));

        // As a crash would leave it: gone on with from this write, the result shown again and not a pause
        runner.engine().run(saves::close);
        runner.toEmptyScene();
        load();
        Greenhouse2D again = open();
        assertEquals(EGreenhousePhase.RESULT, again.level().phase());
        assertEquals("The season is over", assertInstanceOf(MenuScreen.class, again.screens().top()).title());
        press(GLFW_KEY_ENTER);
        assertEquals(2, again.level().season());
        assertEquals(EGreenhousePhase.SEASON, again.level().phase());
    }

    @Test
    void theSaveOfAnotherGameIsLeftAlone(SceneRunner runner) {
        with(runner);
        GameSave other = runner.engine().supply(() -> saves.create(OTHER));
        Greenhouse2D scene = open();
        assertTrue(scene.screens().isEmpty());
        assertFalse(saves.isWriteOnExit());
        runner.engine().supply(saves::write).join();
        runner.toEmptyScene();
        assertSame(other, saves.current(), "neither closed nor changed");
        assertFalse(GreenhouseGame.IsOne(other));
        assertFalse(other.summary().values().containsKey(GreenhouseGame.NAMESPACE));
    }

    // From the commands: deleted under the scene, the game does not come back
    @Test
    void aGameDeletedMeanwhileIsNotWritten(SceneRunner runner) {
        with(runner);
        newGame();
        open();
        runner.engine().supply(() -> saves.delete(SLOT)).join();
        runner.toEmptyScene();
        assertFalse(saves.exists(SLOT));
    }
}
