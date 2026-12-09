package io.github.mightycode.mightylib.inputs;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

class GamepadManagerTest {

    private FakeGamepadSource source;
    private GamepadManager manager;

    @BeforeEach
    void setUp() {
        source = new FakeGamepadSource();
        manager = new GamepadManager(source);
    }

    @Test
    void mappingsAreSentToTheSource() {
        assertTrue(manager.addMappings("guid,Pad,a:b0\n"));
        assertEquals("guid,Pad,a:b0\n", source.addedMappings.get(0));

        assertFalse(manager.addMappings(""), "An empty text holds no mapping");
    }

    @Test
    void gamepadsAlreadyPluggedAreFoundAtInit() {
        source.plug(0, true);
        manager.init();
        assertTrue(manager.getConnectedGamepads().isEmpty(), "Applied at the next updateInputs");

        manager.updateInputs();
        Gamepad gamepad = manager.getGamepad(0);
        assertTrue(gamepad.isConnected());
        assertTrue(gamepad.connectedThisTick());
        assertEquals("Fake 0", gamepad.getName());
        assertEquals(0, gamepad.getPlayer());
        assertSame(gamepad, manager.getPlayerGamepad(0));

        manager.updateInputs();
        assertFalse(gamepad.connectedThisTick(), "The flag lasts one tick");
    }

    @Test
    void buttonsArePressedHeldAndReleased() {
        manager.init();
        source.plug(0, true);
        manager.updateInputs();

        source.buttons.get(0)[GLFW_GAMEPAD_BUTTON_A] = true;
        manager.updateInputs();
        Gamepad gamepad = manager.getGamepad(0);
        assertTrue(gamepad.getButton(GLFW_GAMEPAD_BUTTON_A));
        assertTrue(gamepad.buttonPressed(GLFW_GAMEPAD_BUTTON_A));
        assertTrue(manager.buttonPressed(GLFW_GAMEPAD_BUTTON_A, GamepadManager.ANY_PLAYER));
        assertTrue(manager.buttonPressed(GLFW_GAMEPAD_BUTTON_A, 0));
        assertFalse(manager.buttonPressed(GLFW_GAMEPAD_BUTTON_A, 1));

        manager.updateInputs();
        assertTrue(gamepad.getButton(GLFW_GAMEPAD_BUTTON_A));
        assertFalse(gamepad.buttonPressed(GLFW_GAMEPAD_BUTTON_A));

        source.buttons.get(0)[GLFW_GAMEPAD_BUTTON_A] = false;
        manager.updateInputs();
        assertTrue(gamepad.buttonReleased(GLFW_GAMEPAD_BUTTON_A));
        assertTrue(manager.buttonReleased(GLFW_GAMEPAD_BUTTON_A, GamepadManager.ANY_PLAYER));
    }

    @Test
    void playersFollowTheConnectionOrderAndAreKeptOnReconnection() {
        manager.init();
        source.plug(3, true);
        source.plug(1, true);
        manager.updateInputs();
        assertEquals(0, manager.getGamepad(3).getPlayer());
        assertEquals(1, manager.getGamepad(1).getPlayer());

        source.unplug(3);
        manager.updateInputs();
        assertNull(manager.getPlayerGamepad(0));
        assertTrue(manager.getGamepad(3).disconnectedThisTick());
        assertEquals(0, manager.getGamepad(3).getPlayer(), "A disconnected gamepad keeps its last player");

        source.plug(3, true);
        manager.updateInputs();
        assertSame(manager.getGamepad(3), manager.getPlayerGamepad(0), "Takes back its player");
    }

    @Test
    void newGamepadTakesTheLowestFreePlayer() {
        manager.init();
        source.plug(0, true);
        source.plug(1, true);
        manager.updateInputs();

        source.unplug(0);
        manager.updateInputs();
        source.plug(2, true);
        manager.updateInputs();
        assertEquals(0, manager.getGamepad(2).getPlayer());

        // Its player is taken : the first one gets a new player
        source.plug(0, true);
        manager.updateInputs();
        assertEquals(2, manager.getGamepad(0).getPlayer());
    }

    @Test
    void assignPlayerSwapsThePlayers() {
        manager.init();
        source.plug(0, true);
        source.plug(1, true);
        manager.updateInputs();

        manager.assignPlayer(manager.getGamepad(1), 0);
        assertEquals(0, manager.getGamepad(1).getPlayer());
        assertEquals(1, manager.getGamepad(0).getPlayer());
        assertSame(manager.getGamepad(0), manager.getPlayerGamepad(1));
    }

    @Test
    void noAutoAssignLeavesGamepadsWithoutPlayer() {
        manager.setAutoAssign(false);
        manager.init();
        source.plug(0, true);
        manager.updateInputs();

        Gamepad gamepad = manager.getGamepad(0);
        assertEquals(Gamepad.NO_PLAYER, gamepad.getPlayer());
        assertNull(manager.getPlayerGamepad(0));

        manager.assignPlayer(gamepad, 2);
        assertSame(gamepad, manager.getPlayerGamepad(2));
        assertEquals(3, manager.getPlayerSlots());

        manager.unassignPlayer(gamepad);
        assertNull(manager.getPlayerGamepad(2));
    }

    @Test
    void unmappedJoystickIsConnectedWithoutPlayer() {
        manager.init();
        source.plug(0, false);
        manager.updateInputs();

        Gamepad joystick = manager.getGamepad(0);
        assertTrue(joystick.isConnected());
        assertFalse(joystick.isMapped());
        assertEquals(Gamepad.NO_PLAYER, joystick.getPlayer());
        assertThrows(IllegalArgumentException.class, () -> manager.assignPlayer(joystick, 0));
    }

    @Test
    void disconnectionReleasesTheHeldButtons() {
        manager.init();
        source.plug(0, true);
        manager.updateInputs();
        source.buttons.get(0)[GLFW_GAMEPAD_BUTTON_B] = true;
        manager.updateInputs();

        source.unplug(0);
        manager.updateInputs();
        assertFalse(manager.getButton(GLFW_GAMEPAD_BUTTON_B, GamepadManager.ANY_PLAYER));
        assertTrue(manager.buttonReleased(GLFW_GAMEPAD_BUTTON_B, GamepadManager.ANY_PLAYER));

        manager.updateInputs();
        assertFalse(manager.buttonReleased(GLFW_GAMEPAD_BUTTON_B, GamepadManager.ANY_PLAYER));
    }

    @Test
    void lostReadIsSeenAsDisconnection() {
        manager.init();
        source.plug(0, true);
        manager.updateInputs();

        // Gone without callback
        source.callback = null;
        source.unplug(0);
        manager.updateInputs();
        assertFalse(manager.getGamepad(0).isConnected());
        assertTrue(manager.getConnectedGamepads().isEmpty());
    }

    @Test
    void sticksUseARadialDeadZone() {
        manager.init();
        source.plug(0, true);
        manager.updateInputs();
        Gamepad gamepad = manager.getGamepad(0);

        float[] axes = source.axes.get(0);
        axes[GLFW_GAMEPAD_AXIS_LEFT_X] = 0.15f;
        axes[GLFW_GAMEPAD_AXIS_LEFT_Y] = -0.1f;
        manager.updateInputs();
        assertEquals(0, gamepad.getAxis(GLFW_GAMEPAD_AXIS_LEFT_X));
        assertEquals(0, gamepad.getAxis(GLFW_GAMEPAD_AXIS_LEFT_Y));
        assertFalse(gamepad.isAnyInputActive());

        axes[GLFW_GAMEPAD_AXIS_LEFT_X] = 1;
        axes[GLFW_GAMEPAD_AXIS_LEFT_Y] = 0;
        manager.updateInputs();
        assertEquals(1, gamepad.getAxis(GLFW_GAMEPAD_AXIS_LEFT_X), 1e-6);

        // Halfway between the dead zone and the border
        axes[GLFW_GAMEPAD_AXIS_LEFT_X] = 0;
        axes[GLFW_GAMEPAD_AXIS_LEFT_Y] = -0.6f;
        manager.updateInputs();
        assertEquals(-0.5f, gamepad.getAxis(GLFW_GAMEPAD_AXIS_LEFT_Y), 1e-6);

        // A raw diagonal beyond 1 is clamped to a length of 1
        axes[GLFW_GAMEPAD_AXIS_LEFT_X] = 1;
        axes[GLFW_GAMEPAD_AXIS_LEFT_Y] = 1;
        manager.updateInputs();
        float x = gamepad.getAxis(GLFW_GAMEPAD_AXIS_LEFT_X);
        float y = gamepad.getAxis(GLFW_GAMEPAD_AXIS_LEFT_Y);
        assertEquals(1, Math.sqrt(x * x + y * y), 1e-6);
    }

    @Test
    void triggersGoFromZeroToOne() {
        manager.init();
        source.plug(0, true);
        manager.updateInputs();
        Gamepad gamepad = manager.getGamepad(0);
        assertEquals(0, gamepad.getAxis(GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER));

        source.axes.get(0)[GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER] = 1;
        manager.updateInputs();
        assertEquals(1, gamepad.getAxis(GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER), 1e-6);

        // 0.55 once normalized, 0.5 after the dead zone of 0.1
        source.axes.get(0)[GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER] = 0.1f;
        manager.updateInputs();
        assertEquals(0.5f, gamepad.getAxis(GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER), 1e-6);
    }

    @Test
    void anyPlayerAxisIsTheFarthestFromZero() {
        manager.init();
        source.plug(0, true);
        source.plug(1, true);
        manager.updateInputs();

        source.axes.get(0)[GLFW_GAMEPAD_AXIS_LEFT_X] = 0.6f;
        source.axes.get(1)[GLFW_GAMEPAD_AXIS_LEFT_X] = -1f;
        manager.updateInputs();
        assertEquals(-1, manager.getAxis(GLFW_GAMEPAD_AXIS_LEFT_X, GamepadManager.ANY_PLAYER), 1e-6);
        assertEquals(0.5f, manager.getAxis(GLFW_GAMEPAD_AXIS_LEFT_X, 0), 1e-6);
    }

    @Test
    void anyPlayerPressIsIgnoredWhileAnotherGamepadHoldsTheButton() {
        manager.init();
        source.plug(0, true);
        source.plug(1, true);
        manager.updateInputs();

        source.buttons.get(0)[GLFW_GAMEPAD_BUTTON_A] = true;
        manager.updateInputs();
        source.buttons.get(1)[GLFW_GAMEPAD_BUTTON_A] = true;
        manager.updateInputs();
        assertFalse(manager.buttonPressed(GLFW_GAMEPAD_BUTTON_A, GamepadManager.ANY_PLAYER));
        assertTrue(manager.buttonPressed(GLFW_GAMEPAD_BUTTON_A, 1));

        source.buttons.get(0)[GLFW_GAMEPAD_BUTTON_A] = false;
        manager.updateInputs();
        assertFalse(manager.buttonReleased(GLFW_GAMEPAD_BUTTON_A, GamepadManager.ANY_PLAYER), "Still held by the second one");
    }

    @Test
    void virtualGamepadsAreSimulated() {
        manager.init();
        Gamepad first = manager.connectVirtual();
        Gamepad second = manager.connectVirtual();
        assertNotSame(first, second, "A pending slot is not given twice");
        manager.updateInputs();

        assertTrue(first.isVirtual());
        assertEquals(0, first.getPlayer());
        assertEquals(1, second.getPlayer());

        second.simulateButton(GLFW_GAMEPAD_BUTTON_X, 2);
        second.simulateAxis(GLFW_GAMEPAD_AXIS_LEFT_TRIGGER, 1, Simulation.UNTIL_RELEASE);
        assertFalse(second.getButton(GLFW_GAMEPAD_BUTTON_X), "Applied at the next updateInputs");

        manager.updateInputs();
        assertTrue(second.buttonPressed(GLFW_GAMEPAD_BUTTON_X));
        assertEquals(1, second.getAxis(GLFW_GAMEPAD_AXIS_LEFT_TRIGGER), 1e-6);
        manager.updateInputs();
        assertTrue(second.getButton(GLFW_GAMEPAD_BUTTON_X));
        manager.updateInputs();
        assertTrue(second.buttonReleased(GLFW_GAMEPAD_BUTTON_X));
        assertEquals(1, second.getAxis(GLFW_GAMEPAD_AXIS_LEFT_TRIGGER), 1e-6);

        second.simulateAxisRelease(GLFW_GAMEPAD_AXIS_LEFT_TRIGGER);
        manager.updateInputs();
        assertEquals(0, second.getAxis(GLFW_GAMEPAD_AXIS_LEFT_TRIGGER));

        manager.disconnectVirtual(first);
        manager.updateInputs();
        assertFalse(first.isConnected());
        assertSame(second, manager.getPlayerGamepad(1));
        assertThrows(IllegalArgumentException.class, () -> manager.disconnectVirtual(manager.getGamepad(0)));
    }

    // Every simulated button and axis of every gamepad released at once, the virtual gamepads still connected
    @Test
    void simulateReleaseAllReleasesEveryGamepad() {
        manager.init();
        Gamepad first = manager.connectVirtual();
        Gamepad second = manager.connectVirtual();
        manager.updateInputs();
        first.simulateButton(GLFW_GAMEPAD_BUTTON_X, Simulation.UNTIL_RELEASE);
        second.simulateAxis(GLFW_GAMEPAD_AXIS_LEFT_TRIGGER, 1, Simulation.UNTIL_RELEASE);
        // Pending, not applied yet: dropped too
        second.simulateButton(GLFW_GAMEPAD_BUTTON_A, 5);
        manager.updateInputs();
        assertTrue(first.getButton(GLFW_GAMEPAD_BUTTON_X));
        assertEquals(1, second.getAxis(GLFW_GAMEPAD_AXIS_LEFT_TRIGGER), 1e-6);

        second.simulateButton(GLFW_GAMEPAD_BUTTON_B, 5);
        manager.simulateReleaseAll();
        manager.updateInputs();
        assertFalse(first.getButton(GLFW_GAMEPAD_BUTTON_X));
        assertTrue(first.buttonReleased(GLFW_GAMEPAD_BUTTON_X));
        assertFalse(second.getButton(GLFW_GAMEPAD_BUTTON_A));
        assertFalse(second.getButton(GLFW_GAMEPAD_BUTTON_B));
        assertEquals(0, second.getAxis(GLFW_GAMEPAD_AXIS_LEFT_TRIGGER));
        assertTrue(first.isConnected());
        assertTrue(second.isConnected());
    }

    @Test
    void simulatedValuesAreChecked() {
        Gamepad gamepad = manager.getGamepad(0);
        assertThrows(IllegalArgumentException.class, () -> gamepad.simulateAxis(GLFW_GAMEPAD_AXIS_LEFT_TRIGGER, -0.5f, 1));
        assertThrows(IllegalArgumentException.class, () -> gamepad.simulateAxis(GLFW_GAMEPAD_AXIS_LEFT_X, 2, 1));
        assertThrows(IllegalArgumentException.class, () -> gamepad.simulateButton(Gamepad.BUTTONS, 1));
        assertThrows(IllegalArgumentException.class, () -> gamepad.setStickDeadZone(1));
    }
}
