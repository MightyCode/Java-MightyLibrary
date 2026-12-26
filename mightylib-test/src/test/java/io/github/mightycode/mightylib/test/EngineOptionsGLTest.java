package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The options of the engine whose effect needs a window: the gamepads and the focus (simulated)
@MightySceneTest(config = SceneSoundsGLTest.Config.class, sources = "src/test/resources/scene-sounds")
class EngineOptionsGLTest {
    @AfterEach
    void tearDown(SceneRunner runner) {
        runner.engine().engine().options().resetAll();
    }

    @Test
    void theRumbleReachesTheGamepads(SceneRunner runner) {
        EngineOptions options = runner.engine().engine().options();
        GamepadManager gamepads = runner.engine().engine().contexts().getGamepadManager();
        options.set(EngineOptionKeys.RUMBLE, 0.5f);
        assertEquals(0.5f, gamepads.getRumbleScale());
        options.reset(EngineOptionKeys.RUMBLE);
        assertEquals(1, gamepads.getRumbleScale());
    }

    @Test
    void theSoundsAreSilentWithoutFocusIfThePlayerAsks(SceneRunner runner) {
        runner.toEmptyScene();
        ISound sound = runner.engine().engine().sound().play(new SoundSettings(Resources.FALLBACK_NAME).loop());
        runner.loseFocus().frames(3);
        assertFalse(sound.isVirtual());

        runner.engine().engine().options().set(EngineOptionKeys.MUTED_WITHOUT_FOCUS, true);
        runner.frames(3);
        assertTrue(sound.isVirtual());

        runner.focusMainWindow().frames(3);
        assertFalse(sound.isVirtual());
        sound.stop();
        runner.frames(2);
    }
}
