package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.main.Context;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.scenes.Scene;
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
}
