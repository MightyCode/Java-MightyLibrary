package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// The letters of the layout of the machine, read where GLFW keeps their names (DeviceUsesTest changes a made up layout)
@MightySceneTest(config = KeyboardLayoutGLTest.Config.class)
class KeyboardLayoutGLTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    @Test
    void theLettersAreReadOnceForALayoutThatStays(SceneRunner runner) {
        runner.frames(1);
        KeyboardManager keyboard = runner.inputs().getKeyboardManager();
        int version = keyboard.layoutVersion();
        assertTrue(version > 0, "no name of a letter was read");
        int texts = runner.inputs().textsVersion();
        runner.frames(3);
        assertEquals(version, keyboard.layoutVersion());
        assertEquals(texts, runner.inputs().textsVersion());
    }
}
