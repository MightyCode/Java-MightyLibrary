package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisGamepad;
import io.github.mightycode.mightylib.inputs.inputType.AxisInput;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.*;
import static io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis.POSITIVE;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The button that closes a screen or leaves a scene does nothing in what comes next until it is released
class HeldBackInputsTest {
    private static final InputAction FIRE = InputAction.of("test_held_back:fire");
    private static final InputAction RIGHT = InputAction.of("test_held_back:right");
    private static final InputAction CONSOLE = EngineActions.TOGGLE_CONSOLE;
    private static final InputAxis TRIGGER = InputAxis.of("test_held_back:trigger");
    private static final InputRegistry REGISTRY = TestInputs.Registry(FIRE, RIGHT, CONSOLE, TRIGGER,
            MenuActions.VALIDATE, MenuActions.BACK, MenuActions.PAUSE, MenuActions.CLICK);

    private final Object screen = new Object();
    private FakeGamepadSource source;
    private GamepadManager gamepads;
    private FakeMouse mouse;
    private KeyboardManager keyboard;
    private InputManager inputs;

    @BeforeEach
    void setUp() {
        source = new FakeGamepadSource();
        gamepads = new GamepadManager(source);
        gamepads.init();
        mouse = new FakeMouse();
        keyboard = new KeyboardManager();
        inputs = new InputManager(keyboard, mouse, new InputPlayers(REGISTRY, gamepads), REGISTRY);
        bind(any(key(GLFW_KEY_ENTER), key(GLFW_KEY_SPACE), button(Gamepad.BUTTON_SOUTH)));
        source.plug(0, true);
        source.plug(1, true);
        InputsAccess.layers().setTop(inputs, screen);
        tick();
    }

    private void bind(IAction validate) {
        inputs.init(new ActionInput[]{
                new ActionInput(FIRE, any(key(GLFW_KEY_SPACE), mouse(GLFW_MOUSE_BUTTON_LEFT),
                        button(Gamepad.BUTTON_SOUTH), stick(Gamepad.AXIS_RIGHT_TRIGGER, POSITIVE))),
                new ActionInput(RIGHT, any(key(GLFW_KEY_RIGHT), button(Gamepad.BUTTON_DPAD_RIGHT))),
                new ActionInput(CONSOLE, key(GLFW_KEY_SPACE)),
                new ActionInput(MenuActions.VALIDATE, validate),
                new ActionInput(MenuActions.BACK, any(key(GLFW_KEY_ESCAPE), button(Gamepad.BUTTON_EAST))),
                new ActionInput(MenuActions.PAUSE, any(key(GLFW_KEY_ESCAPE), button(Gamepad.BUTTON_START))),
                new ActionInput(MenuActions.CLICK, mouse(GLFW_MOUSE_BUTTON_LEFT)),
        }, new AxisInput[]{new AxisInput(TRIGGER, new AxisGamepad(Gamepad.AXIS_RIGHT_TRIGGER))});
    }

    private void tick() {
        gamepads.updateInputs();
        inputs.updateInputs();
    }

    // What the stack of the screens does when the only one closes (ScreenStack)
    private void closeScreen() {
        InputsAccess.layers().setTop(inputs, null);
        InputsAccess.layers().hideHeld(inputs);
    }

    private static void assertUnseen(IInputs reader, InputAction action) {
        assertFalse(reader.getState(action));
        assertEquals(0, reader.getValue(action));
        assertFalse(reader.inputPressed(action));
        assertFalse(reader.inputReleased(action));
        assertFalse(reader.isInput(action, EInputState.Press));
        assertFalse(reader.pressedWithin(action, 10));
        assertEquals(0, reader.heldTime(action));
    }

    // Hidden while it is held and at its release, then a new press is seen
    private void assertSeenAfterItsRelease(Runnable release, Runnable press) {
        assertUnseen(inputs, FIRE);
        for (int i = 0; i < 3; ++i) {
            tick();
            assertUnseen(inputs, FIRE);
        }
        release.run();
        tick();
        assertUnseen(inputs, FIRE);
        press.run();
        tick();
        assertTrue(inputs.inputPressed(FIRE));
        assertEquals(1, inputs.getValue(FIRE));
        release.run();
        tick();
        assertTrue(inputs.inputReleased(FIRE));
    }

    @Test
    void theKeyThatValidatesDoesNotFire() {
        keyboard.simulateKey(GLFW_KEY_SPACE, Simulation.UNTIL_RELEASE);
        tick();
        closeScreen();
        assertFalse(keyboard.getKeyState(GLFW_KEY_SPACE));
        assertTrue(keyboard.getRawKeyState(GLFW_KEY_SPACE), "the raw reads change nothing");
        assertSeenAfterItsRelease(() -> keyboard.simulateKeyRelease(GLFW_KEY_SPACE),
                () -> keyboard.simulateKey(GLFW_KEY_SPACE, Simulation.UNTIL_RELEASE));
    }

    // Alt+Enter: neither the actions, nor a text field, nor the console see the key it was read from
    @Test
    void theKeyOfAnEngineActionIsHiddenFromTheOthers() {
        InputsAccess.layers().setTop(inputs, null);
        keyboard.simulateKey(GLFW_KEY_SPACE, Simulation.UNTIL_RELEASE);
        keyboard.simulateKey(GLFW_KEY_A, 1);
        tick();
        assertTrue(inputs.inputPressed(CONSOLE));
        assertTrue(inputs.inputPressed(FIRE));
        InputsAccess.layers().hideHeld(inputs, CONSOLE);
        assertEquals(1, keyboard.getRawKeyEvents().size(), "the other key is typed");
        assertEquals(GLFW_KEY_A, keyboard.getRawKeyEvents().get(0).key());
        assertTrue(inputs.getState(CONSOLE), "the raw reads change nothing");
        assertSeenAfterItsRelease(() -> keyboard.simulateKeyRelease(GLFW_KEY_SPACE),
                () -> keyboard.simulateKey(GLFW_KEY_SPACE, Simulation.UNTIL_RELEASE));
    }

    @Test
    void theButtonThatValidatesDoesNotFire() {
        boolean[] buttons = source.buttons.get(0);
        buttons[Gamepad.BUTTON_SOUTH] = true;
        tick();
        closeScreen();
        assertSeenAfterItsRelease(() -> buttons[Gamepad.BUTTON_SOUTH] = false,
                () -> buttons[Gamepad.BUTTON_SOUTH] = true);
    }

    // The one of an element that acts at the release of the click, under the mouse, included
    @Test
    void theClickThatValidatesDoesNotFire() {
        mouse.left = true;
        tick();
        closeScreen();
        assertFalse(mouse.getButton(GLFW_MOUSE_BUTTON_LEFT));
        assertFalse(mouse.getState(GLFW_MOUSE_BUTTON_LEFT));
        assertTrue(mouse.getRawButton(GLFW_MOUSE_BUTTON_LEFT));
        mouse.left = false;
        tick();
        assertUnseen(inputs, MenuActions.CLICK);
        assertFalse(mouse.buttonReleased(GLFW_MOUSE_BUTTON_LEFT));
        tick();
        mouse.left = true;
        tick();
        assertTrue(inputs.inputPressed(MenuActions.CLICK));
        assertTrue(mouse.buttonPressed(GLFW_MOUSE_BUTTON_LEFT));
        assertTrue(mouse.getState(GLFW_MOUSE_BUTTON_LEFT));
    }

    // Released since the start of the tick: its release is still to come for the actions
    @Test
    void aClickReleasedDuringTheTickIsHiddenToo() {
        mouse.left = true;
        tick();
        mouse.left = false;
        closeScreen();
        tick();
        assertUnseen(inputs, MenuActions.CLICK);
    }

    @Test
    void theDirectionsHeldGoOn() {
        keyboard.simulateKey(GLFW_KEY_RIGHT, Simulation.UNTIL_RELEASE);
        keyboard.simulateKey(GLFW_KEY_SPACE, Simulation.UNTIL_RELEASE);
        tick();
        closeScreen();
        assertTrue(inputs.getState(RIGHT));
        tick();
        assertTrue(inputs.getState(RIGHT));
        assertFalse(inputs.getState(FIRE));
    }

    @Test
    void everyKeyThatValidatesIsHidden() {
        keyboard.simulateKey(GLFW_KEY_ENTER, Simulation.UNTIL_RELEASE);
        keyboard.simulateKey(GLFW_KEY_SPACE, Simulation.UNTIL_RELEASE);
        source.buttons.get(1)[Gamepad.BUTTON_SOUTH] = true;
        tick();
        closeScreen();
        assertUnseen(inputs, FIRE);
        assertFalse(keyboard.getKeyState(GLFW_KEY_ENTER));

        // Each until its own release
        keyboard.simulateKeyRelease(GLFW_KEY_SPACE);
        tick();
        tick();
        assertUnseen(inputs, FIRE);
        keyboard.simulateKey(GLFW_KEY_SPACE, 1);
        tick();
        assertTrue(inputs.inputPressed(FIRE));
        assertFalse(keyboard.getKeyState(GLFW_KEY_ENTER));
    }

    @Test
    void theButtonOfAnotherPlayerIsSeen() {
        IPlayerInputs first = inputs.player(0), second = inputs.player(1);
        source.buttons.get(0)[Gamepad.BUTTON_SOUTH] = true;
        tick();
        closeScreen();
        source.buttons.get(1)[Gamepad.BUTTON_SOUTH] = true;
        tick();
        assertUnseen(first, FIRE);
        assertTrue(second.inputPressed(FIRE));
        assertTrue(inputs.inputPressed(FIRE), "without player, the hidden one is as released");

        source.buttons.get(1)[Gamepad.BUTTON_SOUTH] = false;
        tick();
        assertUnseen(first, FIRE);
        assertTrue(second.inputReleased(FIRE));
        assertTrue(inputs.inputReleased(FIRE));
    }

    @Test
    void aHeldButtonDoesNotJoin() {
        gamepads.setAutoAssign(false);
        gamepads.unassignPlayer(gamepads.getGamepad(0));
        source.buttons.get(0)[Gamepad.BUTTON_SOUTH] = true;
        tick();
        closeScreen();
        assertNull(inputs.joining(FIRE));
        source.buttons.get(0)[Gamepad.BUTTON_SOUTH] = false;
        tick();
        source.buttons.get(0)[Gamepad.BUTTON_SOUTH] = true;
        tick();
        assertSame(gamepads.getGamepad(0), inputs.joining(FIRE));
    }

    @Test
    void theScreenBelowDoesNotSeeItEither() {
        Object above = new Object();
        InputsAccess.layers().setTop(inputs, above);
        source.buttons.get(0)[Gamepad.BUTTON_EAST] = true;
        tick();
        InputsAccess.layers().setTop(inputs, screen);
        InputsAccess.layers().hideHeld(inputs);
        InputsAccess.layers().setReader(inputs, screen);
        tick();
        assertUnseen(inputs, MenuActions.BACK);
    }

    // The opening hides nothing: the stack asks for it at a closing only
    @Test
    void anOpeningLeavesWhatIsHeld() {
        InputsAccess.layers().setTop(inputs, null);
        keyboard.simulateKey(GLFW_KEY_SPACE, Simulation.UNTIL_RELEASE);
        tick();
        InputsAccess.layers().setTop(inputs, screen);
        InputsAccess.layers().setReader(inputs, screen);
        tick();
        assertTrue(inputs.getState(FIRE));
    }

    // A change of scene: no layer moves
    @Test
    void aPressOfTheSceneThatIsLeftIsForgotten() {
        InputsAccess.layers().setTop(inputs, null);
        keyboard.simulateKey(GLFW_KEY_SPACE, 3);
        tick();
        tick();
        assertTrue(inputs.pressedWithin(FIRE, 5));
        InputsAccess.layers().hideHeld(inputs);
        assertUnseen(inputs, MenuActions.VALIDATE);
        assertFalse(inputs.pressedWithin(FIRE, 5));
        tick();
        assertUnseen(inputs, FIRE);
        tick();
        assertUnseen(inputs, FIRE);
    }

    @Test
    void theEngineActionsSeeEverything() {
        keyboard.simulateKey(GLFW_KEY_SPACE, 2);
        tick();
        closeScreen();
        tick();
        assertTrue(inputs.getState(CONSOLE));
        tick();
        assertTrue(inputs.inputReleased(CONSOLE));
        assertUnseen(inputs, FIRE);
        assertFalse(mouse.isCaptured(), "given back as it was");
    }

    @Test
    void aGamepadUnpluggedIsForgotten() {
        source.buttons.get(0)[Gamepad.BUTTON_SOUTH] = true;
        tick();
        closeScreen();
        source.unplug(0);
        tick();
        assertUnseen(inputs, FIRE);
        tick();
        source.plug(0, true);
        source.buttons.get(0)[Gamepad.BUTTON_SOUTH] = true;
        tick();
        assertTrue(inputs.inputPressed(FIRE));
    }

    @Test
    void aTriggerReadsZeroUntilItIsBackUnderItsThreshold() {
        bind(stick(Gamepad.AXIS_RIGHT_TRIGGER, POSITIVE));
        Gamepad gamepad = gamepads.getGamepad(0);
        gamepad.setTriggerDeadZone(0);
        float[] axes = source.axes.get(0);
        axes[Gamepad.AXIS_RIGHT_TRIGGER] = 1;
        tick();
        closeScreen();
        assertUnseen(inputs, FIRE);
        assertEquals(0, inputs.getAxis(TRIGGER));
        assertEquals(1, gamepad.getAxis(Gamepad.AXIS_RIGHT_TRIGGER), "raw");

        axes[Gamepad.AXIS_RIGHT_TRIGGER] = 0.6f;
        tick();
        assertUnseen(inputs, FIRE);
        axes[Gamepad.AXIS_RIGHT_TRIGGER] = 0.25f;
        tick();
        assertUnseen(inputs, FIRE);
        assertEquals(0, inputs.getAxis(TRIGGER));
        tick();
        assertEquals(0.25f, inputs.getAxis(TRIGGER));
        axes[Gamepad.AXIS_RIGHT_TRIGGER] = 0.75f;
        tick();
        assertTrue(inputs.inputPressed(FIRE));
        assertEquals(0.75f, inputs.getValue(FIRE));
    }

    // An input of a game that reads the value itself: until the axis is at rest
    @Test
    void anAxisReadByItsValueWaitsForItsRest() {
        bind(new IAction() {
            @Override
            public boolean getState(IInputSource inputs) { return inputs.gamepadAxis(Gamepad.AXIS_RIGHT_TRIGGER) > 0.3f; }

            @Override
            public boolean actionPressed(IInputSource inputs) { return false; }

            @Override
            public boolean actionReleased(IInputSource inputs) { return false; }
        });
        float[] axes = source.axes.get(0);
        axes[Gamepad.AXIS_RIGHT_TRIGGER] = 1;
        tick();
        closeScreen();
        axes[Gamepad.AXIS_RIGHT_TRIGGER] = 0.2f;
        tick();
        tick();
        assertEquals(0, inputs.getAxis(TRIGGER));
        axes[Gamepad.AXIS_RIGHT_TRIGGER] = 0;
        tick();
        tick();
        axes[Gamepad.AXIS_RIGHT_TRIGGER] = 1;
        tick();
        assertTrue(inputs.inputPressed(FIRE));
    }

    // One key of two held: the action is not, what is held stays seen
    @Test
    void theHalfOfACombinationIsNotHidden() {
        bind(all(key(GLFW_KEY_SPACE), key(GLFW_KEY_LEFT_SHIFT)));
        keyboard.simulateKey(GLFW_KEY_SPACE, Simulation.UNTIL_RELEASE);
        tick();
        closeScreen();
        assertTrue(inputs.getState(FIRE));

        keyboard.simulateKey(GLFW_KEY_LEFT_SHIFT, Simulation.UNTIL_RELEASE);
        tick();
        closeScreen();
        assertUnseen(inputs, FIRE);
    }

    // What a test of a game does: the action itself, not its key
    @Test
    void aSimulatedActionFollowsTheSameRule() {
        inputs.player(1).simulatePress(MenuActions.VALIDATE, Simulation.UNTIL_RELEASE);
        inputs.simulatePress(FIRE, Simulation.UNTIL_RELEASE);
        tick();
        closeScreen();
        tick();
        assertUnseen(inputs, MenuActions.VALIDATE);
        assertUnseen(inputs.player(1), MenuActions.VALIDATE);
        assertTrue(inputs.getState(FIRE), "another action, not known to be the same button");

        inputs.player(1).simulateRelease(MenuActions.VALIDATE);
        tick();
        assertUnseen(inputs, MenuActions.VALIDATE);
        inputs.player(1).simulatePress(MenuActions.VALIDATE, 1);
        tick();
        assertTrue(inputs.inputPressed(MenuActions.VALIDATE));
        assertTrue(inputs.player(1).inputPressed(MenuActions.VALIDATE));
    }

    // Without device nor the menu actions: a server, a registry of a test
    @Test
    void withoutDeviceNothingIsHidden() {
        InputManager headless = TestInputs.Manager(TestInputs.Registry(FIRE));
        headless.init(new ActionInput[]{new ActionInput(FIRE, button(Gamepad.BUTTON_SOUTH))});
        headless.simulatePress(FIRE, 2);
        headless.updateInputs();
        InputsAccess.layers().hideHeld(headless);
        assertTrue(headless.getState(FIRE));
    }
}
