package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_1;

// The example of the guide Menus with a gamepad: the settings changed by the actions of the menus alone, then by the
// mouse, given back by a button that disables itself
@MightySceneTest(config = GUINavigationTest.Config.class)
class GUINavigationTest {
    private static final int VOLUME = 0, TIMER = 1, DIFFICULTY = 2, LIVES = 3, BACK = 4, DEFAULTS = 5;

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return GUINavigation.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    private static GUINavigation start(SceneRunner runner) {
        runner.start(GUINavigation::new).untilLoaded().mouse(5, 5).frames(3);
        return (GUINavigation) runner.scene();
    }

    private static void press(SceneRunner runner, InputAction... actions) {
        for (InputAction action : actions)
            runner.press(action, 1).frames(2);
    }

    @Test
    void theSettingsAreChangedWithoutMouse(SceneRunner runner) {
        GUINavigation scene = start(runner);
        assertEquals(VOLUME, scene.selected());
        assertEquals("volume 80, timer false, Normal, lives 3", scene.settings());
        assertFalse(scene.isChanged());

        press(runner, MenuActions.LEFT, MenuActions.DOWN, MenuActions.VALIDATE, MenuActions.DOWN, MenuActions.RIGHT);
        assertEquals(DIFFICULTY, scene.selected());
        press(runner, MenuActions.DOWN, MenuActions.RIGHT, MenuActions.RIGHT, MenuActions.RIGHT);
        assertEquals(LIVES, scene.selected(), "it takes Right even at its end");
        assertEquals("volume 75, timer true, Hard, lives 5", scene.settings());

        press(runner, MenuActions.DOWN);
        assertEquals(BACK, scene.selected(), "the neighbor imposed");
        press(runner, MenuActions.RIGHT);
        assertEquals(DEFAULTS, scene.selected());
        press(runner, MenuActions.VALIDATE);
        assertEquals("volume 80, timer false, Normal, lives 3", scene.settings());
        assertFalse(scene.isChanged());
        assertEquals(BACK, scene.selected(), "the button disabled itself");

        assertFalse(scene.isClosed());
        press(runner, MenuActions.BACK);
        assertTrue(scene.isClosed());
    }

    @Test
    void theSettingsAreChangedByTheMouse(SceneRunner runner) {
        GUINavigation scene = start(runner);
        // The first square of the row of lives, the check box, the right arrow of the difficulty
        runner.click(GLFW_MOUSE_BUTTON_1, 60, 210).frames(2);
        assertEquals(LIVES, scene.selected());
        runner.click(GLFW_MOUSE_BUTTON_1, 200, 110).frames(2);
        assertEquals(TIMER, scene.selected());
        runner.click(GLFW_MOUSE_BUTTON_1, 350, 160).frames(2);
        assertEquals("volume 80, timer true, Hard, lives 1", scene.settings());
        runner.click(GLFW_MOUSE_BUTTON_1, 100, 270).frames(2);
        assertTrue(scene.isClosed());
    }

    @Test
    void theLevelsScrollWithTheSelection(SceneRunner runner) {
        GUINavigation scene = start(runner);
        GUINavigation.Levels levels = scene.screens().open(new GUINavigation.Levels());
        runner.frames(2);
        assertEquals(0, levels.firstShown());
        for (int i = 0; i < 20; ++i)
            press(runner, MenuActions.DOWN);
        assertEquals("Level 21", levels.selected());
        // Ten rows are shown, with one more after the selected one
        assertEquals(12, levels.firstShown());
    }
}
