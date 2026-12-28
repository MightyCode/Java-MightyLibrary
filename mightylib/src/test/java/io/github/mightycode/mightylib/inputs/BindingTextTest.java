package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.inputType.InputAnd;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadButton;
import io.github.mightycode.mightylib.inputs.inputType.InputOr;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.all;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.any;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.button;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.format;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.mouse;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.on;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.parse;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.stick;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The text of an entry of a binding, written then read back
class BindingTextTest {
    @Test
    void eachEntryIsWrittenThenReadBack() {
        Map<String, IAction> entries = new LinkedHashMap<>();
        entries.put("key:LEFT_SHIFT", key(GLFW_KEY_LEFT_SHIFT));
        entries.put("key:1", key(GLFW_KEY_1));
        entries.put("key:KP_ADD", key(GLFW_KEY_KP_ADD));
        // A code no constant names
        entries.put("key:33", key(33));
        entries.put("mouse:LEFT", mouse(GLFW_MOUSE_BUTTON_LEFT));
        entries.put("mouse:RIGHT", mouse(GLFW_MOUSE_BUTTON_RIGHT));
        entries.put("mouse:MIDDLE", mouse(GLFW_MOUSE_BUTTON_MIDDLE));
        entries.put("mouse:4", mouse(GLFW_MOUSE_BUTTON_4));
        entries.put("mouse:8", mouse(GLFW_MOUSE_BUTTON_8));
        entries.put("button:SOUTH", button(Gamepad.BUTTON_SOUTH));
        entries.put("axis:LEFT_X:NEGATIVE", stick(Gamepad.AXIS_LEFT_X, InputGamepadAxis.NEGATIVE));
        entries.put("axis:RIGHT_TRIGGER:POSITIVE:0.35",
                new InputGamepadAxis(Gamepad.AXIS_RIGHT_TRIGGER, InputGamepadAxis.POSITIVE, 0.35f));
        entries.put("key:LEFT_CONTROL+key:S", all(key(GLFW_KEY_LEFT_CONTROL), key(GLFW_KEY_S)));
        entries.put("key:LEFT_CONTROL+key:LEFT_ALT+mouse:LEFT",
                all(key(GLFW_KEY_LEFT_CONTROL), key(GLFW_KEY_LEFT_ALT), mouse(GLFW_MOUSE_BUTTON_LEFT)));
        entries.put("(key:LEFT_SHIFT|key:RIGHT_SHIFT)+key:TAB",
                all(any(key(GLFW_KEY_LEFT_SHIFT), key(GLFW_KEY_RIGHT_SHIFT)), key(GLFW_KEY_TAB)));
        entries.put("key:TAB+(key:A|key:B+key:C|key:D)",
                all(key(GLFW_KEY_TAB), any(key(GLFW_KEY_A), all(key(GLFW_KEY_B), key(GLFW_KEY_C)), key(GLFW_KEY_D))));

        for (Map.Entry<String, IAction> entry : entries.entrySet()) {
            assertEquals(entry.getKey(), format(entry.getValue()));
            assertEquals(entry.getKey(), format(parse(entry.getKey())));
        }
    }

    @Test
    void theEntryReadIsTheOneWritten() {
        InputSimple key = assertInstanceOf(InputSimple.class, parse("key:LEFT_SHIFT"));
        assertEquals(GLFW_KEY_LEFT_SHIFT, key.id());
        assertEquals(EInputType.Keyboard, key.type());

        InputSimple mouse = assertInstanceOf(InputSimple.class, parse("mouse:4"));
        assertEquals(GLFW_MOUSE_BUTTON_4, mouse.id());
        assertEquals(EInputType.Mouse, mouse.type());

        assertEquals(Gamepad.BUTTON_START, assertInstanceOf(InputGamepadButton.class, parse("button:START")).button());

        InputGamepadAxis axis = assertInstanceOf(InputGamepadAxis.class, parse("axis:LEFT_Y:NEGATIVE:0.35"));
        assertEquals(Gamepad.AXIS_LEFT_Y, axis.axis());
        assertEquals(InputGamepadAxis.NEGATIVE, axis.direction());
        assertEquals(0.35f, axis.threshold());

        InputAnd both = assertInstanceOf(InputAnd.class, parse("(key:A|key:B)+key:TAB"));
        assertInstanceOf(InputOr.class, both.first());
        assertEquals(GLFW_KEY_TAB, assertInstanceOf(InputSimple.class, both.second()).id());
    }

    @Test
    void theCaseAndTheSpacesAroundAnInputDoNotMatter() {
        assertEquals("(key:LEFT_SHIFT|key:RIGHT_SHIFT)+key:TAB",
                format(parse("( Key:left_shift | KEY:Right_Shift ) + key:tab")));
        assertEquals("axis:LEFT_X:NEGATIVE", format(parse("AXIS:left_x:negative:0.5")));
        assertEquals("mouse:MIDDLE", format(parse("mouse:middle")));
    }

    // The two classes of a gamepad button are the same input
    @Test
    void aGamepadButtonHasOneText() {
        assertEquals("button:EAST", format(new InputSimple(Gamepad.BUTTON_EAST, EInputType.Controller)));
        assertEquals("button:EAST", format(button(Gamepad.BUTTON_EAST)));
    }

    private static void assertNotWritten(IAction input, String reason) {
        String message = assertThrows(IllegalArgumentException.class, () -> format(input)).getMessage();
        assertTrue(message.contains(reason), message);
    }

    @Test
    void whatIsNotOneEntryIsNotWritten() {
        IAction key = key(GLFW_KEY_A);
        assertNotWritten(any(key, key(GLFW_KEY_B)), "several entries");
        assertNotWritten(on(InputScheme.of("test_text:left"), key), "test_text:left");
        assertNotWritten(all(key, on(InputScheme.of("test_text:left"), key)), "test_text:left");
        assertNotWritten(all(key, button(Gamepad.BUTTON_SOUTH)), "->key:A+button:SOUTH<-");
        assertNotWritten(new ActionInput(InputAction.of("test_text:save"), key), "The binding of an action");
        assertNotWritten(null, "input of the game");
        assertNotWritten(new InputSimple(GLFW_KEY_A, EInputType.None), "no device");
        assertNotWritten(key(GLFW_KEY_UNKNOWN), "Key must be");
        assertNotWritten(mouse(8), "Mouse button must be");
    }

    // The message names the wrong part
    private static void assertRefused(String text, String reason) {
        String message = assertThrows(IllegalArgumentException.class, () -> parse(text), text).getMessage();
        assertTrue(message.contains("->" + text + "<-") && message.contains(reason), message);
    }

    @Test
    void aTextThatIsNotAnEntryIsRefused() {
        assertRefused("", "an input is missing at the character 1");
        assertRefused("key:A+", "an input is missing at the character 7");
        assertRefused("key:A++key:B", "an input is missing at the character 7");
        assertRefused("key", "key:NAME");
        assertRefused("key:", "Unknown key -><-");
        assertRefused("key:A:B", "key:NAME");
        assertRefused("key:LAST", "Unknown key ->LAST<-");
        assertRefused("key:A+key:NOTHING", "in ->key:NOTHING<-");
        assertRefused("key:5000", "Key must be");
        assertRefused("pen:TIP", "unknown device ->pen<-");
        assertRefused("mouse:1", "unknown mouse button ->1<-");
        assertRefused("mouse:9", "unknown mouse button ->9<-");
        assertRefused("button:CROSS", "Unknown gamepad button ->CROSS<-");
        assertRefused("axis:LEFT_X", "axis:NAME:DIRECTION");
        assertRefused("axis:MIDDLE_X:NEGATIVE", "Unknown gamepad axis ->MIDDLE_X<-");
        assertRefused("axis:LEFT_X:LEFT", "unknown direction ->LEFT<-");
        assertRefused("axis:LEFT_X:NEGATIVE:half", "the threshold ->half<-");
        for (String threshold : List.of("0", "1.5", "-0.5", "NaN"))
            assertRefused("axis:LEFT_X:NEGATIVE:" + threshold, "Threshold must be");
        assertRefused("key:A+button:SOUTH", "held with a gamepad");
        assertRefused("(key:A|key:B)", "a choice alone");
        assertRefused("(key:A|key:B", "not closed");
        assertRefused("(key:A)+key:B", "a choice of two inputs at least");
        assertRefused("key:A|key:B", "nothing is expected from ->|key:B<-");
        assertRefused("key:A)", "nothing is expected from ->)<-");
        assertRefused("key:A(key:B|key:C)", "nothing is expected from ->(key:B|key:C)<-");
    }

    // A damaged file: an error to report, not a full stack
    @Test
    void aTextTooLongIsRefused() {
        for (String text : List.of("(".repeat(200_000), "key:A" + "+key:A".repeat(50_000)))
            assertTrue(assertThrows(IllegalArgumentException.class, () -> parse(text)).getMessage().contains("1000"));
        assertThrows(NullPointerException.class, () -> parse(null));
    }
}
