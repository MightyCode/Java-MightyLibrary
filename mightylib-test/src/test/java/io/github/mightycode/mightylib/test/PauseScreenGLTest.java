package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.main.Context;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The pause of a scene in one line: Escape, Start and the focus of the windows (simulated: the real one never counts)
@MightySceneTest(config = SceneRunnerTest.Config.class)
class PauseScreenGLTest {
    private static final class Pause extends Screen {}

    private static final class Stage extends Scene {
        @Override
        public void launch(String[] args) { screens().setPauseScreen(Pause::new).setPausesOnFocusLost(true); }

        @Override
        public void display() {
            setVirtualScene();
            clear();
            setAndDisplayRealScene();
        }
    }

    // Space validates in the menus and jumps here
    private static final class Game extends Scene {
        boolean jumpHeld, jumpSeen;

        @Override
        public void launch(String[] args) {
            screens().setPauseScreen(() -> new MenuScreen().add("Resume")
                    .add("Again", this::leave));
        }

        void leave() { sceneManager().setNewScene(new Game(), new String[0]); }

        @Override
        public void update() {
            super.update();
            KeyboardManager keyboard = inputs().getKeyboardManager();
            jumpHeld = keyboard.getKeyState(GLFW_KEY_SPACE);
            jumpSeen |= jumpHeld || keyboard.keyReleased(GLFW_KEY_SPACE) || inputs().getState(MenuActions.VALIDATE);
        }

        @Override
        public void display() {
            setVirtualScene();
            clear();
            setAndDisplayRealScene();
        }
    }

    private static final class Tool extends WindowView {
        @Override
        public void display() {}
    }

    private static Stage started(SceneRunner runner) {
        runner.start(Stage::new).untilLoaded().frames(2);
        return (Stage) runner.scene();
    }

    @Test
    void escapeOpensAndCloses(SceneRunner runner) {
        Stage scene = started(runner);
        runner.key(GLFW_KEY_ESCAPE, 1).frames(2);
        assertInstanceOf(Pause.class, scene.screens().top());
        assertTrue(scene.engine().time().game().isPaused());
        runner.key(GLFW_KEY_ESCAPE, 1).frames(2);
        assertTrue(scene.screens().isEmpty());
        assertFalse(scene.engine().time().game().isPaused());
    }

    @Test
    void startOpensAndCloses(SceneRunner runner) {
        Stage scene = started(runner);
        GamepadManager gamepads = scene.inputs().getGamepadManager();
        Gamepad gamepad = gamepads.connectVirtual();
        try {
            runner.frames(1);
            gamepad.simulateButton(Gamepad.BUTTON_START, 1);
            runner.frames(2);
            assertInstanceOf(Pause.class, scene.screens().top());
            gamepad.simulateButton(Gamepad.BUTTON_START, 1);
            runner.frames(2);
            assertTrue(scene.screens().isEmpty());
        } finally {
            gamepads.disconnectVirtual(gamepad);
            runner.frames(1);
        }
    }

    // A panel over a game that goes on: Start pauses, Escape closes the panel, which finds its selection again
    @Test
    void startPausesOverAPanel(SceneRunner runner) {
        Stage scene = started(runner);
        MenuScreen panel = new MenuScreen().add("One").add("Two");
        panel.setPausesGame(false);
        scene.screens().open(panel);
        GamepadManager gamepads = scene.inputs().getGamepadManager();
        Gamepad gamepad = gamepads.connectVirtual();
        try {
            runner.frames(2).key(GLFW_KEY_DOWN, 1).frames(2);
            assertEquals("Two", panel.menu().selected().label());
            assertFalse(scene.engine().time().game().isPaused());

            gamepad.simulateButton(Gamepad.BUTTON_START, 1);
            runner.frames(2);
            assertInstanceOf(Pause.class, scene.screens().top());
            assertTrue(scene.engine().time().game().isPaused());
            gamepad.simulateButton(Gamepad.BUTTON_START, 1);
            runner.frames(2);
            assertSame(panel, scene.screens().top());
            assertEquals("Two", panel.menu().selected().label());

            runner.key(GLFW_KEY_ESCAPE, 1).frames(2);
            assertTrue(scene.screens().isEmpty());
            runner.key(GLFW_KEY_ESCAPE, 1).frames(2);
            assertInstanceOf(Pause.class, scene.screens().top());
        } finally {
            gamepads.disconnectVirtual(gamepad);
            runner.frames(1);
        }
    }

    @Test
    void theKeyThatResumesDoesNotJump(SceneRunner runner) {
        runner.start(Game::new).untilLoaded().frames(2);
        Game scene = (Game) runner.scene();
        assertInstanceOf(MenuScreen.class, scene.screens().openPause());
        runner.frames(2).keyHold(GLFW_KEY_SPACE).frames(3);
        assertTrue(scene.screens().isEmpty());
        runner.frames(3).keyRelease(GLFW_KEY_SPACE).frames(2);
        assertFalse(scene.jumpSeen);
        runner.keyHold(GLFW_KEY_SPACE).frames(2);
        assertTrue(scene.jumpHeld);
        runner.keyRelease(GLFW_KEY_SPACE).frames(1);
    }

    @Test
    void theKeyThatChangesTheSceneDoesNotJump(SceneRunner runner) {
        runner.start(Game::new).untilLoaded().frames(2);
        Scene first = runner.scene();
        first.screens().openPause();
        runner.frames(2).key(GLFW_KEY_DOWN, 1).frames(2).keyHold(GLFW_KEY_SPACE).frames(2).untilLoaded().frames(3);
        Game next = (Game) runner.scene();
        assertNotSame(first, next);
        runner.keyRelease(GLFW_KEY_SPACE).frames(2);
        assertFalse(next.jumpSeen);
        runner.keyHold(GLFW_KEY_SPACE).frames(2);
        assertTrue(next.jumpHeld);
        runner.keyRelease(GLFW_KEY_SPACE).frames(1);
    }

    // The same without any screen: the scene is left by the press itself
    @Test
    void aSceneLeftByAPressGivesNoneToTheNext(SceneRunner runner) {
        runner.start(Game::new).untilLoaded().frames(2);
        Game first = (Game) runner.scene();
        runner.keyHold(GLFW_KEY_SPACE).frames(2);
        assertTrue(first.jumpHeld);
        first.leave();
        runner.frames(2).untilLoaded().frames(3);
        Game next = (Game) runner.scene();
        assertNotSame(first, next);
        assertFalse(next.jumpSeen);
        runner.keyRelease(GLFW_KEY_SPACE).frames(1);
    }

    @Test
    void theCodeOpensAPauseWithItsMessage(SceneRunner runner) {
        Stage scene = started(runner);
        MenuScreen lost = scene.screens().openPause(new MenuScreen().setMessage("Gamepad unplugged").add("Resume"));
        runner.frames(2);
        assertSame(lost, scene.screens().top());
        assertEquals("Gamepad unplugged", lost.message());
        GamepadManager gamepads = scene.inputs().getGamepadManager();
        Gamepad gamepad = gamepads.connectVirtual();
        try {
            runner.frames(1);
            gamepad.simulateButton(Gamepad.BUTTON_START, 1);
            runner.frames(2);
            assertTrue(scene.screens().isEmpty(), "Start closes it as the pause of the scene");
        } finally {
            gamepads.disconnectVirtual(gamepad);
            runner.frames(1);
        }
    }

    @Test
    void theFocusLostOpensIt(SceneRunner runner) {
        Stage scene = started(runner);
        Context context = scene.context().getContext();
        assertTrue(context.isFocused());
        runner.loseFocus().frames(2);
        assertFalse(context.isFocused());
        assertFalse(scene.context().isFocused());
        assertInstanceOf(Pause.class, scene.screens().top());

        runner.focusMainWindow().frames(2);
        assertFalse(scene.screens().isEmpty());
        runner.key(GLFW_KEY_ESCAPE, 1).frames(2);
        assertTrue(scene.screens().isEmpty());
    }

    @Test
    void anotherWindowOfTheGameKeepsIt(SceneRunner runner) {
        Stage scene = started(runner);
        Context context = scene.context().getContext();
        WindowContext tool = context.openWindow(new WindowConfig("Tool").setSize(100, 100).setPersistent(true),
                new Tool());
        runner.focus(tool).frames(2);
        assertTrue(tool.isFocused());
        assertFalse(scene.context().isFocused());
        assertTrue(context.isFocused());
        assertTrue(scene.screens().isEmpty());

        context.closeWindow(tool);
        runner.frames(2);
        assertTrue(scene.context().isFocused());
        assertTrue(scene.screens().isEmpty());
    }

    // A game that hides the cursor finds it hidden again, the console open meanwhile or not
    @Test
    void aPauseShowsTheCursor(SceneRunner runner) {
        Stage stage = started(runner);
        MouseManager mouse = stage.context().getMouseManager();
        long window = stage.context().getWindow().getInfo().getWindowId();
        mouse.setCursor(false);
        assertFalse(mouse.isCursorShown());

        Screen pause = stage.screens().openPause();
        runner.frames(1);
        assertTrue(mouse.isCursorShown());
        assertEquals(GLFW_CURSOR_NORMAL, glfwGetInputMode(window, GLFW_CURSOR));

        pause.close();
        runner.frames(1);
        assertFalse(mouse.isCursorShown());
        if (!MouseManager.isCaptureDisabled())
            assertEquals(GLFW_CURSOR_DISABLED, glfwGetInputMode(window, GLFW_CURSOR));
    }
}
