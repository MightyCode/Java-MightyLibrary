package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.scenes.screen.ConfirmOptionsScreen;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The example of the guide "Options of the player", for its display: a change is asked about, kept or undone
@MightySceneTest(config = DisplayOptionsTest.Config.class)
class DisplayOptionsTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return DisplayOptions.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    private static void key(SceneRunner runner, int key) {
        runner.key(key, 1).frames(2);
    }

    @Test
    void aChangeIsKeptOnceConfirmed(SceneRunner runner) {
        runner.toEmptyScene();
        Map<String, Integer> before = runner.leakSnapshot();
        EngineOptions options = runner.engine().engine().options();
        Screen page = runner.scene().screens().open(new DisplayOptions.DisplayPage());
        runner.mouse(5, 5).frames(2);

        key(runner, GLFW_KEY_DOWN);
        key(runner, GLFW_KEY_RIGHT);
        key(runner, GLFW_KEY_RIGHT);
        key(runner, GLFW_KEY_LEFT);
        assertTrue(options.isDefault(DisplayOptions.INTERFACE_SIZE), "chosen, not applied");
        key(runner, GLFW_KEY_DOWN);
        key(runner, GLFW_KEY_ENTER);
        assertEquals(1.25f, options.get(DisplayOptions.INTERFACE_SIZE), 1e-5f);
        assertInstanceOf(ConfirmOptionsScreen.class, runner.scene().screens().top());

        // "Revert" is selected at the opening
        key(runner, GLFW_KEY_ENTER);
        assertSame(page, runner.scene().screens().top());
        assertTrue(options.isDefault(DisplayOptions.INTERFACE_SIZE));

        // The button has nothing to apply anymore: the size is selected again
        key(runner, GLFW_KEY_RIGHT);
        key(runner, GLFW_KEY_DOWN);
        key(runner, GLFW_KEY_ENTER);
        key(runner, GLFW_KEY_UP);
        key(runner, GLFW_KEY_ENTER);
        assertSame(page, runner.scene().screens().top());
        assertEquals(1.25f, options.get(DisplayOptions.INTERFACE_SIZE), 1e-5f);
        assertEquals(List.of(), options.unconfirmed());
        options.resetAll();
        options.confirm();

        runner.scene().screens().closeAll();
        runner.toEmptyScene();
        runner.assertNoLeak(before);
    }

    @Test
    void theCabinetHasNoDisplayOption() {
        try (TestEngine engine = MightyTest.headless(DisplayOptions.cabinet()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            assertFalse(engine.engine().options().list().contains(EngineOptionKeys.DISPLAY_MODE));
            assertTrue(engine.engine().options().list().contains(DisplayOptions.INTERFACE_SIZE));
        }
    }
}
