package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis;
import io.github.mightycode.mightylib.inputs.internal.ControlInputs;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.all;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.any;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.button;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.mouse;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.on;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.stick;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The groups of the inputs of an action, and when two entries are the same input
class InputGroupTest {
    private static final InputScheme LEFT = InputScheme.of("test_group:left_side");
    private static final InputScheme RIGHT = InputScheme.of("test_group:right_side");
    private static final InputGroup LEFT_GROUP = InputGroup.of(LEFT);
    private static final int TRIGGER = Gamepad.AXIS_RIGHT_TRIGGER;

    private static final class Custom implements IAction {
        @Override
        public boolean getState(IInputSource inputs) { return false; }

        @Override
        public boolean actionPressed(IInputSource inputs) { return false; }

        @Override
        public boolean actionReleased(IInputSource inputs) { return false; }
    }

    @Test
    void aGroupIsThatOfItsSchemeOrOfTheGamepads() {
        assertEquals(LEFT_GROUP, InputGroup.of(InputScheme.of("test_group:left_side")));
        assertEquals(LEFT_GROUP, InputGroup.Labelled(LEFT, "Another label"));
        assertEquals(LEFT_GROUP.hashCode(), InputGroup.Labelled(LEFT, "Another label").hashCode());
        assertNotEquals(LEFT_GROUP, InputGroup.of(RIGHT));
        assertNotEquals(InputGroup.GAMEPADS, LEFT_GROUP);
        assertNull(InputGroup.GAMEPADS.scheme());
        assertEquals("test_group:left_side", LEFT_GROUP.toString());
        assertEquals("gamepads", InputGroup.GAMEPADS.toString());
    }

    @Test
    void aGroupIsNamedByItsScheme() {
        assertEquals("Left side", LEFT_GROUP.label());
        assertEquals("Keyboard and mouse", InputGroup.of(InputScheme.KEYBOARD_MOUSE).label());
        assertEquals("Gamepads", InputGroup.GAMEPADS.label());
        assertEquals("Player 1", InputGroup.Labelled(LEFT, "Player 1").label());
    }

    @Test
    void aGroupAcceptsTheInputsOfItsDevices() {
        for (IAction entry : List.of(key(GLFW_KEY_A), mouse(GLFW_MOUSE_BUTTON_1), on(LEFT, key(GLFW_KEY_A)),
                all(any(key(GLFW_KEY_LEFT_SHIFT), key(GLFW_KEY_RIGHT_SHIFT)), key(GLFW_KEY_TAB)))) {
            assertTrue(LEFT_GROUP.accepts(entry));
            assertFalse(InputGroup.GAMEPADS.accepts(entry));
        }
        for (IAction entry : List.of(button(Gamepad.BUTTON_SOUTH), stick(TRIGGER, InputGamepadAxis.POSITIVE))) {
            assertTrue(InputGroup.GAMEPADS.accepts(entry));
            assertFalse(LEFT_GROUP.accepts(entry));
        }
        // Of another scheme, several entries, of two devices, of the game, of no device
        for (IAction entry : List.of(on(RIGHT, key(GLFW_KEY_A)), any(key(GLFW_KEY_A), key(GLFW_KEY_B)),
                all(key(GLFW_KEY_A), button(Gamepad.BUTTON_SOUTH)), new Custom(), key(2000), button(99)))
            assertFalse(LEFT_GROUP.accepts(entry) || InputGroup.GAMEPADS.accepts(entry));
    }

    // The threshold belongs to the action, a combination is compared as a whole
    @Test
    void theSameInputHasTheSameKey() {
        InputGamepadAxis light = new InputGamepadAxis(TRIGGER, InputGamepadAxis.POSITIVE, 0.2f);
        assertEquals("axis:RIGHT_TRIGGER:POSITIVE", ControlInputs.Key(light));
        assertEquals("axis:RIGHT_TRIGGER:POSITIVE+button:SOUTH",
                ControlInputs.Key(all(light, button(Gamepad.BUTTON_SOUTH))));
        IAction save = all(key(GLFW_KEY_LEFT_CONTROL), key(GLFW_KEY_S));
        assertNotEquals(ControlInputs.Key(key(GLFW_KEY_S)), ControlInputs.Key(save));
        assertEquals(List.of("key:LEFT_CONTROL", "key:S"), ControlInputs.Parts(save));
        assertNull(ControlInputs.Key(new Custom()));

        assertEquals(0.2f, ControlInputs.ThresholdOf(List.of(button(Gamepad.BUTTON_SOUTH),
                all(button(Gamepad.BUTTON_WEST), light))));
        assertEquals(0.5f, ControlInputs.ThresholdOf(List.of(save)));
        IAction changed = ControlInputs.WithThreshold(light, 0.35f);
        assertEquals(0.35f, assertInstanceOf(InputGamepadAxis.class, changed).threshold());
        assertSame(save, ControlInputs.WithThreshold(save, 0.35f));
    }
}
