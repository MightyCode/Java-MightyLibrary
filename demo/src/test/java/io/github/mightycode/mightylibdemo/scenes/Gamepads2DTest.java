package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.inputs.EGamepadType;
import io.github.mightycode.mightylib.inputs.EGyroAxis;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

// What the buttons of Gamepads2D do, without GL: a virtual gamepad on an engine of the kit (no real gamepad)
class Gamepads2DTest {
    @TempDir
    Path game;

    private TestEngine engine;
    private GamepadManager gamepads;
    private Gamepad gamepad;
    private Gamepads2D.Controls controls;

    @BeforeEach
    void setUp() {
        engine = MightyTest.headless(new EngineConfig().setResourcesFolder(game.toString())).start();
        gamepads = new GamepadManager();
        gamepads.init();
        gamepad = gamepads.connectVirtual(EGamepadType.PS5);
        gamepads.updateInputs();
        controls = new Gamepads2D.Controls(engine.engine().options(), 100, 100);
    }

    @AfterEach
    void tearDown() {
        gamepads.unload();
        engine.close();
    }

    // A press read by the controls, then the tick after it
    private void press(int button) {
        gamepad.simulateButton(button, 1);
        gamepads.updateInputs();
        controls.update(gamepads, 0, 0);
        gamepads.updateInputs();
    }

    @Test
    void aPressAsksARumble() {
        press(Gamepad.BUTTON_SOUTH);
        assertTrue(gamepad.getRumbleHigh() > 0);

        press(Gamepad.BUTTON_LEFT_SHOULDER);
        assertTrue(gamepad.getRumbleLeftTrigger() > 0);
        assertEquals(0, gamepad.getRumbleRightTrigger());
    }

    @Test
    void thePurrStaysUnderAnImpact() {
        press(Gamepad.BUTTON_WEST);
        assertEquals(0.25f, gamepad.getRumbleLow(), 1e-5f);
        press(Gamepad.BUTTON_NORTH);
        // Both at once: the purr on the low motor, the impact on the high one
        assertEquals(0.25f, gamepad.getRumbleLow(), 1e-5f);
        assertEquals(1, gamepad.getRumbleHigh(), 1e-5f);

        press(Gamepad.BUTTON_WEST);
        assertEquals(0, gamepad.getRumbleLow());
    }

    @Test
    void theDpadChangesTheOption() {
        EngineOptions options = engine.engine().options();
        options.set(EngineOptionKeys.RUMBLE, 0.5f);
        press(Gamepad.BUTTON_DPAD_UP);
        assertEquals(0.6f, options.get(EngineOptionKeys.RUMBLE), 1e-5f);
        press(Gamepad.BUTTON_DPAD_DOWN);
        press(Gamepad.BUTTON_DPAD_DOWN);
        assertEquals(0.4f, options.get(EngineOptionKeys.RUMBLE), 1e-5f);
    }

    @Test
    void theGyroscopeMovesTheCrosshair() {
        press(Gamepad.BUTTON_START);
        assertTrue(gamepads.isSensorsEnabled());

        // The pad turns left: the crosshair goes left, as the scene reads it
        gamepad.simulateGyro(0, 2, 0, 1);
        // A tick of the engine: 2 rad/s times its duration
        engine.advance(0.1f).step();
        gamepads.updateInputs();
        float yaw = gamepads.getGyroDelta(EGyroAxis.YAW, GamepadManager.ANY_PLAYER);
        assertTrue(yaw > 0.1f, "turned by " + yaw);
        controls.update(gamepads, -yaw * 900, 0);
        assertEquals(100 - yaw * 900, controls.aim.x, 1e-2f);

        press(Gamepad.BUTTON_LEFT_STICK);
        assertEquals(100, controls.aim.x);
    }

    @Test
    void theCrosshairStaysInItsRegion() {
        // Far to the left and below: brought back to the left and bottom edges
        controls.update(gamepads, -500, 500);
        controls.clamp(50, 60, 150, 140);
        assertEquals(50, controls.aim.x);
        assertEquals(140, controls.aim.y);

        // Inside: unchanged
        press(Gamepad.BUTTON_LEFT_STICK);
        controls.clamp(50, 60, 150, 140);
        assertEquals(100, controls.aim.x);
        assertEquals(100, controls.aim.y);
    }

    @Test
    void theRightStickCyclesTheColorOfTheLight() {
        press(Gamepad.BUTTON_RIGHT_STICK);
        Vector3f color = new Vector3f();
        assertTrue(gamepad.getLightColor(color));
        assertEquals(new Vector3f(1, 0, 0), color);
        press(Gamepad.BUTTON_RIGHT_STICK);
        gamepad.getLightColor(color);
        assertEquals(new Vector3f(0, 1, 0), color);
    }
}
