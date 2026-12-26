package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.inputs.EGamepadType;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

// The example of the guide "Gamepads", with virtual gamepads on an engine of the test kit (no real gamepad, no GL)
class GamepadFeedbackTest {
    @TempDir
    Path game;

    private TestEngine engine;
    private GamepadManager gamepads;

    @BeforeEach
    void setUp() {
        engine = MightyTest.headless(GamepadFeedback.config().setResourcesFolder(game.toString())).start();
        gamepads = new GamepadManager();
        gamepads.init();
    }

    @AfterEach
    void tearDown() {
        gamepads.unload();
        engine.close();
    }

    private Gamepad connect(EGamepadType type) {
        Gamepad gamepad = gamepads.connectVirtual(type);
        gamepads.updateInputs();
        return gamepad;
    }

    @Test
    void thePromptNamesTheButtonOfTheModel() {
        assertEquals("Press A to jump", GamepadFeedback.jumpPrompt(connect(EGamepadType.XBOX_ONE)));
        assertEquals("Press B to jump", GamepadFeedback.jumpPrompt(connect(EGamepadType.SWITCH_PRO)));
        assertEquals("Press CROSS to jump", GamepadFeedback.jumpPrompt(connect(EGamepadType.PS5)));
    }

    @Test
    void theRumbleReachesThePadsOfThePlayers() {
        Gamepad first = connect(EGamepadType.XBOX_ONE);
        Gamepad second = connect(EGamepadType.XBOX_ONE);

        GamepadFeedback.onHit(gamepads, 1);
        gamepads.updateInputs();
        assertEquals(0, first.getRumbleHigh());
        assertEquals(0.9f, second.getRumbleHigh(), 1e-5f);

        GamepadFeedback.onExplosion(gamepads);
        gamepads.updateInputs();
        assertEquals(1, first.getRumbleLow(), 1e-5f);

        int handle = GamepadFeedback.startEngine(first);
        assertTrue(first.isRumbling(handle));
        GamepadFeedback.stopEngine(first, handle);
        assertFalse(first.isRumbling(handle));
    }

    @Test
    void thePauseAndTheSettingOfThePlayer() {
        Gamepad gamepad = connect(EGamepadType.XBOX_ONE);
        GamepadFeedback.setRumble(engine.engine(), 0.8f);
        assertEquals(0.8f, engine.engine().options().get(EngineOptionKeys.RUMBLE), 1e-5f);

        GamepadFeedback.setRumbleOf(gamepads, 0, 0.5f);
        GamepadFeedback.onHit(gamepads, 0);
        gamepads.updateInputs();
        assertEquals(0.45f, gamepad.getRumbleHigh(), 1e-5f);

        GamepadFeedback.onPause(gamepads, true);
        gamepads.updateInputs();
        assertEquals(0, gamepad.getRumbleHigh());
        GamepadFeedback.onPause(gamepads, false);
        gamepads.updateInputs();
        assertEquals(0.45f, gamepad.getRumbleHigh(), 1e-5f);
    }

    @Test
    void theSensorsAreOnWhenAsked() {
        Gamepad gamepad = connect(EGamepadType.SWITCH_PRO);
        assertFalse(gamepad.isSensorsEnabled());
        GamepadFeedback.setGyroAiming(gamepads, true);
        assertTrue(gamepad.isSensorsEnabled());
    }
}
