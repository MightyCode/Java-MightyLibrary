package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisButtons;
import io.github.mightycode.mightylib.inputs.inputType.AxisInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisMouse;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadButton;
import io.github.mightycode.mightylib.inputs.inputType.InputOnScheme;
import io.github.mightycode.mightylib.inputs.inputType.InputOr;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;
import io.github.mightycode.mightylib.registry.Identifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The same actions read for each player: two halves of a keyboard, two gamepads, the simulation of each
class PlayerInputsTest {
    private static final InputScheme LEFT = InputScheme.of("test_player_inputs:left");
    private static final InputScheme RIGHT = InputScheme.of("test_player_inputs:right");
    private static final InputAction FIRE = InputAction.of("test_player_inputs:fire");
    private static final InputAction MOVE_LEFT = InputAction.of("test_player_inputs:move_left");
    private static final InputAction MOVE_RIGHT = InputAction.of("test_player_inputs:move_right");
    private static final InputAction MENU = InputAction.of("test_player_inputs:menu");
    private static final InputAction NOT_BOUND = InputAction.of("test_player_inputs:not_bound");
    private static final InputAction CONSOLE = InputAction.of(Identifier.of(Identifier.ENGINE_NAMESPACE, "test_console"));
    private static final InputAxis MOVE = InputAxis.of("test_player_inputs:move");

    private final InputRegistry registry = new InputRegistry().declareScheme(LEFT, 0).declareScheme(RIGHT, 1)
            .declareAction(FIRE, null).declareAction(MOVE_LEFT, null).declareAction(MOVE_RIGHT, null)
            .declareAction(MENU, null).declareAction(NOT_BOUND, null).declareAction(CONSOLE, null)
            .declareAxis(MOVE, null).freeze();
    private GamepadManager gamepads;
    private InputManager inputs;
    private KeyboardManager keyboard;
    private IPlayerInputs first, second;

    private static IAction key(int key) {
        return new InputSimple(key, EInputType.Keyboard);
    }

    // A key of each side of the keyboard
    private static IAction sides(int left, int right) {
        return new InputOr(new InputOnScheme(LEFT, key(left)), new InputOnScheme(RIGHT, key(right)));
    }

    @BeforeEach
    void setUp() {
        gamepads = new GamepadManager(new FakeGamepadSource());
        gamepads.init();
        inputs = TestInputs.KeyboardManager(gamepads, registry);
        inputs.init(new ActionInput[]{
                new ActionInput(FIRE, new InputOr(sides(GLFW_KEY_SPACE, GLFW_KEY_ENTER),
                        new InputGamepadButton(Gamepad.BUTTON_SOUTH))),
                new ActionInput(MOVE_LEFT, sides(GLFW_KEY_A, GLFW_KEY_LEFT)),
                new ActionInput(MOVE_RIGHT, sides(GLFW_KEY_D, GLFW_KEY_RIGHT)),
                new ActionInput(MENU, key(GLFW_KEY_ESCAPE)),
                new ActionInput(CONSOLE, key(GLFW_KEY_F2)),
        }, new AxisInput[]{new AxisInput(MOVE, new AxisButtons(MOVE_LEFT, MOVE_RIGHT))});
        keyboard = inputs.getKeyboardManager();
        first = inputs.player(0);
        second = inputs.player(1);
    }

    private void tick() {
        gamepads.updateInputs();
        inputs.updateInputs();
    }

    private void hold(int... keys) {
        for (int key : keys)
            keyboard.simulateKey(key, Simulation.UNTIL_RELEASE);
    }

    @Test
    void aPlayerIsAlwaysTheSameObject() {
        assertSame(first, inputs.player(0));
        assertSame(second, inputs.player(1));
        assertEquals(1, second.player());
        assertThrows(IllegalArgumentException.class, () -> inputs.player(-1));
    }

    // The defect of an action declared once: without player, the press of one is hidden while the other holds it
    @Test
    void eachPlayerSeesItsSideWhileTheOtherHolds() {
        hold(GLFW_KEY_SPACE);
        tick();
        assertTrue(first.inputPressed(FIRE));
        assertFalse(second.getState(FIRE));
        assertTrue(inputs.inputPressed(FIRE), "without player, any side");

        hold(GLFW_KEY_ENTER);
        tick();
        assertTrue(second.inputPressed(FIRE), "pressed while the other holds it");
        assertFalse(first.inputPressed(FIRE));
        assertTrue(first.getState(FIRE));
        assertFalse(inputs.inputPressed(FIRE), "without player, already held");

        keyboard.simulateKeyRelease(GLFW_KEY_SPACE);
        tick();
        assertTrue(first.inputReleased(FIRE));
        assertFalse(second.inputReleased(FIRE));
        assertEquals(1, second.getValue(FIRE));
        assertTrue(second.isInput(FIRE, EInputState.Press));
        assertTrue(first.isInput(FIRE, EInputState.Release));
        assertFalse(first.isInput(null, EInputState.Release));
    }

    // Both in the same tick, as two people do
    @Test
    void twoPressesInTheSameTickAreSeenByEach() {
        hold(GLFW_KEY_SPACE, GLFW_KEY_ENTER);
        tick();
        assertTrue(first.inputPressed(FIRE));
        assertTrue(second.inputPressed(FIRE));
    }

    // Without player, they are one press and one release of the action
    @Test
    void twoInputsOfAnActionPressedInTheSameTickPressIt() {
        hold(GLFW_KEY_SPACE, GLFW_KEY_ENTER);
        tick();
        assertTrue(inputs.inputPressed(FIRE));
        tick();
        assertFalse(inputs.inputPressed(FIRE));

        keyboard.simulateReleaseAll();
        tick();
        assertTrue(inputs.inputReleased(FIRE));
        tick();
        assertFalse(inputs.inputReleased(FIRE));
    }

    // One takes over from the other in the same tick: the action was never up
    @Test
    void anActionPassedFromAnInputToTheOtherIsNotPressedAgain() {
        hold(GLFW_KEY_SPACE);
        tick();
        keyboard.simulateKeyRelease(GLFW_KEY_SPACE);
        hold(GLFW_KEY_ENTER);
        tick();
        assertTrue(inputs.getState(FIRE));
        assertFalse(inputs.inputPressed(FIRE));
        assertFalse(inputs.inputReleased(FIRE));
        assertTrue(first.inputReleased(FIRE));
        assertTrue(second.inputPressed(FIRE));
    }

    // Its key and its simulation are two inputs of the same action
    @Test
    void theKeyAndTheSimulationOfAnActionAreOnePress() {
        hold(GLFW_KEY_SPACE);
        first.simulatePress(FIRE, Simulation.UNTIL_RELEASE);
        tick();
        assertTrue(first.inputPressed(FIRE), "both in the same tick");

        first.simulateRelease(FIRE);
        tick();
        assertTrue(first.getState(FIRE));
        assertFalse(first.inputReleased(FIRE), "the key still holds it");

        first.simulatePress(FIRE, Simulation.UNTIL_RELEASE);
        tick();
        assertFalse(first.inputPressed(FIRE), "the key already held it");

        keyboard.simulateKeyRelease(GLFW_KEY_SPACE);
        tick();
        assertFalse(first.inputReleased(FIRE), "the simulation still holds it");

        first.simulateRelease(FIRE);
        hold(GLFW_KEY_SPACE);
        tick();
        assertFalse(first.inputPressed(FIRE), "passed from one to the other");
        assertFalse(first.inputReleased(FIRE));

        keyboard.simulateKeyRelease(GLFW_KEY_SPACE);
        tick();
        assertTrue(first.inputReleased(FIRE));
        assertFalse(first.getState(FIRE));
    }

    // The keys without scheme are those of the player who has the scheme of the engine
    @Test
    void theKeysWithoutSchemeAreOfOnePlayer() {
        hold(GLFW_KEY_ESCAPE);
        tick();
        assertTrue(first.getState(MENU));
        assertFalse(second.getState(MENU));

        inputs.players().assign(InputScheme.KEYBOARD_MOUSE, 1);
        assertFalse(first.getState(MENU));
        assertTrue(second.getState(MENU));

        inputs.players().unassign(InputScheme.KEYBOARD_MOUSE);
        assertFalse(second.getState(MENU));
        assertTrue(inputs.getState(MENU), "nobody has it: still read without player");
    }

    // An axis made of two actions reads them for the same player
    @Test
    void anAxisOfActionsIsThatOfThePlayer() {
        hold(GLFW_KEY_A, GLFW_KEY_RIGHT);
        tick();
        assertEquals(-1, first.getAxis(MOVE));
        assertEquals(1, second.getAxis(MOVE));
        assertEquals(0, inputs.getAxis(MOVE));

        second.simulatePress(MOVE_LEFT, 1);
        tick();
        assertEquals(0, second.getAxis(MOVE), "the simulated action of the player counts");
        assertEquals(-1, first.getAxis(MOVE));
    }

    @Test
    void eachPlayerReadsItsGamepad() {
        Gamepad padOfFirst = gamepads.connectVirtual();
        Gamepad padOfSecond = gamepads.connectVirtual();
        tick();
        padOfFirst.simulateButton(Gamepad.BUTTON_SOUTH, Simulation.UNTIL_RELEASE);
        tick();
        assertTrue(first.inputPressed(FIRE));
        assertFalse(second.getState(FIRE));

        padOfSecond.simulateButton(Gamepad.BUTTON_SOUTH, 1);
        tick();
        assertTrue(second.inputPressed(FIRE));
        assertFalse(inputs.inputPressed(FIRE));

        // The keyboard and the gamepad of a player are the same player
        padOfFirst.simulateButtonRelease(Gamepad.BUTTON_SOUTH);
        hold(GLFW_KEY_SPACE);
        tick();
        assertTrue(first.getState(FIRE));
        assertFalse(second.getState(FIRE));
        assertTrue(second.inputReleased(FIRE));

        gamepads.disconnectVirtual(padOfSecond);
        tick();
        assertFalse(second.getState(FIRE));
        assertEquals(0, second.getValue(FIRE));
    }

    // At once: the new player sees what is held and the press of the tick, the former one no release
    @Test
    void aSideChangesOfPlayerWhileItsKeyIsHeld() {
        hold(GLFW_KEY_SPACE);
        tick();
        inputs.players().assign(LEFT, 1);
        inputs.players().assign(RIGHT, 0);
        assertTrue(second.inputPressed(FIRE), "the press of this tick");
        assertFalse(second.pressedWithin(FIRE, 5), "not kept by the memory of this tick");
        assertFalse(first.getState(FIRE));
        assertFalse(first.inputReleased(FIRE));

        tick();
        assertTrue(second.getState(FIRE));
        assertFalse(second.inputPressed(FIRE));
        keyboard.simulateKeyRelease(GLFW_KEY_SPACE);
        tick();
        assertTrue(second.inputReleased(FIRE));
        assertFalse(first.inputReleased(FIRE));
    }

    @Test
    void theFocusAndTheBlockingHideThePlayersToo() {
        Object field = new Object();
        inputs.focus().request(field);
        hold(GLFW_KEY_SPACE, GLFW_KEY_A, GLFW_KEY_F2);
        tick();
        assertFalse(first.getState(FIRE));
        assertFalse(first.inputPressed(FIRE));
        assertFalse(first.pressedWithin(FIRE, 5));
        assertEquals(0, first.getValue(FIRE));
        assertEquals(0, first.getAxis(MOVE));

        // The actions of the engine are read under the focus, whoever has the keyboard
        inputs.players().unassign(InputScheme.KEYBOARD_MOUSE);
        assertTrue(inputs.getState(CONSOLE));

        inputs.focus().release(field);
        assertTrue(first.getState(FIRE), "held when the focus comes back");
        assertFalse(first.inputPressed(FIRE));

        inputs.setBlocked(true);
        assertFalse(first.getState(FIRE));
        inputs.setBlocked(false);
        assertTrue(first.getState(FIRE));
    }

    // A press the focus hides later in its tick is forgotten by the player too
    @Test
    void aPressHiddenByTheFocusIsForgottenByThePlayer() {
        second.simulatePress(FIRE, 1);
        tick();
        assertTrue(second.pressedWithin(FIRE, 0));
        Object field = new Object();
        inputs.focus().request(field);
        inputs.focus().release(field);
        assertFalse(second.pressedWithin(FIRE, 5));
    }

    @Test
    void eachPlayerHasItsSimulation() {
        second.simulatePress(FIRE, Simulation.UNTIL_RELEASE);
        tick();
        assertTrue(second.inputPressed(FIRE));
        assertFalse(first.getState(FIRE));
        assertTrue(inputs.inputPressed(FIRE), "without player, that of any player");
        assertFalse(inputs.isSimulated(FIRE), "without player, the simulation of player 0");
        assertTrue(second.isSimulated(FIRE));

        inputs.simulatePress(FIRE, 1);
        tick();
        assertTrue(first.inputPressed(FIRE), "without player: player 0");
        assertFalse(inputs.inputPressed(FIRE), "without player, already held");
        assertFalse(second.inputPressed(FIRE));

        second.simulateRelease(FIRE);
        tick();
        assertTrue(second.inputReleased(FIRE));
        assertFalse(inputs.getState(FIRE));
        assertThrows(IllegalStateException.class,
                () -> second.simulatePress(InputAction.of("test_player_inputs:unknown"), 1));
    }

    // As for the real devices: without player, the action goes down with the first who holds it, up with the last
    @Test
    void withoutPlayerASimulatedActionIsReleasedByTheLastWhoHoldsIt() {
        first.simulatePress(FIRE, Simulation.UNTIL_RELEASE);
        second.simulatePress(FIRE, 1);
        tick();
        assertTrue(inputs.inputPressed(FIRE), "both at the same tick");

        tick();
        assertTrue(second.inputReleased(FIRE));
        assertTrue(inputs.getState(FIRE));
        assertFalse(inputs.inputReleased(FIRE), "still held for the first");

        first.simulateRelease(FIRE);
        second.simulatePress(FIRE, 1);
        tick();
        assertTrue(first.inputReleased(FIRE));
        assertTrue(second.inputPressed(FIRE));
        assertFalse(inputs.inputPressed(FIRE), "held without interruption");
        assertFalse(inputs.inputReleased(FIRE));

        tick();
        assertTrue(inputs.inputReleased(FIRE));
        assertFalse(inputs.getState(FIRE));
    }

    @Test
    void theMouseIsReadByThePlayerWhoHasItsScheme() {
        FakeMouse mouse = new FakeMouse();
        InputManager withMouse = TestInputs.Manager(mouse, null, registry);
        withMouse.init(new ActionInput[]{
                new ActionInput(FIRE, new InputSimple(GLFW_MOUSE_BUTTON_LEFT, EInputType.Mouse))
        }, new AxisInput[]{new AxisInput(MOVE, new AxisMouse(AxisMouse.X))});
        withMouse.updateInputs();
        mouse.left = true;
        mouse.x += 8;
        withMouse.updateInputs();
        assertTrue(withMouse.player(0).inputPressed(FIRE));
        assertEquals(8, withMouse.player(0).getAxis(MOVE));
        assertFalse(withMouse.player(1).getState(FIRE));
        assertEquals(0, withMouse.player(1).getAxis(MOVE));

        withMouse.players().assign(InputScheme.KEYBOARD_MOUSE, 1);
        assertFalse(withMouse.player(0).getState(FIRE));
        assertEquals(0, withMouse.player(0).getAxis(MOVE));
        assertTrue(withMouse.player(1).getState(FIRE));
        assertEquals(8, withMouse.player(1).getAxis(MOVE));
    }

    // Two windows of an engine: the same players, each its keyboard, its simulation and its memory of the presses
    @Test
    void theWindowsShareThePlayersOnly() {
        InputManager other = new InputManager(new KeyboardManager(), null, inputs.players(), registry);
        other.init(new ActionInput[]{new ActionInput(FIRE, sides(GLFW_KEY_SPACE, GLFW_KEY_ENTER))});
        IPlayerInputs otherFirst = other.player(0), otherSecond = other.player(1);

        hold(GLFW_KEY_SPACE);
        otherSecond.simulatePress(FIRE, Simulation.UNTIL_RELEASE);
        tick();
        other.updateInputs();
        assertTrue(first.getState(FIRE));
        assertFalse(otherFirst.getState(FIRE), "the key of the other window");
        assertFalse(second.getState(FIRE), "simulated in the other window");
        assertTrue(first.consumePressed(FIRE, 0));
        assertTrue(otherSecond.pressedWithin(FIRE, 0));

        other.simulateReleaseAll();
        other.getKeyboardManager().simulateKey(GLFW_KEY_SPACE, Simulation.UNTIL_RELEASE);
        inputs.players().assign(LEFT, 1);
        tick();
        other.updateInputs();
        assertTrue(second.getState(FIRE), "the release of the other window left this one");
        assertTrue(otherSecond.getState(FIRE), "the assignment is seen by both");
        assertFalse(first.getState(FIRE));
        assertFalse(otherFirst.getState(FIRE));
    }

    @Test
    void theSimulatedAxisReplacesThatOfThePlayer() {
        hold(GLFW_KEY_D);
        first.simulateAxis(MOVE, 0.25f, 2);
        second.simulateAxis(MOVE, -3, 1);
        tick();
        assertEquals(0.25f, first.getAxis(MOVE));
        assertEquals(-3, second.getAxis(MOVE));
        assertEquals(-3, inputs.getAxis(MOVE), "without player, the farthest from 0");

        tick();
        assertEquals(0.25f, inputs.getAxis(MOVE));
        assertEquals(0, second.getAxis(MOVE));
        tick();
        assertEquals(1, first.getAxis(MOVE), "the key again");

        inputs.simulateAxis(MOVE, 5, Simulation.UNTIL_RELEASE);
        tick();
        assertEquals(5, first.getAxis(MOVE));
        inputs.simulateAxisRelease(MOVE);
        tick();
        assertEquals(1, first.getAxis(MOVE));
    }

    @Test
    void releaseAllIsForEveryPlayer() {
        first.simulatePress(FIRE, Simulation.UNTIL_RELEASE);
        second.simulatePress(FIRE, Simulation.UNTIL_RELEASE);
        second.simulateAxis(MOVE, 1, Simulation.UNTIL_RELEASE);
        tick();
        inputs.simulateReleaseAll();
        assertFalse(second.pressedWithin(FIRE, 5), "the presses are forgotten at once");
        tick();
        assertFalse(first.getState(FIRE));
        assertFalse(second.getState(FIRE));
        assertEquals(0, second.getAxis(MOVE));
    }

    @Test
    void anActionNotBoundIsNeverPressed() {
        assertFalse(second.getState(NOT_BOUND));
        assertFalse(second.isInput(NOT_BOUND, EInputState.Release));
        assertThrows(IllegalStateException.class, () -> second.getState(InputAction.of("test_player_inputs:unknown")));
    }

    @Test
    void aReadingAllocatesNothing() {
        hold(GLFW_KEY_ENTER, GLFW_KEY_RIGHT);
        tick();
        int[] held = new int[1];
        Allocations.assertNoAllocationPerOperation(count -> {
            held[0] = 0;
            for (int i = 0; i < count; ++i) {
                IPlayerInputs player = inputs.player(1);
                if (player.getState(FIRE) && player.getAxis(MOVE) == 1 && inputs.getState(FIRE))
                    ++held[0];
            }
        }, 4000);
        assertTrue(held[0] > 0);
    }
}
