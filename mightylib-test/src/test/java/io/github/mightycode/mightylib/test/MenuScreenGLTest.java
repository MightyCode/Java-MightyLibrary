package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.TextMenuEntry;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

/*
 * A pause and its confirmation, driven by the keyboard, the mouse or a gamepad alone: an entry closes its screen before
 * its action, the selection waits under the confirmation, the menu is in the middle of the screen over its veil.
 */
@MightySceneTest(config = MenuScreenGLTest.Config.class, sources = HeardSounds.SCREEN_SOUNDS)
class MenuScreenGLTest {
    private static final float SPACING = 40f;
    // The names of the sounds asked to the service
    private static final List<String> HEARD = new ArrayList<>();

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new SceneRunnerTest.Config().get()
                    .addPlugin(HeardSounds.Plugin("menuscreen", sound -> HEARD.add(sound.getDataName())));
        }
    }

    // Red: the veil is seen over it
    private static final class Stage extends Scene {
        final List<String> done = new ArrayList<>();

        @Override
        public void launch(String[] args) {
            setClearColor(new Color4f(1, 0, 0, 1));
            screens().setPauseScreen(this::pause);
        }

        MenuScreen pause() {
            return menu().add("Resume")
                    .add("Restart", () -> done.add("restart, " + screens().screens().size() + " open"))
                    .addKeepingOpen("Quit", () -> screens().open(confirmation()));
        }

        private MenuScreen confirmation() {
            return menu().add("Yes", () -> {
                done.add("quit");
                screens().closeAll();
            }).add("No").add("Never", null);
        }

        private MenuScreen menu() {
            return new MenuScreen().setupMenu(menu -> menu.setSpacing(SPACING).setRowSize(200, 30));
        }

        @Override
        public void display() {
            setVirtualScene();
            clear();
            setAndDisplayRealScene();
        }
    }

    private static Stage started(SceneRunner runner) {
        runner.start(Stage::new).untilLoaded();
        runner.mouse(10, 10).frames(2);
        return (Stage) runner.scene();
    }

    private static void key(SceneRunner runner, int key) { runner.key(key, 1).frames(2); }

    // The rows of a menu of three entries, without title nor message: the second one at the middle
    private static void clickOnRow(SceneRunner runner, Stage scene, int row) {
        runner.click(GLFW_MOUSE_BUTTON_LEFT, scene.screenCamera2D().getViewWidth() * 0.5f,
                scene.screenCamera2D().getViewHeight() * 0.5f + (row - 1) * SPACING).frames(2);
    }

    @Test
    void theKeyboardAlone(SceneRunner runner) {
        Stage scene = started(runner);
        key(runner, GLFW_KEY_ESCAPE);
        key(runner, GLFW_KEY_ENTER);
        assertTrue(scene.screens().isEmpty(), "resumed");

        key(runner, GLFW_KEY_ESCAPE);
        key(runner, GLFW_KEY_DOWN);
        key(runner, GLFW_KEY_ENTER);
        assertEquals(List.of("restart, 1 open"), scene.done, "its closing is asked, done at the end of the tick");
        assertTrue(scene.screens().isEmpty());

        key(runner, GLFW_KEY_ESCAPE);
        MenuScreen pause = (MenuScreen) scene.screens().top();
        key(runner, GLFW_KEY_UP);
        assertEquals("Quit", pause.menu().selected().label());
        key(runner, GLFW_KEY_ENTER);
        assertEquals(2, scene.screens().screens().size());
        assertFalse(pause.menu().isActive());
        key(runner, GLFW_KEY_DOWN);
        key(runner, GLFW_KEY_ENTER);
        assertSame(pause, scene.screens().top(), "No");
        assertEquals("Quit", pause.menu().selected().label());

        // Going back from the confirmation, then from the pause
        key(runner, GLFW_KEY_ENTER);
        key(runner, GLFW_KEY_ESCAPE);
        assertSame(pause, scene.screens().top());
        key(runner, GLFW_KEY_ENTER);
        key(runner, GLFW_KEY_ENTER);
        assertTrue(scene.screens().isEmpty(), "Yes");
        assertEquals(List.of("restart, 1 open", "quit"), scene.done);
    }

    // The screen stays open and nothing of the scene under it is asked
    @Test
    void anEntryShowsAValueChangedByLeftAndRight(SceneRunner runner) {
        Stage scene = started(runner);
        int[] level = {1};
        MenuScreen screen = new MenuScreen().setupMenu(menu -> {
            TextMenuEntry entry = menu.entries().get(0);
            entry.onSide(direction -> {
                level[0] += direction == EDirection.Right ? 1 : -1;
                entry.setLabel("Level: " + level[0]);
            });
        }).addKeepingOpen("Level: 1", () -> scene.done.add("validated")).add("Close");
        scene.screens().open(screen);
        runner.frames(2);

        key(runner, GLFW_KEY_RIGHT);
        key(runner, GLFW_KEY_RIGHT);
        key(runner, GLFW_KEY_LEFT);
        assertEquals("Level: 2", screen.menu().entries().get(0).label());
        assertEquals(List.of(), scene.done);
        key(runner, GLFW_KEY_DOWN);
        key(runner, GLFW_KEY_RIGHT);
        assertEquals(2, level[0], "another entry is selected");
        assertSame(screen, scene.screens().top());
    }

    private static void assertHeard(String... expected) {
        assertEquals(List.of(expected), HEARD);
        HEARD.clear();
    }

    @Test
    void theSoundsOfTheScreen(SceneRunner runner) {
        Stage scene = started(runner);
        HEARD.clear();
        MenuScreen silent = scene.pause();
        scene.screens().open(silent);
        runner.frames(2);
        key(runner, GLFW_KEY_DOWN);
        key(runner, GLFW_KEY_ESCAPE);
        assertHeard();

        scene.screens().open(scene.pause().setMoveSound("move").setValidateSound("validate").setBackSound("back"));
        runner.frames(2);
        assertHeard();
        key(runner, GLFW_KEY_DOWN);
        assertHeard("move");
        clickOnRow(runner, scene, 2);
        assertHeard("move", "validate");
        assertEquals(2, scene.screens().screens().size());
        // The one over it has none
        key(runner, GLFW_KEY_ESCAPE);
        assertHeard();
        key(runner, GLFW_KEY_ESCAPE);
        assertHeard("back");
        assertTrue(scene.screens().isEmpty());

        // An entry that closes is validated
        scene.screens().open(new MenuScreen().setMoveSound("move").setValidateSound("validate").setBackSound("back")
                .add("Resume"));
        runner.frames(2);
        key(runner, GLFW_KEY_ENTER);
        assertHeard("validate");
        assertTrue(scene.screens().isEmpty());
    }

    @Test
    void theMenuSetUpByTheGameKeepsItsSounds(SceneRunner runner) {
        Stage scene = started(runner);
        HEARD.clear();
        scene.screens().open(new MenuScreen().setMoveSound("move").setValidateSound("validate").setBackSound("back")
                .add("Resume").addKeepingOpen("Other", () -> {})
                .setupMenu(menu -> menu.setMoveSound(null)));
        runner.frames(2);
        key(runner, GLFW_KEY_DOWN);
        assertHeard();
        key(runner, GLFW_KEY_ENTER);
        assertHeard("validate");
    }

    @Test
    void theCommandGivesItsTexts(SceneRunner runner) {
        Stage scene = started(runner);
        scene.screens().open(scene.pause().setTitle("Pause").setMessage("Gamepad unplugged"));
        runner.frames(2);
        CommandResult result = runner.execute("screen");
        assertTrue(result.getMessage().contains("MenuScreen \"Pause\""), result.getMessage());
        JSONObject screen = result.getData().getJSONArray("screens").getJSONObject(0);
        assertEquals("Pause", screen.getString("title"));
        assertEquals("Gamepad unplugged", screen.getString("message"));
    }

    @Test
    void theMouseAlone(SceneRunner runner) {
        Stage scene = started(runner);
        Screen pause = scene.screens().open(scene.pause());
        runner.frames(2);
        clickOnRow(runner, scene, 2);
        assertEquals(2, scene.screens().screens().size());
        clickOnRow(runner, scene, 1);
        assertSame(pause, scene.screens().top());
        clickOnRow(runner, scene, 1);
        assertTrue(scene.screens().isEmpty());
        assertEquals(List.of("restart, 1 open"), scene.done);
    }

    @Test
    void aGamepadAlone(SceneRunner runner) {
        Stage scene = started(runner);
        GamepadManager gamepads = scene.inputs().getGamepadManager();
        Gamepad gamepad = gamepads.connectVirtual();
        try {
            runner.frames(1);
            button(runner, gamepad, Gamepad.BUTTON_START);
            button(runner, gamepad, Gamepad.BUTTON_DPAD_UP);
            button(runner, gamepad, Gamepad.BUTTON_SOUTH);
            assertEquals(2, scene.screens().screens().size());
            button(runner, gamepad, Gamepad.BUTTON_EAST);
            assertEquals(1, scene.screens().screens().size());
            button(runner, gamepad, Gamepad.BUTTON_SOUTH);
            button(runner, gamepad, Gamepad.BUTTON_SOUTH);
            assertTrue(scene.screens().isEmpty());
            assertEquals(List.of("quit"), scene.done);
        } finally {
            gamepads.disconnectVirtual(gamepad);
            runner.frames(1);
        }
    }

    private static void button(SceneRunner runner, Gamepad gamepad, int button) {
        gamepad.simulateButton(button, 1);
        runner.frames(2);
    }

    @Test
    void itsTextsAreInTheMiddleOverTheVeil(SceneRunner runner) {
        Stage scene = started(runner);
        int width = Math.round(scene.screenCamera2D().getViewWidth());
        int height = Math.round(scene.screenCamera2D().getViewHeight());
        MenuScreen screen = scene.screens().open(new MenuScreen().setTitle("Title").setMessage("A message").add("OK"));
        runner.frames(3);
        CapturedImage image = runner.capture();
        int veiled = image.rgb(5, 5) & 0xFFFFFF;
        assertEquals(veiled, image.rgb(width - 5, height - 5) & 0xFFFFFF);
        assertTrue((veiled >> 16) > 60 && (veiled >> 16) < 200, Integer.toHexString(veiled));

        // The rows and the columns with something else than the veil: centered both ways, within a line
        int left = width, right = 0, top = height, bottom = 0;
        for (int y = 0; y < height; ++y) {
            for (int x = 0; x < width; ++x) {
                if ((image.rgb(x, y) & 0xFFFFFF) != veiled) {
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y);
                }
            }
        }
        assertTrue(right > left, "texts drawn");
        assertEquals(width / 2f, (left + right) / 2f, width * 0.02f);
        assertEquals(height / 2f, (top + bottom) / 2f, height / 24f);

        // Without veil nor text left
        screen.setVeil(null);
        screen.setTitle("").setMessage("");
        screen.menu().entries().get(0).setVisible(false);
        runner.frames(1);
        assertEquals(0xFF0000, runner.capture().rgb(width / 2, height / 2) & 0xFFFFFF);
        assertThrows(IllegalStateException.class, () -> screen.add("Too late"));
    }

    @Test
    void theEntriesStayInPlaceUnderTheLinesKeptForTheMessage(SceneRunner runner) {
        Stage scene = started(runner);
        MenuScreen screen = scene.screens().open(new MenuScreen().setTitle("Title").setMessageLines(2).add("OK"));
        assertEquals(2, screen.messageLines());
        int kept = lastRow(runner);
        screen.setMessage("One line");
        assertEquals(kept, lastRow(runner));
        screen.setMessage("Two\nlines");
        assertEquals(kept, lastRow(runner));
        screen.setMessage("Three\nlong\nlines");
        assertTrue(lastRow(runner) > kept, "a longer one takes what it needs");

        // Nothing kept: they move with it
        screen.setMessageLines(0).setMessage("");
        int without = lastRow(runner);
        assertTrue(without < kept);
        screen.setMessage("One line");
        assertTrue(lastRow(runner) > without);
        assertThrows(IllegalArgumentException.class, () -> screen.setMessageLines(-1));
    }

    // The last row of the screen with something else than the veil: the bottom of the last entry
    private static int lastRow(SceneRunner runner) {
        runner.frames(2);
        CapturedImage image = runner.capture();
        int veiled = image.rgb(5, 5);
        for (int y = image.height() - 1; y >= 0; --y) {
            for (int x = 0; x < image.width(); ++x) {
                if (image.rgb(x, y) != veiled)
                    return y;
            }
        }
        return -1;
    }

    @Test
    void itGivesBackEverythingButTheStyleGiven(SceneRunner runner) {
        runner.toEmptyScene();
        Map<String, Integer> before = runner.leakSnapshot();
        Stage scene = started(runner);
        ButtonStyle style = ButtonStyle.textOnly();
        scene.screens().open(new MenuScreen().setStyle(style).setTitle("Styled").add("OK"));
        runner.frames(2);
        assertSame(style, ((MenuScreen) scene.screens().top()).menu().style());
        key(runner, GLFW_KEY_ENTER);
        scene.screens().open(scene.pause());
        runner.frames(2);
        runner.toEmptyScene();
        runner.assertNoLeak(before);
    }
}
