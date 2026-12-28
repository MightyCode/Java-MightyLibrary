package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.registry.InputsSection;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static io.github.mightycode.mightylib.inputs.TestControls.GAMEPADS;
import static io.github.mightycode.mightylib.inputs.TestControls.KEYBOARD;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.any;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.button;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.stick;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The next input of a group: what is taken, what is not, and what nobody else reads meanwhile
class InputPickerTest {
    private static final InputAction JUMP = InputAction.of("game:jump");
    private static final InputAction STEP = InputAction.of("game:step");
    private static final float TICK = 0.1f;

    private FakeGamepadSource source;
    private GamepadManager gamepads;
    private FakeMouse mouse;
    private KeyboardManager keyboard;
    private InputManager inputs;

    @BeforeEach
    void setUp() { start(settings -> {}); }

    private void start(Consumer<InputsSection> settings) {
        InputRegistry registry = TestControls.collect(TestControls.plugin("game", section -> settings.accept(section
                .action(JUMP, any(key(GLFW_KEY_ENTER), key(GLFW_KEY_J), button(Gamepad.BUTTON_EAST)))
                .action(STEP, stick(Gamepad.AXIS_LEFT_X, 1))))).inputs();
        source = new FakeGamepadSource();
        gamepads = new GamepadManager(source);
        gamepads.init();
        source.plug(0, true);
        source.plug(1, true);
        mouse = new FakeMouse();
        keyboard = new KeyboardManager();
        inputs = new InputManager(keyboard, mouse, new InputPlayers(registry, gamepads), registry);
        inputs.bindDefaults(true);
        tick();
    }

    private void tick() {
        gamepads.updateInputs();
        inputs.updateInputs();
    }

    private void tick(InputPicker picker) {
        tick();
        picker.update(TICK);
    }

    private void hold(int key) { keyboard.simulateKey(key, Simulation.UNTIL_RELEASE); }

    private static void assertPicked(String entry, InputPicker picker) {
        assertFalse(picker.isWaiting());
        assertNotNull(picker.entry());
        assertEquals(entry, Bindings.format(picker.entry()));
        assertEquals(0, picker.timeLeft());
    }

    private void assertWaiting(InputPicker picker) {
        assertTrue(picker.isWaiting());
        assertNull(picker.entry());
        assertTrue(inputs.focus().isCurrent(picker));
    }

    private void assertCancelled(InputPicker picker) {
        assertFalse(picker.isWaiting());
        assertNull(picker.entry());
        assertFalse(inputs.focus().isHeld());
    }

    private InputPicker picker(InputGroup group) { return new InputPicker(inputs, group).start(); }

    // ---- What is taken ----

    // At its press, a modifier alone too: never a combination
    @Test
    void theFirstKeyIsTakenAtItsPress() {
        InputPicker picker = picker(KEYBOARD);
        tick(picker);
        assertWaiting(picker);
        hold(GLFW_KEY_LEFT_SHIFT);
        tick(picker);
        assertPicked("key:LEFT_SHIFT", picker);
        hold(GLFW_KEY_A);
        tick(picker);
        assertPicked("key:LEFT_SHIFT", picker);

        picker.start();
        assertNull(picker.entry());
        tick(picker);
        assertWaiting(picker);
        keyboard.simulateKeyRelease(GLFW_KEY_A);
        tick(picker);
        hold(GLFW_KEY_A);
        tick(picker);
        assertPicked("key:A", picker);
    }

    @Test
    void aMouseButtonIsOneOfAScheme() {
        InputPicker picker = picker(KEYBOARD);
        mouse.left = true;
        tick(picker);
        assertPicked("mouse:LEFT", picker);
    }

    @Test
    void anyGamepadAnswers() {
        InputPicker picker = picker(GAMEPADS);
        source.buttons.get(1)[Gamepad.BUTTON_WEST] = true;
        tick(picker);
        assertPicked("button:WEST", picker);

        picker.start();
        source.axes.get(0)[Gamepad.AXIS_RIGHT_TRIGGER] = 0.4f;
        tick(picker);
        assertWaiting(picker);
        source.axes.get(0)[Gamepad.AXIS_RIGHT_TRIGGER] = 0.7f;
        tick(picker);
        assertPicked("axis:RIGHT_TRIGGER:POSITIVE", picker);

        picker.start();
        source.axes.get(1)[Gamepad.AXIS_LEFT_Y] = -1;
        tick(picker);
        assertPicked("axis:LEFT_Y:NEGATIVE", picker);
    }

    @Test
    void anInputOfAnotherDeviceIsIgnored() {
        InputPicker picker = picker(GAMEPADS);
        hold(GLFW_KEY_A);
        mouse.left = true;
        tick(picker);
        assertWaiting(picker);

        picker = picker(KEYBOARD);
        source.buttons.get(0)[Gamepad.BUTTON_SOUTH] = true;
        source.axes.get(0)[Gamepad.AXIS_LEFT_X] = 1;
        tick(picker);
        assertWaiting(picker);
    }

    // The code 100 is the one of no key
    @Test
    void aKeyWithoutNameIsIgnored() {
        InputPicker picker = picker(KEYBOARD);
        hold(100);
        tick(picker);
        assertWaiting(picker);
    }

    // ---- What is held at the start ----

    @Test
    void whatIsHeldAtTheStartCountsOnceReleased() {
        hold(GLFW_KEY_ENTER);
        hold(GLFW_KEY_B);
        tick();
        InputPicker picker = picker(KEYBOARD);
        for (int i = 0; i < 3; ++i) {
            tick(picker);
            assertWaiting(picker);
        }
        keyboard.simulateKeyRelease(GLFW_KEY_ENTER);
        tick(picker);
        assertWaiting(picker);
        // The other one is stuck
        hold(GLFW_KEY_ENTER);
        tick(picker);
        assertPicked("key:ENTER", picker);
    }

    @Test
    void aStickThatDriftsPreventsNothing() {
        source.axes.get(0)[Gamepad.AXIS_LEFT_X] = 0.8f;
        tick();
        InputPicker picker = picker(GAMEPADS);
        tick(picker);
        assertWaiting(picker);
        source.axes.get(0)[Gamepad.AXIS_LEFT_X] = 0.6f;
        tick(picker);
        assertWaiting(picker);
        // Its other direction is another input
        source.axes.get(0)[Gamepad.AXIS_LEFT_X] = -0.8f;
        tick(picker);
        assertPicked("axis:LEFT_X:NEGATIVE", picker);
    }

    @Test
    void aGamepadPluggedWithAButtonHeldTakesNothing() {
        InputPicker picker = picker(GAMEPADS);
        source.plug(2, true);
        source.buttons.get(2)[Gamepad.BUTTON_NORTH] = true;
        tick(picker);
        tick(picker);
        assertWaiting(picker);
        source.buttons.get(2)[Gamepad.BUTTON_NORTH] = false;
        tick(picker);
        source.buttons.get(2)[Gamepad.BUTTON_NORTH] = true;
        tick(picker);
        assertPicked("button:NORTH", picker);
    }

    // ---- Nobody else reads ----

    // Enter validates the menus and jumps: neither while it waits, nor until it is released
    @Test
    void theInputTakenIsReadByNobodyElse() {
        InputPicker picker = picker(KEYBOARD);
        hold(GLFW_KEY_ENTER);
        tick();
        assertFalse(inputs.getState(MenuActions.VALIDATE));
        picker.update(TICK);
        assertPicked("key:ENTER", picker);
        assertFalse(inputs.focus().isHeld());
        for (int i = 0; i < 3; ++i) {
            assertUnseen(MenuActions.VALIDATE);
            assertUnseen(JUMP);
            assertTrue(keyboard.getKeyEvents().isEmpty() && keyboard.getRawKeyEvents().isEmpty(), "typed");
            tick();
        }
        keyboard.simulateKeyRelease(GLFW_KEY_ENTER);
        tick();
        assertUnseen(MenuActions.VALIDATE);
        hold(GLFW_KEY_ENTER);
        tick();
        assertTrue(inputs.inputPressed(MenuActions.VALIDATE));
    }

    private void assertUnseen(InputAction action) {
        assertFalse(inputs.getState(action) || inputs.inputPressed(action) || inputs.inputReleased(action)
                || inputs.pressedWithin(action, 10), action.toString());
    }

    // The east button goes back in the menus
    @Test
    void theButtonOrTheStickTakenIsReadByNobodyElse() {
        InputPicker picker = picker(GAMEPADS);
        source.buttons.get(0)[Gamepad.BUTTON_EAST] = true;
        tick(picker);
        assertPicked("button:EAST", picker);
        assertUnseen(MenuActions.BACK);
        source.buttons.get(0)[Gamepad.BUTTON_EAST] = false;
        tick();
        assertUnseen(MenuActions.BACK);

        picker.start();
        source.axes.get(0)[Gamepad.AXIS_LEFT_X] = 1;
        tick(picker);
        assertPicked("axis:LEFT_X:POSITIVE", picker);
        assertUnseen(MenuActions.RIGHT);
        assertUnseen(STEP);
        source.axes.get(0)[Gamepad.AXIS_LEFT_X] = 0;
        tick();
        source.axes.get(0)[Gamepad.AXIS_LEFT_X] = 1;
        tick();
        assertTrue(inputs.inputPressed(STEP));
    }

    // ---- The end without input ----

    // Escape and Start, whatever is waited for; they stay hidden too
    @Test
    void thePauseCancels() {
        InputPicker picker = picker(GAMEPADS);
        hold(GLFW_KEY_ESCAPE);
        tick(picker);
        assertCancelled(picker);
        assertUnseen(MenuActions.PAUSE);
        assertUnseen(MenuActions.BACK);

        // Still held: it cancels nothing before its release
        picker = picker(KEYBOARD);
        tick(picker);
        assertWaiting(picker);
        source.buttons.get(1)[Gamepad.BUTTON_START] = true;
        tick(picker);
        assertCancelled(picker);
        source.buttons.get(1)[Gamepad.BUTTON_START] = false;
        tick();

        picker = picker(KEYBOARD);
        inputs.simulatePress(MenuActions.PAUSE, 2);
        tick(picker);
        assertCancelled(picker);
        assertUnseen(MenuActions.PAUSE);
        inputs.simulateRelease(MenuActions.PAUSE);
        tick();

        // By the simulation of another player too
        picker = picker(KEYBOARD);
        inputs.player(1).simulatePress(MenuActions.PAUSE, 2);
        tick(picker);
        assertCancelled(picker);
    }

    @Test
    void anotherActionOrNoneCancels() {
        InputPicker picker = new InputPicker(inputs, KEYBOARD).setCancelAction(JUMP).start();
        hold(GLFW_KEY_ESCAPE);
        tick(picker);
        assertPicked("key:ESCAPE", picker);
        picker.start();
        hold(GLFW_KEY_J);
        tick(picker);
        assertCancelled(picker);

        picker = new InputPicker(inputs, GAMEPADS).setCancelAction(null).start();
        source.buttons.get(0)[Gamepad.BUTTON_START] = true;
        tick(picker);
        assertPicked("button:START", picker);
        assertThrows(IllegalStateException.class,
                () -> new InputPicker(inputs, KEYBOARD).setCancelAction(InputAction.of("game:gone")));
    }

    // The player chooses its inputs: Escape is one of them
    @Test
    void aPauseOpenToThePlayerDoesNotCancel() {
        start(section -> section.remappable(MenuActions.PAUSE, "Pause"));
        InputPicker picker = picker(KEYBOARD);
        hold(GLFW_KEY_ESCAPE);
        tick(picker);
        assertPicked("key:ESCAPE", picker);
    }

    @Test
    void theDelayEndsTheWait() {
        InputPicker picker = picker(KEYBOARD);
        assertEquals(InputPicker.DEFAULT_SECONDS, picker.timeLeft());
        picker.setSeconds(3 * TICK).start();
        tick(picker);
        tick(picker);
        assertWaiting(picker);
        assertEquals(TICK, picker.timeLeft(), 0.001f);
        tick();
        picker.update(2 * TICK);
        assertCancelled(picker);
        assertThrows(IllegalArgumentException.class, () -> picker.setSeconds(0));
    }

    @Test
    void withoutGamepadNothingIsWaitedFor() {
        InputPicker picker = picker(GAMEPADS);
        source.unplug(0);
        tick(picker);
        assertWaiting(picker);
        source.unplug(1);
        tick(picker);
        assertCancelled(picker);

        assertFalse(InputPicker.isAvailable(inputs, GAMEPADS));
        assertTrue(InputPicker.isAvailable(inputs, KEYBOARD));
        picker.start();
        assertCancelled(picker);
        // A joystick without mapping reads nothing
        source.plug(0, false);
        tick();
        assertFalse(InputPicker.isAvailable(inputs, GAMEPADS));
    }

    @Test
    void theConsoleOrAScreenTakesTheInputs() {
        InputPicker picker = picker(KEYBOARD);
        inputs.focus().request("console");
        hold(GLFW_KEY_A);
        tick(picker);
        assertFalse(picker.isWaiting());
        assertNull(picker.entry());
        assertEquals("console", inputs.focus().current());
        inputs.focus().release("console");

        picker.start();
        Object screen = new Object();
        InputsAccess.layers().setTop(inputs, screen);
        assertFalse(inputs.focus().isHeld());
        picker.update(TICK);
        assertCancelled(picker);
        picker.start();
        assertCancelled(picker);
    }

    // The next scene is the same layer (none): it must read its inputs, though nobody ended the wait
    @Test
    void aChangeOfSceneCancels() {
        InputPicker picker = picker(KEYBOARD);
        inputs.focus().request("console");
        InputsAccess.layers().endLayerFocuses(inputs);
        assertEquals("console", inputs.focus().current());
        inputs.focus().release("console");
        assertFalse(inputs.focus().isHeld());
        picker.update(TICK);
        assertCancelled(picker);
    }

    @Test
    void theLossOfTheWindowCancels() {
        boolean[] focused = {false};
        InputPicker picker = new InputPicker(inputs, KEYBOARD).start(() -> focused[0]);
        // A window driven by a tool never had it
        tick(picker);
        assertWaiting(picker);
        focused[0] = true;
        tick(picker);
        assertWaiting(picker);
        focused[0] = false;
        tick(picker);
        assertCancelled(picker);
    }

    @Test
    void theCodeCancels() {
        InputPicker picker = picker(KEYBOARD);
        picker.cancel();
        assertCancelled(picker);
        hold(GLFW_KEY_A);
        tick(picker);
        assertCancelled(picker);
        assertTrue(inputs.getKeyboardManager().getKeyState(GLFW_KEY_A));
    }
}
