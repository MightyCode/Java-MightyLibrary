package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisButtons;
import io.github.mightycode.mightylib.inputs.inputType.AxisInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisSum;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.all;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.any;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.button;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.mouse;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.on;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.stick;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The device used last, for everyone and for each player: two halves of a keyboard, a menu that shares their keys and
// gamepads, all simulated on the devices
class DeviceUsesTest {
    private static final InputScheme LEFT = InputScheme.of("test_uses:left");
    private static final InputScheme RIGHT = InputScheme.of("test_uses:right");
    private static final InputAction FIRE = InputAction.of("test_uses:fire");
    private static final InputAction VALIDATE = InputAction.of("test_uses:validate");
    private static final InputAxis MOVE = InputAxis.of("test_uses:move");
    private static final InputRegistry REGISTRY = TestInputs.Registry(LEFT, RIGHT, FIRE, VALIDATE, MOVE);

    private GamepadManager gamepads;
    private KeyboardManager keyboard;
    private FakeMouse mouse;
    private InputManager inputs;
    private IPlayerInputs first;
    private IPlayerInputs second;

    @BeforeEach
    void setUp() {
        gamepads = TestInputs.Gamepads();
        keyboard = new KeyboardManager();
        mouse = new FakeMouse();
        inputs = new InputManager(keyboard, mouse, new InputPlayers(REGISTRY, gamepads), REGISTRY);
        inputs.init(new ActionInput[]{
                new ActionInput(FIRE, any(on(LEFT, key(GLFW_KEY_SPACE)), on(RIGHT, key(GLFW_KEY_ENTER)),
                        button(Gamepad.BUTTON_SOUTH), stick(Gamepad.AXIS_RIGHT_TRIGGER, InputGamepadAxis.POSITIVE))),
                new ActionInput(VALIDATE, any(key(GLFW_KEY_ENTER), mouse(GLFW_MOUSE_BUTTON_LEFT),
                        all(key(GLFW_KEY_LEFT_CONTROL), key(GLFW_KEY_V))))});
        inputs.players().assign(LEFT, 0);
        inputs.players().assign(RIGHT, 1);
        first = inputs.player(0);
        second = inputs.player(1);
        tick();
    }

    private void tick() {
        gamepads.updateInputs();
        inputs.updateInputs();
    }

    // The player goes from QWERTY to AZERTY in the system: every reader sees it, once
    @Test
    void theTextsChangeWithTheLayoutOfTheSystem() {
        int[] shift = {0};
        KeyboardManager typed = new KeyboardManager(key -> key + shift[0]);
        InputManager window = new InputManager(typed, mouse, new InputPlayers(REGISTRY, gamepads), REGISTRY);
        window.init(new ActionInput[]{new ActionInput(FIRE, key(GLFW_KEY_SPACE)),
                new ActionInput(VALIDATE, key(GLFW_KEY_ENTER))});
        IPlayerInputs player = window.player(0);
        int all = window.textsVersion(), one = player.textsVersion();
        assertEquals(all, window.textsVersion());
        shift[0] = 1;
        assertNotEquals(all, window.textsVersion());
        assertNotEquals(one, player.textsVersion());
        all = window.textsVersion();
        one = player.textsVersion();
        assertEquals(all, window.textsVersion());
        assertEquals(one, player.textsVersion());
    }

    private void press(int key) {
        keyboard.simulateKey(key, 1);
        tick();
    }

    private Gamepad gamepad(int player) {
        Gamepad gamepad = gamepads.connectVirtual();
        tick();
        gamepads.assignPlayer(gamepad, player);
        return gamepad;
    }

    private void press(Gamepad gamepad) {
        gamepad.simulateButton(Gamepad.BUTTON_WEST, 1);
        tick();
    }

    @Test
    void withoutAnyUseTheFirstSchemeOfTheReader() {
        assertEquals(InputScheme.KEYBOARD_MOUSE, inputs.lastDevice());
        assertEquals(InputScheme.KEYBOARD_MOUSE, first.lastDevice());
        assertEquals(RIGHT, second.lastDevice());
        assertNull(inputs.player(2).lastDevice());

        Gamepad gamepad = gamepad(2);
        assertSame(gamepad, inputs.player(2).lastDevice());
        assertEquals(InputScheme.KEYBOARD_MOUSE, inputs.lastDevice());
    }

    // A button no action uses counts too: it is the device that is asked
    @Test
    void theLastDeviceUsedIsKept() {
        Gamepad gamepad = gamepad(0);
        press(gamepad);
        assertSame(gamepad, first.lastDevice());
        assertSame(gamepad, inputs.lastDevice());
        tick();
        assertSame(gamepad, first.lastDevice());

        press(GLFW_KEY_SPACE);
        assertEquals(LEFT, first.lastDevice());
        assertEquals(LEFT, inputs.lastDevice());
        assertEquals(RIGHT, second.lastDevice());
    }

    // The Enter of the second player validates the menus of the first one too: their gamepad stays their last device
    @Test
    void aKeySharedWithAMenuIsOfTheSchemeThatHasIt() {
        Gamepad gamepad = gamepad(0);
        press(gamepad);
        press(GLFW_KEY_ENTER);
        assertEquals(RIGHT, second.lastDevice());
        assertEquals(RIGHT, inputs.lastDevice());
        assertSame(gamepad, first.lastDevice());
    }

    // One player alone: the second half of the keyboard has nobody, its Enter is the one of the menus
    @Test
    void aSchemeWithoutPlayerTakesNoKeyFromTheKeyboard() {
        inputs.players().unassign(RIGHT);
        Gamepad gamepad = gamepad(0);
        press(gamepad);
        press(GLFW_KEY_ENTER);
        assertEquals(InputScheme.KEYBOARD_MOUSE, first.lastDevice());
        assertEquals(InputScheme.KEYBOARD_MOUSE, inputs.lastDevice());
        assertEquals("Enter", first.text(VALIDATE));
    }

    // Walking with the keys of an axis is using the keyboard
    @Test
    void theKeysOfTheAxesCount() {
        Gamepad gamepad = gamepad(0);
        inputs.init(new ActionInput[]{new ActionInput(FIRE, key(GLFW_KEY_P))}, new AxisInput[]{new AxisInput(MOVE,
                new AxisSum(new AxisButtons(key(GLFW_KEY_A), key(GLFW_KEY_D)),
                        on(LEFT, new AxisButtons(key(GLFW_KEY_J), key(GLFW_KEY_L))),
                        new AxisButtons(FIRE, FIRE)))});
        press(gamepad);
        press(GLFW_KEY_D);
        assertEquals(InputScheme.KEYBOARD_MOUSE, first.lastDevice());
        press(gamepad);
        press(GLFW_KEY_J);
        assertEquals(LEFT, first.lastDevice());
        press(GLFW_KEY_P);
        assertEquals(InputScheme.KEYBOARD_MOUSE, first.lastDevice());
    }

    @Test
    void aKeyOfNoActionIsForEveryoneOnly() {
        Gamepad gamepad = gamepad(0);
        press(gamepad);
        press(GLFW_KEY_P);
        assertEquals(InputScheme.KEYBOARD_MOUSE, inputs.lastDevice());
        assertSame(gamepad, first.lastDevice());

        // Each input of a combination is one of its action
        press(GLFW_KEY_V);
        assertEquals(InputScheme.KEYBOARD_MOUSE, first.lastDevice());
    }

    @Test
    void theKeysOfTheNewBindingsAreTheOnesCounted() {
        Gamepad gamepad = gamepad(0);
        press(gamepad);
        inputs.init(new ActionInput[]{new ActionInput(FIRE, on(LEFT, key(GLFW_KEY_P)))});
        press(GLFW_KEY_SPACE);
        assertSame(gamepad, first.lastDevice());
        press(GLFW_KEY_P);
        assertEquals(LEFT, first.lastDevice());
    }

    // A stick that drifts, or that stays pushed, takes nothing back from the keyboard
    @Test
    void aStickCountsWhenItIsPushedBeyondTheHalf() {
        Gamepad gamepad = gamepad(0);
        gamepad.simulateAxis(Gamepad.AXIS_LEFT_X, 0.4f, Simulation.UNTIL_RELEASE);
        tick();
        assertNotSame(gamepad, first.lastDevice());

        gamepad.simulateAxis(Gamepad.AXIS_LEFT_X, -0.8f, Simulation.UNTIL_RELEASE);
        tick();
        assertSame(gamepad, first.lastDevice());

        press(GLFW_KEY_SPACE);
        tick();
        assertEquals(LEFT, first.lastDevice());

        gamepad.simulateAxis(Gamepad.AXIS_RIGHT_TRIGGER, 1, 1);
        tick();
        assertSame(gamepad, first.lastDevice());
    }

    @Test
    void theMouseCountsByItsButtonsOnly() {
        Gamepad gamepad = gamepad(0);
        press(gamepad);
        mouse.simulateMove(50, 60);
        mouse.simulateScroll(0, 2);
        tick();
        assertSame(gamepad, inputs.lastDevice());
        assertSame(gamepad, first.lastDevice());

        mouse.simulateButton(GLFW_MOUSE_BUTTON_LEFT, 1);
        tick();
        assertEquals(InputScheme.KEYBOARD_MOUSE, first.lastDevice());
    }

    @Test
    void theMotionTheTouchpadAndTheSimulatedActionsDoNotCount() {
        Gamepad gamepad = gamepad(0);
        gamepad.setSensorsEnabled(true);
        gamepad.simulateGyro(1, 1, 1, 1);
        gamepad.simulateTouch(0, 0, 0.5f, 0.5f, 1);
        tick();
        assertEquals(InputScheme.KEYBOARD_MOUSE, first.lastDevice());

        press(gamepad);
        first.simulatePress(FIRE, 1);
        tick();
        assertTrue(first.getState(FIRE));
        assertSame(gamepad, first.lastDevice());
    }

    @Test
    void aGamepadThatLeftWasNotUsed() {
        Gamepad gamepad = gamepad(0);
        press(GLFW_KEY_SPACE);
        press(gamepad);
        gamepads.disconnectVirtual(gamepad);
        tick();
        assertEquals(LEFT, first.lastDevice());
        assertEquals(LEFT, inputs.lastDevice());

        // Back on the same slot
        Gamepad back = gamepad(0);
        assertSame(gamepad, back);
        assertEquals(LEFT, first.lastDevice());
    }

    // Unplugged and plugged again between two updates of the window, maybe another pad
    @Test
    void aGamepadBackBeforeTheWindowSawItLeaveWasNotUsed() {
        Gamepad gamepad = gamepad(0);
        press(GLFW_KEY_SPACE);
        press(gamepad);
        gamepads.disconnectVirtual(gamepad);
        gamepads.updateInputs();
        assertSame(gamepad, gamepads.connectVirtual());
        tick();
        gamepads.assignPlayer(gamepad, 0);
        assertEquals(LEFT, first.lastDevice());
        assertEquals(LEFT, inputs.lastDevice());
    }

    @Test
    void aStickAlreadyPushedWhenTheGamepadComesDoesNotCount() {
        press(GLFW_KEY_SPACE);
        Gamepad gamepad = gamepads.connectVirtual();
        gamepad.simulateAxis(Gamepad.AXIS_LEFT_X, 1, Simulation.UNTIL_RELEASE);
        tick();
        assertEquals(1, gamepad.getAxis(Gamepad.AXIS_LEFT_X), "pushed at its first tick");
        tick();
        assertEquals(LEFT, inputs.lastDevice());
    }

    // At once, without waiting for a tick
    @Test
    void theDevicesAreTheOnesThePlayerHasNow() {
        press(GLFW_KEY_SPACE);
        assertEquals(LEFT, first.lastDevice());
        inputs.players().assign(LEFT, 1);
        assertEquals(InputScheme.KEYBOARD_MOUSE, first.lastDevice());
        assertEquals(LEFT, second.lastDevice());

        inputs.players().unassign(LEFT);
        inputs.players().unassign(RIGHT);
        assertNull(second.lastDevice());
    }

    @Test
    void aUseUnderAFocusCountsButNotInABlockedWindow() {
        Object field = new Object();
        inputs.focus().request(field);
        press(GLFW_KEY_SPACE);
        assertFalse(first.getState(FIRE));
        assertEquals(LEFT, first.lastDevice());
        inputs.focus().release(field);

        Gamepad gamepad = gamepad(0);
        inputs.setBlocked(true);
        press(gamepad);
        inputs.setBlocked(false);
        tick();
        assertEquals(LEFT, first.lastDevice());
    }

    @Test
    void atTheSameTickTheKeyboardIsKept() {
        Gamepad gamepad = gamepad(0);
        gamepad.simulateButton(Gamepad.BUTTON_WEST, 1);
        press(GLFW_KEY_SPACE);
        assertEquals(LEFT, first.lastDevice());
        assertEquals(LEFT, inputs.lastDevice());
    }

    @Test
    void amongSeveralGamepadsEveryoneHasTheLastOne() {
        Gamepad one = gamepad(0);
        Gamepad two = gamepad(1);
        press(one);
        press(two);
        assertSame(two, inputs.lastDevice());
        assertSame(one, first.lastDevice());
        assertSame(two, second.lastDevice());
        press(one);
        assertSame(one, inputs.lastDevice());
    }

    @Test
    void followingTheDevicesAllocatesNothing() {
        Gamepad gamepad = gamepad(0);
        keyboard.simulateKey(GLFW_KEY_SPACE, Simulation.UNTIL_RELEASE);
        gamepad.simulateButton(Gamepad.BUTTON_WEST, Simulation.UNTIL_RELEASE);
        tick();
        DeviceUses uses = inputs.uses();
        int[] seen = {0};
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                uses.forgetLeft(gamepads);
                uses.update(i, keyboard, mouse, inputs.players());
                if (first.lastDevice() == LEFT && inputs.lastDevice() == LEFT)
                    seen[0] += first.textsVersion() + inputs.textsVersion();
            }
        }, 2000);
        assertTrue(seen[0] > 0);
    }
}
