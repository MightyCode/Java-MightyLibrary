package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadButton;
import io.github.mightycode.mightylib.inputs.inputType.InputOnScheme;
import io.github.mightycode.mightylib.inputs.inputType.InputOr;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// "Press a button to join": the device without player that starts an action
class JoiningTest {
    // Declared in this order, which is not the alphabetical one
    private static final InputScheme RIGHT = InputScheme.of("test_joining:right");
    private static final InputScheme LEFT = InputScheme.of("test_joining:left");
    private static final InputAction JOIN = InputAction.of("test_joining:join");
    private static final InputAction NOT_BOUND = InputAction.of("test_joining:not_bound");
    private static final InputRegistry REGISTRY = TestInputs.Registry(RIGHT, LEFT, JOIN, NOT_BOUND);

    private FakeGamepadSource source;
    private GamepadManager gamepads;
    private InputManager inputs;
    private InputPlayers players;

    @BeforeEach
    void setUp() {
        source = new FakeGamepadSource();
        gamepads = new GamepadManager(source);
        gamepads.init();
        gamepads.setAutoAssign(false);
        inputs = TestInputs.KeyboardManager(gamepads, REGISTRY);
        players = inputs.players();
        bind(inputs);
    }

    // Space on the left, Enter on the right, J without scheme, SOUTH
    private static void bind(InputManager inputs) {
        inputs.init(new ActionInput[]{new ActionInput(JOIN, new InputOr(
                new InputOr(new InputOnScheme(LEFT, new InputSimple(GLFW_KEY_SPACE, EInputType.Keyboard)),
                        new InputOnScheme(RIGHT, new InputSimple(GLFW_KEY_ENTER, EInputType.Keyboard))),
                new InputOr(new InputSimple(GLFW_KEY_J, EInputType.Keyboard),
                        new InputGamepadButton(Gamepad.BUTTON_SOUTH))))});
    }

    private void tick() {
        gamepads.updateInputs();
        inputs.updateInputs();
    }

    private void press(int key, int ticks) {
        inputs.getKeyboardManager().simulateKey(key, ticks);
    }

    @Test
    void aFreeSideJoinsWhileTheOtherPlayerHoldsItsKey() {
        assertNull(inputs.joining(JOIN));
        players.assign(LEFT, 0);
        press(GLFW_KEY_SPACE, Simulation.UNTIL_RELEASE);
        tick();
        assertNull(inputs.joining(JOIN), "the side of player 0");

        press(GLFW_KEY_ENTER, Simulation.UNTIL_RELEASE);
        tick();
        assertEquals(RIGHT, inputs.joining(JOIN));
        players.assign(inputs.joining(JOIN), 1);
        assertNull(inputs.joining(JOIN));
        assertTrue(inputs.player(1).inputPressed(JOIN), "the same press is read by the new player");
        tick();
        assertNull(inputs.joining(JOIN));
    }

    // The press only: a side held since the tick before does not join
    @Test
    void aHeldKeyDoesNotJoin() {
        press(GLFW_KEY_ENTER, Simulation.UNTIL_RELEASE);
        tick();
        tick();
        assertNull(inputs.joining(JOIN));
    }

    @Test
    void theKeysWithoutSchemeJoinWithThatOfTheEngine() {
        press(GLFW_KEY_J, Simulation.UNTIL_RELEASE);
        tick();
        assertNull(inputs.joining(JOIN), "player 0 has it at the start");

        players.unassign(InputScheme.KEYBOARD_MOUSE);
        assertEquals(InputScheme.KEYBOARD_MOUSE, inputs.joining(JOIN));
    }

    @Test
    void aFreeGamepadJoins() {
        Gamepad first = gamepads.connectVirtual();
        Gamepad second = gamepads.connectVirtual();
        tick();
        players.assign(first, 0);
        first.simulateButton(Gamepad.BUTTON_SOUTH, Simulation.UNTIL_RELEASE);
        tick();
        assertNull(inputs.joining(JOIN));

        second.simulateButton(Gamepad.BUTTON_SOUTH, Simulation.UNTIL_RELEASE);
        tick();
        assertSame(second, inputs.joining(JOIN));
        players.assign(second, 1);
        assertNull(inputs.joining(JOIN));
        assertTrue(inputs.player(1).inputPressed(JOIN));
    }

    // The schemes in their declaration order, then the gamepads: each call after an assignment answers the next one
    @Test
    void severalArrivalsInATick() {
        Gamepad first = gamepads.connectVirtual();
        Gamepad second = gamepads.connectVirtual();
        tick();
        press(GLFW_KEY_SPACE, 1);
        press(GLFW_KEY_ENTER, 1);
        second.simulateButton(Gamepad.BUTTON_SOUTH, 1);
        first.simulateButton(Gamepad.BUTTON_SOUTH, 1);
        tick();

        int player = 0;
        for (IInputDevice expected : new IInputDevice[]{RIGHT, LEFT, first, second}) {
            IInputDevice device = inputs.joining(JOIN);
            assertEquals(expected, device);
            players.assign(device, player++);
        }
        assertNull(inputs.joining(JOIN));
        assertEquals(3, players.playerOf(second));
    }

    // It reads nothing and assignPlayer would refuse it
    @Test
    void aJoystickWithoutMappingDoesNotJoin() {
        source.plug(0, false);
        tick();
        gamepads.getGamepad(0).simulateButton(Gamepad.BUTTON_SOUTH, 1);
        tick();
        assertNull(inputs.joining(JOIN));
    }

    @Test
    void aHiddenOrUnboundActionDoesNotJoin() {
        Object field = new Object();
        inputs.focus().request(field);
        press(GLFW_KEY_ENTER, 1);
        tick();
        assertNull(inputs.joining(JOIN));
        inputs.focus().release(field);
        assertNull(inputs.joining(JOIN), "the press under the focus is for nobody");

        tick();
        inputs.setBlocked(true);
        press(GLFW_KEY_ENTER, 1);
        tick();
        assertNull(inputs.joining(JOIN));

        assertNull(inputs.joining(NOT_BOUND));
        assertThrows(IllegalStateException.class, () -> inputs.joining(InputAction.of("test_joining:unknown")));
    }

    // Without window there is no device; a simulated action belongs to a player
    @Test
    void withoutWindowNobodyJoins() {
        InputManager headless = TestInputs.Manager(REGISTRY);
        bind(headless);
        headless.simulatePress(JOIN, 1);
        headless.updateInputs();
        assertTrue(headless.inputPressed(JOIN));
        assertNull(headless.joining(JOIN));
    }
}
