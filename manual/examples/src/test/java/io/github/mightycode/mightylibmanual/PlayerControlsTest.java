package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.text.DrawnTexts;
import io.github.mightycode.mightylib.inputs.Controls;
import io.github.mightycode.mightylib.inputs.EControlStatus;
import io.github.mightycode.mightylib.inputs.InputGroup;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.scenes.screen.OptionsScreen;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The example of the guide "Keys and buttons of the player": its rules, its page and the screen that asks for a key
@MightySceneTest(config = PlayerControlsTest.Config.class)
class PlayerControlsTest {
    private static final InputGroup KEYBOARD = InputGroup.of(InputScheme.KEYBOARD_MOUSE);

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return PlayerControls.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    // @start region=test
    @Test
    void theNextRunFindsTheKeysOfThePlayer(@TempDir Path player) {
        try (TestEngine engine = MightyTest.headless(new Config().get().setPlayerDataFolder(player.toString()))
                .start()) {
            engine.run(() -> {
                Controls controls = engine.engine().controls();
                assertTrue(controls.choose(PlayerControls.JUMP, KEYBOARD, 0, key(GLFW_KEY_F5)).isDone());
                // The rope keeps its key, and the pictures of the screen theirs
                assertEquals(EControlStatus.REFUSED,
                        controls.choose(PlayerControls.JUMP, KEYBOARD, 0, key(GLFW_KEY_E)).status());
                assertFalse(controls.choose(PlayerControls.JUMP, KEYBOARD, 0, key(GLFW_KEY_F12)).isDone());
            });
        }

        try (TestEngine engine = MightyTest.headless(new Config().get().setPlayerDataFolder(player.toString()))
                .start()) {
            Controls controls = engine.engine().controls();
            assertEquals("key:F5", format(controls.entries(PlayerControls.JUMP, KEYBOARD).get(0)));
        }
    }
    // @end

    private static void press(SceneRunner runner, int key) {
        runner.key(key, 1).frames(2);
    }

    private static List<String> texts(SceneRunner runner) {
        runner.frames(2);
        List<String> texts = new ArrayList<>();
        for (DrawnTexts.Entry entry : runner.engine().engine().drawnTexts().last())
            texts.add(entry.text());
        return texts;
    }

    @Test
    void theInputsAreChangedFromThePauseOrByAScreenOfTheGame(SceneRunner runner) {
        runner.toEmptyScene();
        Map<String, Integer> before = runner.leakSnapshot();
        Controls controls = runner.engine().engine().controls();
        runner.scene().screens().open(PlayerControls.pause(runner.scene()));
        runner.mouse(5, 5).frames(2);
        press(runner, GLFW_KEY_DOWN);
        press(runner, GLFW_KEY_ENTER);
        assertInstanceOf(OptionsScreen.class, runner.scene().screens().top());
        assertEquals("Controls", ((OptionsScreen) runner.scene().screens().top()).page());
        List<String> texts = texts(runner);
        assertTrue(texts.containsAll(List.of("Played with", "On foot", "Driving", "Throw the rope", "Map")),
                texts.toString());
        runner.scene().screens().closeAll();
        runner.frames(2);

        runner.scene().screens().open(new PlayerControls.JumpScreen(KEYBOARD));
        runner.frames(2);
        assertTrue(texts(runner).get(0).startsWith("Press the input of the jump"), texts(runner).toString());
        press(runner, GLFW_KEY_F6);
        assertEquals("key:F6", format(controls.entries(PlayerControls.JUMP, KEYBOARD).get(0)));
        assertEquals("F6: jump", PlayerControls.help(runner.scene().context().getInputManager()));
        assertTrue(texts(runner).get(0).contains("F6"), texts(runner).toString());

        runner.scene().screens().closeAll();
        controls.resetAll();
        runner.toEmptyScene();
        runner.assertNoLeak(before);
    }
}
