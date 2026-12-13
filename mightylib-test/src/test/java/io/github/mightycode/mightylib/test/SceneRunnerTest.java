package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.Context;
import io.github.mightycode.mightylib.main.DisplaySettings;
import io.github.mightycode.mightylib.main.EWindowMode;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.Scene;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Paths;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// The engine with a hidden window: a scene of the tests loaded, frames, a simulated key, no leak
@MightySceneTest(config = SceneRunnerTest.Config.class)
class SceneRunnerTest {
    // Counts the frames where SPACE was pressed
    public static final class KeyScene extends Scene {
        int pressed;

        @Override
        public void update() {
            super.update();
            if (context().getInputManager().getKeyboardManager().keyPressed(GLFW.GLFW_KEY_SPACE))
                ++pressed;
        }
    }

    // Counts the frames where the right button is down, and its presses
    public static final class MouseScene extends Scene {
        int down;
        int pressed;

        @Override
        public void update() {
            super.update();
            if (context().getMouseManager().getButton(GLFW.GLFW_MOUSE_BUTTON_RIGHT))
                ++down;
            if (context().getMouseManager().buttonPressed(GLFW.GLFW_MOUSE_BUTTON_RIGHT))
                ++pressed;
        }
    }

    // Opens a second context and never closes it
    public static final class ContextScene extends Scene {
        Context opened;

        @Override
        public void launch(String[] args) {
            super.launch(args);
            opened = engine().openContext("kit-leaked", new WindowConfig("Leaked").setSize(64, 64), EmptyTestScene::new);
        }
    }

    // Keeps the arguments it was set with
    public static final class ArgsScene extends Scene {
        String[] initArgs;
        String[] launchArgs;

        @Override
        public void init(String[] args) {
            initArgs = args;
        }

        @Override
        public void launch(String[] args) {
            super.launch(args);
            launchArgs = args;
        }
    }

    static final class Plugin implements IPlugin {
        @Override
        public String namespace() {
            return "kitscenes";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.scenes().register(Identifier.of("kitscenes", "key_scene"), KeyScene.class, KeyScene::new,
                    "Counts the presses of SPACE");
            registry.scenes().register(Identifier.of("kitscenes", "mouse_scene"), MouseScene.class, MouseScene::new,
                    "Counts the frames where the right button is down");
            registry.scenes().register(Identifier.of("kitscenes", "context_scene"), ContextScene.class,
                    ContextScene::new, "Opens a second context and never closes it");
            registry.scenes().register(Identifier.of("kitscenes", "args_scene"), ArgsScene.class, ArgsScene::new,
                    "Keeps the arguments it was set with");
        }
    }

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            // The display of a game in borderless fullscreen with vsync: the kit makes it a windowed one without vsync
            return new EngineConfig()
                    .setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                    .setDisplay(new DisplaySettings(EWindowMode.BORDERLESS).setVsync(true))
                    .addPlugin(new Plugin());
        }
    }

    @Test
    void theWindowIsWindowedWithoutVsync(TestEngine engine) {
        DisplaySettings display = engine.engine().contexts().requireMainWindow().getWindow().getDisplay();
        assertEquals(EWindowMode.WINDOWED, display.getMode());
        assertFalse(display.isVsync());
    }

    @Test
    void theSceneCommandWithoutArgumentsGivesAnEmptyArray(SceneRunner runner) {
        assertTrue(runner.execute("scene args_scene").isSuccess());
        runner.untilLoaded();
        ArgsScene scene = assertInstanceOf(ArgsScene.class, runner.scene());
        assertArrayEquals(new String[0], scene.initArgs);
        assertArrayEquals(new String[0], scene.launchArgs);
    }

    @Test
    void theSceneCommandGivesItsWordsAsTyped(SceneRunner runner) {
        assertTrue(runner.execute("scene args_scene Sanctuary 01").isSuccess());
        runner.untilLoaded();
        ArgsScene scene = assertInstanceOf(ArgsScene.class, runner.scene());
        assertArrayEquals(new String[]{"Sanctuary", "01"}, scene.initArgs);
        assertArrayEquals(new String[]{"Sanctuary", "01"}, scene.launchArgs);
    }

    @Test
    void aSceneIsLoadedAndReadsASimulatedKey(SceneRunner runner) {
        runner.start("key_scene").untilLoaded();
        KeyScene scene = assertInstanceOf(KeyScene.class, runner.scene());

        runner.frames(2);
        assertEquals(0, scene.pressed);
        runner.key(GLFW.GLFW_KEY_SPACE, 1).frames(3);
        assertEquals(1, scene.pressed);
    }

    // Held at every frame until released, pressed once, then up for good
    @Test
    void aMouseButtonIsHeldUntilReleased(SceneRunner runner) {
        runner.start("mouse_scene").untilLoaded();
        MouseScene scene = assertInstanceOf(MouseScene.class, runner.scene());

        runner.mouseHold(GLFW.GLFW_MOUSE_BUTTON_RIGHT).frames(2);
        int held = scene.down;
        assertTrue(held >= 1, "down from the next tick");
        runner.frames(10);
        assertEquals(held + 10, scene.down);
        assertEquals(1, scene.pressed);

        runner.mouseRelease(GLFW.GLFW_MOUSE_BUTTON_RIGHT).frames(2);
        int released = scene.down;
        runner.frames(5);
        assertEquals(released, scene.down);
        assertEquals(1, scene.pressed);
    }

    // The inputs of a tick are computed at its start: what is simulated between two ticks acts in the first one (as a
    // real key read by the last frame), not one tick later
    @Test
    void aSimulatedInputActsInTheFirstTick(SceneRunner runner) {
        runner.start("mouse_scene").untilLoaded();
        MouseScene scene = assertInstanceOf(MouseScene.class, runner.scene());
        runner.mouseHold(GLFW.GLFW_MOUSE_BUTTON_RIGHT).frames(1);
        assertEquals(1, scene.down);
        assertEquals(1, scene.pressed);
        runner.mouseRelease(GLFW.GLFW_MOUSE_BUTTON_RIGHT).frames(1);
        assertEquals(1, scene.down);

        runner.start("key_scene").untilLoaded();
        KeyScene keys = assertInstanceOf(KeyScene.class, runner.scene());
        runner.key(GLFW.GLFW_KEY_SPACE, 1).frames(1);
        assertEquals(1, keys.pressed);
    }

    // Every simulated input of the window released at once, from the next ticks
    @Test
    void releaseInputsReleasesWhatIsHeld(SceneRunner runner) {
        runner.start("mouse_scene").untilLoaded();
        MouseScene scene = assertInstanceOf(MouseScene.class, runner.scene());
        runner.mouseHold(GLFW.GLFW_MOUSE_BUTTON_RIGHT).keyHold(GLFW.GLFW_KEY_SPACE).frames(3);
        assertTrue(scene.down >= 1);
        assertTrue(runner.inputs().getKeyboardManager().getKeyState(GLFW.GLFW_KEY_SPACE));

        runner.releaseInputs().frames(2);
        int down = scene.down;
        runner.frames(5);
        assertEquals(down, scene.down);
        assertFalse(runner.inputs().getMouseManager().getButton(GLFW.GLFW_MOUSE_BUTTON_RIGHT));
        assertFalse(runner.inputs().getKeyboardManager().getKeyState(GLFW.GLFW_KEY_SPACE));
    }

    @Test
    void theEngineStartsOnTheEmptyScene(SceneRunner runner, TestEngine engine) {
        assertInstanceOf(EmptyTestScene.class, runner.scene());
        assertSame(engine, runner.engine());
        assertTrue(engine.execute("gl").isSuccess());
    }

    @Test
    void aContextLeftOpenIsALeak(SceneRunner runner) {
        Map<String, Integer> before = runner.leakSnapshot();
        runner.start("context_scene").untilLoaded();
        ContextScene scene = assertInstanceOf(ContextScene.class, runner.scene());
        runner.frames(2).toEmptyScene();

        AssertionError error = assertThrows(AssertionError.class, () -> runner.assertNoLeak(before));
        assertTrue(error.getMessage().contains("windows.contexts 1->2"), error.getMessage());
        assertTrue(error.getMessage().contains("windows.kit-leaked.windows 0->1"), error.getMessage());

        // Closed by the test: no leak for the extension
        scene.opened.requestClose();
        runner.frames(2);
        runner.assertNoLeak(before);
    }

    @Test
    void aLeakIsNamed(SceneRunner runner) {
        Map<String, Integer> before = runner.leakSnapshot();
        Map<String, Integer> changed = new java.util.TreeMap<>(before);
        changed.merge("gl.Texture", 1, Integer::sum);

        AssertionError error = assertThrows(AssertionError.class, () -> runner.assertNoLeak(changed));
        assertTrue(error.getMessage().contains("gl.Texture"), error.getMessage());
    }
}
