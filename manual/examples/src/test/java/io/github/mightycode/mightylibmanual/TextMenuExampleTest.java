package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.TextMenu;
import io.github.mightycode.mightylib.graphics.gui.TextMenuEntry;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_1;

// The example of the guide Text menus: its entries by the keys and by a click, one enabled then one shown by the
// actions of the others, a value changed by Left and Right, the menu of one player
@MightySceneTest(config = TextMenuExampleTest.Config.class)
class TextMenuExampleTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return TextMenuExample.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    private static TextMenuExample start(SceneRunner runner) {
        runner.start(TextMenuExample::new).untilLoaded().mouse(5, 5).frames(3);
        return (TextMenuExample) runner.scene();
    }

    @Test
    void theEntriesActOnTheGameAndOnTheMenu(SceneRunner runner) {
        TextMenuExample scene = start(runner);
        TextMenu menu = scene.menu();
        TextMenuEntry resume = menu.entries().get(1);
        TextMenuEntry sound = menu.entries().get(3);
        TextMenuEntry level = menu.entries().get(4);
        TextMenuEntry website = menu.entries().get(5);
        assertEquals("Play", menu.selected().label());
        assertEquals(EGUIState.DISABLED, resume.state());

        // Continue is disabled: skipped until a game was played
        runner.press(TextMenuExample.DOWN, 1).frames(2);
        assertEquals("Options", menu.selected().label());
        runner.press(TextMenuExample.VALIDATE, 1).frames(2);
        assertTrue(sound.isVisible());
        runner.press(TextMenuExample.DOWN, 1).frames(2);
        runner.press(TextMenuExample.VALIDATE, 1).frames(2);
        assertEquals("Sound: off", sound.label());

        // The value of the level: the one before, the next one, and the next one by a validation
        runner.press(TextMenuExample.DOWN, 1).frames(2);
        assertSame(level, menu.selected());
        runner.press(MenuActions.LEFT, 1).frames(2);
        assertEquals("Level: Hard", level.label());
        runner.press(MenuActions.RIGHT, 1).frames(2);
        assertEquals("Level: Easy", level.label());
        runner.press(TextMenuExample.VALIDATE, 1).frames(2);
        assertEquals("Level: Normal", level.label());

        // The first row, by a click
        runner.click(GLFW_MOUSE_BUTTON_1, 200, 60).frames(2);
        assertEquals("play", scene.done());
        runner.press(TextMenuExample.DOWN, 1).frames(2);
        assertSame(resume, menu.selected());
        runner.press(TextMenuExample.VALIDATE, 1).frames(2);
        assertEquals("continue", scene.done());

        // Not opened under the test kit, but accepted: the entry doesn't need to show the address
        menu.select(website);
        runner.press(TextMenuExample.VALIDATE, 1).frames(2);
        assertEquals("Website", website.label());
    }

    @Test
    void aMenuIsReadByOnePlayer(SceneRunner runner) {
        TextMenuExample scene = start(runner);
        TextMenu theirs;
        try (Views.Scope ignored = Views.enter(scene)) {
            theirs = scene.menuOf(1, 20);
            theirs.add("Ready");
            theirs.add("Leave");
        }
        try {
            runner.player(0).press(TextMenuExample.DOWN, 1);
            runner.frames(1);
            update(scene, theirs);
            assertEquals("Ready", theirs.selected().label());
            runner.player(1).press(TextMenuExample.DOWN, 1);
            runner.frames(1);
            update(scene, theirs);
            assertEquals("Leave", theirs.selected().label());
        } finally {
            try (Views.Scope ignored = Views.enter(scene)) {
                theirs.unload();
            }
        }
    }

    private static void update(TextMenuExample scene, TextMenu menu) {
        try (Views.Scope ignored = Views.enter(scene)) {
            menu.update();
        }
    }
}
