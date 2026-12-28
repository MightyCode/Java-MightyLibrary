package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.Context;
import io.github.mightycode.mightylib.main.DisplaySettings;
import io.github.mightycode.mightylib.main.EWindowMode;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.SceneArguments;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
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

    // A command that every scene of its class has, answered by the name of its context
    private static final class CommandScene extends Scene {
        CommandScene() {}

        @Override
        public void init(String[] args) {
            super.init(args);
            addCommand(new BaseCommand(Identifier.of("kitscenes", "where"), ECommandLevel.DEV, "The context") {
                @Override
                protected void syntax(CommandNode root) {
                    root.executes(context -> CommandResult.ok(context().getContext().getName()));
                }
            });
        }
    }

    // Keeps the arguments it was set with
    public static class ArgsScene extends Scene {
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

    // Its own class: the command scene names it, with its arguments
    public static final class RoomScene extends ArgsScene {}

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
            registry.scenes().register(Identifier.of("kitscenes", "room_scene"), RoomScene.class, RoomScene::new,
                    "Keeps the arguments it was set with, checked by the command", SceneArguments.create()
                            .required("room", Arguments.choice("sanctuary", "cave"), "The room")
                            .optional("arrival", Arguments.integer(1, 9), "The arrival point"));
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

    // Two tests that draw on the shared engine: whichever runs second starts at the first draw too
    private static void drawsFromTheStart(TestEngine engine) {
        SeededRandom game = engine.engine().random().game();
        assertEquals(TestEngine.RANDOM_SEED, engine.engine().random().seed());
        assertEquals(game.seed(), game.state());
        game.nextLong();
    }

    @Test
    void theDrawsStartAgainAtEachTest(TestEngine engine) {
        drawsFromTheStart(engine);
    }

    @Test
    void theDrawsOfAnotherTestAreForgotten(TestEngine engine) {
        drawsFromTheStart(engine);
        engine.engine().random().setSeed(99);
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

    // The arguments declared by the scene: checked before the change, words given as typed
    @Test
    void theSceneCommandChecksTheArgumentsTheSceneDeclares(SceneRunner runner) {
        runner.start("key_scene").untilLoaded();

        CommandResult refused = runner.execute("scene room_scene cave 12");
        assertFalse(refused.isSuccess());
        assertTrue(refused.getMessage().contains("<arrival>"), refused.getMessage());
        CommandResult missing = runner.execute("scene room_scene");
        assertFalse(missing.isSuccess());
        assertTrue(missing.getMessage().contains("scene kitscenes:room_scene <room> [arrival]"), missing.getMessage());
        assertEquals("room", missing.getData().getJSONArray("arguments").getJSONObject(0).getString("name"));
        runner.frames(2);
        assertInstanceOf(KeyScene.class, runner.scene());

        CommandResult accepted = runner.execute("scene room_scene CAVE 03");
        assertTrue(accepted.isSuccess(), accepted.getMessage());
        runner.untilLoaded();
        RoomScene scene = assertInstanceOf(RoomScene.class, runner.scene());
        assertArrayEquals(new String[]{"CAVE", "03"}, scene.launchArgs);
        assertFalse(runner.execute("scene").getData().isNull("arguments"));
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

    // The one of the window the commands target runs
    @Test
    void theScenesOfTwoContextsHaveTheSameCommand(TestEngine engine, SceneRunner runner) {
        List<Context> opened = new ArrayList<>();
        try {
            for (String name : List.of("kit-first", "kit-second"))
                opened.add(engine.engine().openContext(name, new WindowConfig(name).setSize(64, 64),
                        CommandScene::new));
            runner.frames(2);
            for (Context context : opened) {
                engine.engine().setCommandWindow(context.getMainWindow());
                // As from the console: run by the test, it would target the main window
                CompletableFuture<CommandResult> answer = engine.engine().commands().submit("where");
                runner.frames(1);
                CommandResult result = answer.join();
                assertTrue(result.isSuccess(), result.getMessage());
                assertEquals(context.getName(), result.getMessage());
            }
        } finally {
            engine.engine().setCommandWindow(null);
            opened.forEach(Context::requestClose);
            runner.frames(2);
        }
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
