package io.github.mightycode.mightylib.inputs;

import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The color light (kept and given again at the reconnection) and the touchpads (read and simulated), with a fake source
class GamepadLightTouchpadTest {
    private FakeGamepadSource source;
    private GamepadManager manager;

    @BeforeEach
    void setUp() {
        source = new FakeGamepadSource();
        manager = new GamepadManager(source);
        manager.init();
    }

    private void tick() {
        manager.updateInputs(0.016f, true);
    }

    @Test
    void theColorIsKeptAndGivenAgainAtTheReconnection() {
        source.capabilities.put(0, IGamepadSource.CAP_RGB_LED);
        source.plug(0, true);
        tick();
        Gamepad gamepad = manager.getGamepad(0);
        assertTrue(gamepad.hasLight());
        assertFalse(gamepad.getLightColor(new Vector3f()), "None given yet");

        gamepad.setLightColor(1, 0.5f, 0);
        tick();
        tick();
        // Sent once
        assertEquals(List.of("0 1.0 0.5 0.0"), source.lights);

        source.unplug(0);
        tick();
        source.plug(0, true);
        tick();
        assertEquals(List.of("0 1.0 0.5 0.0", "0 1.0 0.5 0.0"), source.lights);
        Vector3f color = new Vector3f();
        assertTrue(gamepad.getLightColor(color));
        assertEquals(new Vector3f(1, 0.5f, 0), color);

        assertThrows(IllegalArgumentException.class, () -> gamepad.setLightColor(1.1f, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> gamepad.setLightColor(0, Float.NaN, 0));
    }

    @Test
    void aPadWithoutLightIsNotAsked() {
        source.plug(0, true);
        tick();
        Gamepad gamepad = manager.getGamepad(0);
        assertFalse(gamepad.hasLight());
        gamepad.setLightColor(0, 0, 1);
        tick();
        assertTrue(source.lights.isEmpty());
    }

    @Test
    void theColorOfAVirtualGamepadCanBeRead() {
        Gamepad gamepad = manager.connectVirtual();
        tick();
        assertTrue(gamepad.hasLight());
        gamepad.setLightColor(0, 1, 0);
        Vector3f color = new Vector3f();
        assertTrue(gamepad.getLightColor(color));
        assertEquals(1, color.y);
    }

    @Test
    void theFingersOfATouchpadAreReadEachTick() {
        source.touchpads.put(0, new int[]{2});
        source.plug(0, true);
        tick();
        Gamepad gamepad = manager.getGamepad(0);
        assertEquals(1, gamepad.touchpads());
        assertEquals(2, gamepad.touchpadFingers(0));
        assertEquals(0, gamepad.touchpadFingers(1));

        source.fingersDown.put("0 0 1", new float[]{0.25f, 0.75f});
        tick();
        Vector3f place = new Vector3f();
        assertFalse(gamepad.getTouchpadFinger(0, 0, place));
        assertTrue(gamepad.getTouchpadFinger(0, 1, place));
        assertEquals(new Vector3f(0.25f, 0.75f, 0.5f), place);
        assertFalse(gamepad.getTouchpadFinger(0, 2, place), "Out of range");

        source.fingersDown.clear();
        tick();
        assertFalse(gamepad.getTouchpadFinger(0, 1, place));

        source.unplug(0);
        tick();
        assertEquals(0, gamepad.touchpads());
    }

    @Test
    void aSimulatedFingerStaysSomeTicks() {
        Gamepad gamepad = manager.connectVirtual();
        tick();
        assertEquals(1, gamepad.touchpads());

        gamepad.simulateTouch(0, 1, 0.1f, 0.9f, 2);
        Vector3f place = new Vector3f();
        assertFalse(gamepad.getTouchpadFinger(0, 1, place), "From the next tick");
        tick();
        assertTrue(gamepad.getTouchpadFinger(0, 1, place));
        assertEquals(new Vector3f(0.1f, 0.9f, 1), place);
        tick();
        assertTrue(gamepad.getTouchpadFinger(0, 1, place));
        tick();
        assertFalse(gamepad.getTouchpadFinger(0, 1, place));

        assertThrows(IllegalArgumentException.class, () -> gamepad.simulateTouch(0, 2, 0.5f, 0.5f, 1));
        assertThrows(IllegalArgumentException.class, () -> gamepad.simulateTouch(1, 0, 0.5f, 0.5f, 1));
        assertThrows(IllegalArgumentException.class, () -> gamepad.simulateTouch(0, 0, 1.5f, 0.5f, 1));
        assertThrows(IllegalArgumentException.class, () -> gamepad.simulateTouch(0, 0, 0.5f, 0.5f, 0));
    }
}
