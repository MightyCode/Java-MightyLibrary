package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.options.IOptionValues;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.OptionType;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.github.mightycode.mightylib.inputs.TestControls.GAMEPADS;
import static io.github.mightycode.mightylib.inputs.TestControls.KEYBOARD;
import static io.github.mightycode.mightylib.inputs.TestControls.texts;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.button;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.on;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.parse;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The inputs a player chose for an action: the value of its option and its text in the file
class ControlTypeTest {
    private static final InputScheme LEFT = InputScheme.of("test_control:left");
    private static final Option<ActionInputs> OPTION =
            ControlType.option(InputAction.of("test_control:menu/open_map"));
    private static final OptionType<ActionInputs> TYPE = OPTION.type();

    private static ActionInputs read(String json) {
        return TYPE.read(new JSONObject(json));
    }

    // The message says which part is wrong
    private static void assertRefused(String part, String json) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> read(json));
        assertTrue(error.getMessage().contains(part), error.getMessage());
    }

    @Test
    void theOptionIsInTheNamespaceOfItsAction() {
        assertEquals("test_control:controls/menu/open_map", OPTION.identifier().toString());
        assertSame(ActionInputs.NONE, OPTION.defaultValue());
        assertFalse(OPTION.isHidden());
    }

    @Test
    void aValueComesBackFromItsText() {
        ActionInputs value = ActionInputs.NONE
                .with(InputGroup.of(LEFT), List.of(key(GLFW_KEY_SPACE), parse("key:LEFT_CONTROL+key:S")))
                .with(GAMEPADS, List.of(button(Gamepad.BUTTON_SOUTH), parse("axis:LEFT_X:NEGATIVE")))
                .with(KEYBOARD, List.of());
        JSONObject json = assertInstanceOf(JSONObject.class, TYPE.write(value));
        assertTrue(json.similar(new JSONObject("{\"test_control:left\": [\"key:SPACE\", \"key:LEFT_CONTROL+key:S\"],"
                + "\"gamepads\": [\"button:SOUTH\", \"axis:LEFT_X:NEGATIVE\"], \"mightylib:keyboard_mouse\": []}")));

        assertEquals(value, TYPE.read(json));
        assertEquals(value.hashCode(), TYPE.read(json).hashCode());
        assertEquals(value, TYPE.parse(TYPE.format(value)));
        assertSame(value, TYPE.constrain(value, IOptionValues.DEFAULTS));
        assertEquals(ActionInputs.NONE, read("{}"));
        assertNotEquals(value, value.without(KEYBOARD));
    }

    // Its threshold belongs to the action, an input given twice is one
    @Test
    void anInputIsKeptOnceWithoutItsThreshold() {
        ActionInputs value = read("{\"gamepads\": [\"axis:LEFT_X:NEGATIVE:0.35\", \"button:SOUTH\", "
                + "\"axis:LEFT_X:NEGATIVE\"]}");
        assertEquals(List.of("axis:LEFT_X:NEGATIVE", "button:SOUTH"), texts(value.entries(GAMEPADS)));
        ActionInputs left = ActionInputs.NONE.with(InputGroup.of(LEFT), List.of(on(LEFT, key(GLFW_KEY_A))));
        assertEquals(List.of("key:A"), texts(left.entries(InputGroup.of(LEFT))));
        assertThrows(IllegalArgumentException.class,
                () -> ActionInputs.NONE.with(KEYBOARD, List.of(on(LEFT, key(GLFW_KEY_A)))));
    }

    @Test
    void aWrongTextIsRefusedWithItsPart() {
        assertRefused("BANANA", "{\"gamepads\": [\"button:SOUTH\", \"button:BANANA\"]}");
        assertRefused("key:A", "{\"gamepads\": [\"key:A\"]}");
        assertRefused("button:SOUTH", "{\"test_control:left\": [\"button:SOUTH\"]}");
        assertRefused("12", "{\"gamepads\": [12]}");
        assertRefused("gamepads", "{\"gamepads\": \"button:SOUTH\"}");
        assertThrows(IllegalArgumentException.class, () -> TYPE.read(new JSONArray()));
        assertThrows(IllegalArgumentException.class, () -> TYPE.parse("key:A"));
    }

    // One of a mod that is gone comes back with it; what cannot be a scheme is a mistake
    @Test
    void theGroupOfAnUnknownSchemeIsKept() {
        assertEquals(List.of("key:A"),
                texts(read("{\"gone:right\": [\"key:A\"]}").entries(InputGroup.of(InputScheme.of("gone:right")))));
        assertRefused("keyboard", "{\"keyboard\": [\"key:A\"]}");
    }

    @Test
    void theGroupsNotChangedAreNotInTheValue() {
        ActionInputs value = ActionInputs.NONE.with(GAMEPADS, List.of());
        assertTrue(value.isChanged(GAMEPADS));
        assertFalse(value.isChanged(KEYBOARD));
        assertTrue(value.entries(KEYBOARD).isEmpty());
        assertFalse(value.isEmpty());
        assertSame(ActionInputs.NONE, value.without(GAMEPADS));
        assertSame(value, value.without(KEYBOARD));
    }
}
