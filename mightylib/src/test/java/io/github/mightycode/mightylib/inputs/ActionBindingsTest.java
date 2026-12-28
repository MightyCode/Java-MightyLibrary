package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionBindings;
import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.inputType.InputAnd;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis;
import io.github.mightycode.mightylib.inputs.inputType.InputOnScheme;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.all;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.any;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.button;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.format;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.mouse;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.on;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.stick;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The entries of a binding by device: choices taken apart in their order, schemes, combinations, inputs of a game
class ActionBindingsTest {
    private static final InputScheme LEFT = InputScheme.of("test_entries:left");
    private static final InputScheme RIGHT = InputScheme.of("test_entries:right");
    private static final InputAction ACTION = InputAction.of("test_entries:action");

    // An input written by a game: the engine knows nothing of it
    private static final class Custom implements IAction {
        @Override
        public boolean getState(IInputSource inputs) { return inputs.keyboard() != null; }

        @Override
        public boolean actionPressed(IInputSource inputs) { return false; }

        @Override
        public boolean actionReleased(IInputSource inputs) { return false; }
    }

    private static List<String> texts(List<IAction> entries) {
        return entries.stream().map(entry -> format(entry)).collect(Collectors.toList());
    }

    private static void assertEntries(ActionBindings bindings, IInputDevice device, String... texts) {
        assertEquals(List.of(texts), texts(bindings.entries(device)));
    }

    // The fire of a duel on one keyboard: a half each, and the gamepads
    @Test
    void theHalvesOfAKeyboardAndTheGamepadsAreApart() {
        ActionBindings fire = ActionBindings.Of(any(on(LEFT, key(GLFW_KEY_SPACE)), on(RIGHT, key(GLFW_KEY_ENTER)),
                any(button(Gamepad.BUTTON_SOUTH), stick(Gamepad.AXIS_RIGHT_TRIGGER, InputGamepadAxis.POSITIVE))));
        assertEquals(List.of(LEFT, RIGHT), fire.schemes());
        assertEntries(fire, LEFT, "key:SPACE");
        assertEntries(fire, RIGHT, "key:ENTER");
        assertEntries(fire, InputScheme.KEYBOARD_MOUSE);
        assertEquals(List.of("button:SOUTH", "axis:RIGHT_TRIGGER:POSITIVE"), texts(fire.gamepads()));
        assertTrue(fire.others().isEmpty());
    }

    @Test
    void theOrderOfTheDeclarationIsKeptThroughNestedChoices() {
        ActionBindings bindings = ActionBindings.Of(new ActionInput(ACTION, any(key(GLFW_KEY_UP),
                any(mouse(GLFW_MOUSE_BUTTON_4), button(Gamepad.BUTTON_DPAD_UP)), any(key(GLFW_KEY_W), key(GLFW_KEY_Z)),
                new InputSimple(Gamepad.BUTTON_NORTH, EInputType.Controller))));
        assertEquals(List.of(InputScheme.KEYBOARD_MOUSE), bindings.schemes());
        assertEntries(bindings, InputScheme.KEYBOARD_MOUSE, "key:UP", "mouse:4", "key:W", "key:Z");
        assertEquals(List.of("button:DPAD_UP", "button:NORTH"), texts(bindings.gamepads()));
    }

    // A scheme is a part of the keyboard: the button in it is of the gamepad of who reads
    @Test
    void aButtonUnderASchemeIsOfTheGamepads() {
        ActionBindings bindings = ActionBindings.Of(
                on(LEFT, any(key(GLFW_KEY_A), button(Gamepad.BUTTON_WEST), on(RIGHT, key(GLFW_KEY_B)), key(GLFW_KEY_C))));
        assertEntries(bindings, LEFT, "key:A", "key:C");
        assertEntries(bindings, RIGHT, "key:B");
        assertEquals(List.of("button:WEST"), texts(bindings.gamepads()));
    }

    @Test
    void everyGamepadHasTheEntriesOfTheGamepads() {
        GamepadManager gamepads = TestInputs.Gamepads();
        Gamepad gamepad = gamepads.connectVirtual();
        ActionBindings bindings = ActionBindings.Of(any(key(GLFW_KEY_A), button(Gamepad.BUTTON_WEST)));
        assertEquals(bindings.gamepads(), bindings.entries(gamepad));
        assertThrows(IllegalArgumentException.class, () -> bindings.entries(new IInputDevice() {}));
        assertThrows(NullPointerException.class, () -> bindings.entries((IInputDevice) null));
    }

    @Test
    void inputsHeldTogetherAreOneEntry() {
        ActionBindings previous = ActionBindings.Of(any(
                all(any(key(GLFW_KEY_LEFT_SHIFT), key(GLFW_KEY_RIGHT_SHIFT)), key(GLFW_KEY_TAB)),
                all(button(Gamepad.BUTTON_LEFT_SHOULDER), button(Gamepad.BUTTON_WEST))));
        assertEntries(previous, InputScheme.KEYBOARD_MOUSE, "(key:LEFT_SHIFT|key:RIGHT_SHIFT)+key:TAB");
        assertEquals(List.of("button:LEFT_SHOULDER+button:WEST"), texts(previous.gamepads()));

        // An entry does not repeat its scheme, wherever it was written
        ActionBindings inside = ActionBindings.Of(all(on(LEFT, key(GLFW_KEY_A)), on(LEFT, key(GLFW_KEY_B))));
        assertEntries(inside, LEFT, "key:A+key:B");
        ActionBindings around = ActionBindings.Of(on(LEFT, all(key(GLFW_KEY_A), key(GLFW_KEY_B))));
        assertEntries(around, LEFT, "key:A+key:B");
    }

    // Of several groups or of the game: it starts the action, but is of no device
    @Test
    void whatTheEngineCannotDescribeIsApart() {
        IAction custom = new Custom();
        IAction mixed = all(key(GLFW_KEY_A), button(Gamepad.BUTTON_SOUTH));
        IAction halves = all(on(LEFT, key(GLFW_KEY_A)), on(RIGHT, key(GLFW_KEY_B)));
        IAction withCustom = all(key(GLFW_KEY_A), custom);
        ActionBindings bindings = ActionBindings.Of(any(custom, key(GLFW_KEY_E), mixed, halves, withCustom));
        assertEquals(List.of(custom, mixed, halves, withCustom), bindings.others());
        assertEntries(bindings, InputScheme.KEYBOARD_MOUSE, "key:E");
        assertTrue(bindings.gamepads().isEmpty());
        for (IAction other : bindings.others())
            assertThrows(IllegalArgumentException.class, () -> format(other));
    }

    @Test
    void anInputOfAGameKeepsItsScheme() {
        IAction custom = new Custom();
        InputOnScheme other = assertInstanceOf(InputOnScheme.class,
                ActionBindings.Of(on(LEFT, any(custom, key(GLFW_KEY_A)))).others().get(0));
        assertSame(LEFT, other.scheme());
        assertSame(custom, other.input());
    }

    private static void assertGroups(ActionBindings bindings, InputGroup... groups) {
        assertEquals(List.of(groups), bindings.groups());
    }

    // What the entries give back, read again, is the same: the halves, the combinations and the inputs of a game too
    @Test
    void theEntriesOfAGroupChangeAlone() {
        IAction custom = new Custom();
        IAction binding = any(on(LEFT, any(custom, key(GLFW_KEY_SPACE))), on(RIGHT, key(GLFW_KEY_ENTER)),
                button(Gamepad.BUTTON_SOUTH), custom, key(GLFW_KEY_E));
        ActionBindings fire = ActionBindings.Of(binding);
        assertSame(binding, fire.binding());
        assertGroups(fire, InputGroup.of(LEFT), InputGroup.of(RIGHT), InputGroup.of(InputScheme.KEYBOARD_MOUSE),
                InputGroup.GAMEPADS);

        ActionBindings changed = fire.with(InputGroup.of(LEFT),
                List.of(key(GLFW_KEY_F), all(on(LEFT, key(GLFW_KEY_LEFT_CONTROL)), key(GLFW_KEY_S))));
        for (ActionBindings read : List.of(changed, ActionBindings.Of(changed.binding()))) {
            assertGroups(read, InputGroup.of(LEFT), InputGroup.of(RIGHT), InputGroup.of(InputScheme.KEYBOARD_MOUSE),
                    InputGroup.GAMEPADS);
            assertEntries(read, LEFT, "key:F", "key:LEFT_CONTROL+key:S");
            assertEntries(read, RIGHT, "key:ENTER");
            assertEntries(read, InputScheme.KEYBOARD_MOUSE, "key:E");
            assertEquals(List.of("button:SOUTH"), texts(read.entries(InputGroup.GAMEPADS)));
            assertEquals(2, read.others().size());
            assertSame(LEFT, assertInstanceOf(InputOnScheme.class, read.others().get(0)).scheme());
            assertSame(custom, read.others().get(1));
        }
        assertEntries(fire, LEFT, "key:SPACE");
    }

    @Test
    void aBindingThatDoesNotChangeIsTheSame() {
        IAction binding = any(key(GLFW_KEY_A), stick(Gamepad.AXIS_LEFT_X, InputGamepadAxis.POSITIVE));
        ActionBindings bindings = ActionBindings.Of(binding);
        assertSame(bindings, bindings.with(InputGroup.of(InputScheme.KEYBOARD_MOUSE), List.of(key(GLFW_KEY_A))));
        assertSame(bindings, bindings.with(InputGroup.of(RIGHT), List.of()));
        // Another threshold is another binding
        assertNotSame(bindings, bindings.with(InputGroup.GAMEPADS,
                List.of(new InputGamepadAxis(Gamepad.AXIS_LEFT_X, InputGamepadAxis.POSITIVE, 0.35f))));
    }

    @Test
    void aGroupIsAddedAndEmptied() {
        ActionBindings bindings = ActionBindings.Of(key(GLFW_KEY_A));
        ActionBindings both = bindings.with(InputGroup.GAMEPADS, List.of(button(Gamepad.BUTTON_WEST)));
        assertGroups(both, InputGroup.of(InputScheme.KEYBOARD_MOUSE), InputGroup.GAMEPADS);
        ActionBindings gamepads = both.with(InputGroup.of(InputScheme.KEYBOARD_MOUSE), List.of());
        assertGroups(gamepads, InputGroup.GAMEPADS);
        assertSame(ActionBindings.NONE, gamepads.with(InputGroup.GAMEPADS, List.of()));
        assertNull(ActionBindings.NONE.binding());
        assertEntries(ActionBindings.NONE.with(InputGroup.of(LEFT), List.of(key(GLFW_KEY_B))), LEFT, "key:B");
        assertThrows(IllegalArgumentException.class,
                () -> bindings.with(InputGroup.GAMEPADS, List.of(key(GLFW_KEY_B))));
    }

    @Test
    void theListsCannotBeChanged() {
        ActionBindings bindings = ActionBindings.Of(any(key(GLFW_KEY_A), button(Gamepad.BUTTON_WEST), new Custom()));
        IAction entry = key(GLFW_KEY_B);
        assertThrows(UnsupportedOperationException.class,
                () -> bindings.entries(InputScheme.KEYBOARD_MOUSE).add(entry));
        assertThrows(UnsupportedOperationException.class, () -> bindings.gamepads().add(entry));
        assertThrows(UnsupportedOperationException.class, () -> bindings.others().add(entry));
        assertThrows(UnsupportedOperationException.class, () -> bindings.schemes().add(LEFT));
    }

    @Test
    void aWindowTellsTheEntriesOfItsActions() {
        InputManager inputs = TestInputs.Manager(TestInputs.Registry(ACTION));
        assertSame(ActionBindings.NONE, inputs.bindings(ACTION));
        assertTrue(ActionBindings.NONE.schemes().isEmpty());
        assertTrue(ActionBindings.NONE.entries(LEFT).isEmpty());
        assertThrows(IllegalStateException.class,
                () -> inputs.bindings(InputAction.of("test_entries:unknown")));

        inputs.init(new ActionInput[]{new ActionInput(ACTION, new InputAnd(key(GLFW_KEY_A), key(GLFW_KEY_B)))});
        assertEntries(inputs.bindings(ACTION), InputScheme.KEYBOARD_MOUSE, "key:A+key:B");
        assertSame(inputs.bindings(ACTION), inputs.bindings(ACTION));

        inputs.bindDefaults(true);
        assertSame(ActionBindings.NONE, inputs.bindings(ACTION));
    }
}
