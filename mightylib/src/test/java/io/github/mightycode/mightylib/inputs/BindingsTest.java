package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisButtons;
import io.github.mightycode.mightylib.inputs.inputType.AxisInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisOnScheme;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadButton;
import io.github.mightycode.mightylib.inputs.inputType.InputOnScheme;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;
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

// The short names of the bindings: the class each one makes, and those of several inputs read with real keys
class BindingsTest {
    private static final InputScheme LEFT = InputScheme.of("test_bindings:left");
    private static final InputAction ACTION = InputAction.of("test_bindings:action");
    private static final InputAxis AXIS = InputAxis.of("test_bindings:axis");

    private final InputManager inputs = TestInputs.KeyboardManager(null, TestInputs.Registry(LEFT, ACTION, AXIS));

    private boolean held(IAction binding, int... keys) {
        inputs.simulateReleaseAll();
        inputs.updateInputs();
        inputs.init(new ActionInput[]{new ActionInput(ACTION, binding)});
        for (int key : keys)
            inputs.getKeyboardManager().simulateKey(key, 1);
        inputs.updateInputs();
        return inputs.getState(ACTION);
    }

    @Test
    void eachNameMakesItsBinding() {
        InputSimple key = assertInstanceOf(InputSimple.class, key(GLFW_KEY_A));
        assertEquals(GLFW_KEY_A, key.id());
        assertEquals(EInputType.Keyboard, key.type());

        InputSimple mouse = assertInstanceOf(InputSimple.class, mouse(GLFW_MOUSE_BUTTON_2));
        assertEquals(GLFW_MOUSE_BUTTON_2, mouse.id());
        assertEquals(EInputType.Mouse, mouse.type());

        assertEquals(Gamepad.BUTTON_SOUTH,
                assertInstanceOf(InputGamepadButton.class, button(Gamepad.BUTTON_SOUTH)).button());

        InputGamepadAxis stick = assertInstanceOf(InputGamepadAxis.class,
                stick(Gamepad.AXIS_LEFT_Y, InputGamepadAxis.NEGATIVE));
        assertEquals(Gamepad.AXIS_LEFT_Y, stick.axis());
        assertEquals(InputGamepadAxis.NEGATIVE, stick.direction());
        assertEquals(InputGamepadAxis.DEFAULT_THRESHOLD, stick.threshold());
        assertThrows(IllegalArgumentException.class, () -> stick(Gamepad.AXIS_LEFT_Y, 0));

        IAction input = key(GLFW_KEY_A);
        InputOnScheme action = assertInstanceOf(InputOnScheme.class, on(LEFT, input));
        assertSame(LEFT, action.scheme());
        assertSame(input, action.input());
        AxisButtons buttons = new AxisButtons(key(GLFW_KEY_A), key(GLFW_KEY_D));
        AxisOnScheme axis = assertInstanceOf(AxisOnScheme.class, on(LEFT, buttons));
        assertSame(LEFT, axis.scheme());
        assertSame(buttons, axis.axis());
    }

    @Test
    void anyOfThemIsEnough() {
        IAction three = any(key(GLFW_KEY_A), key(GLFW_KEY_B), key(GLFW_KEY_C));
        assertFalse(held(three));
        assertTrue(held(three, GLFW_KEY_A));
        assertTrue(held(three, GLFW_KEY_B));
        assertTrue(held(three, GLFW_KEY_C));
        assertFalse(held(three, GLFW_KEY_D));
    }

    @Test
    void allOfThemAreNeeded() {
        IAction three = all(key(GLFW_KEY_A), key(GLFW_KEY_B), key(GLFW_KEY_C));
        assertFalse(held(three, GLFW_KEY_A, GLFW_KEY_B));
        assertFalse(held(three, GLFW_KEY_B, GLFW_KEY_C));
        assertTrue(held(three, GLFW_KEY_A, GLFW_KEY_B, GLFW_KEY_C));
    }

    // The keys held at each tick, the others released: P where the action is pressed, R where it is released
    private String edges(IAction binding, int[]... ticks) {
        inputs.init(new ActionInput[]{new ActionInput(ACTION, binding)});
        StringBuilder edges = new StringBuilder();
        for (int[] keys : ticks) {
            inputs.getKeyboardManager().simulateReleaseAll();
            for (int key : keys)
                inputs.getKeyboardManager().simulateKey(key, Simulation.UNTIL_RELEASE);
            inputs.updateInputs();
            assertFalse(inputs.inputPressed(ACTION) && inputs.inputReleased(ACTION));
            edges.append(inputs.inputPressed(ACTION) ? 'P' : inputs.inputReleased(ACTION) ? 'R' : '-');
        }
        return edges.toString();
    }

    // Down with the first and up with the last, whatever moves in the same tick
    @Test
    void anyOfThemIsPressedOnce() {
        int[] none = {}, a = {GLFW_KEY_A}, b = {GLFW_KEY_B}, bc = {GLFW_KEY_B, GLFW_KEY_C};
        int[] all = {GLFW_KEY_A, GLFW_KEY_B, GLFW_KEY_C};
        IAction three = any(key(GLFW_KEY_A), key(GLFW_KEY_B), key(GLFW_KEY_C));
        assertEquals("-P--R", edges(three, none, a, all, b, none));
        assertEquals("P-R-", edges(three, all, all, none, none), "all in the same tick");
        assertEquals("P--R", edges(three, a, bc, a, none), "from one to the others");
    }

    // Down with the last and up with the first, whatever moves in the same tick
    @Test
    void allOfThemArePressedOnce() {
        int[] none = {}, a = {GLFW_KEY_A}, ab = {GLFW_KEY_A, GLFW_KEY_B}, bc = {GLFW_KEY_B, GLFW_KEY_C};
        int[] all = {GLFW_KEY_A, GLFW_KEY_B, GLFW_KEY_C};
        IAction three = all(key(GLFW_KEY_A), key(GLFW_KEY_B), key(GLFW_KEY_C));
        assertEquals("--P-R-", edges(three, a, ab, all, all, ab, none));
        assertEquals("P-R-", edges(three, all, all, none, none), "all in the same tick");
        assertEquals("---", edges(three, ab, bc, none), "never together");
    }

    // The keys of the scheme are read by its player only
    @Test
    void onASchemeReadsForItsPlayer() {
        inputs.players().assign(LEFT, 1);
        inputs.init(new ActionInput[]{new ActionInput(ACTION, on(LEFT, key(GLFW_KEY_A)))},
                new AxisInput[]{new AxisInput(AXIS, on(LEFT, new AxisButtons(key(GLFW_KEY_A), key(GLFW_KEY_D))))});
        inputs.getKeyboardManager().simulateKey(GLFW_KEY_A, 1);
        inputs.updateInputs();
        assertTrue(inputs.player(1).getState(ACTION));
        assertEquals(-1f, inputs.player(1).getAxis(AXIS));
        assertFalse(inputs.player(0).getState(ACTION));
        assertEquals(0f, inputs.player(0).getAxis(AXIS));
    }
}
