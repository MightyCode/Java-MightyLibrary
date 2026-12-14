package io.github.mightycode.mightylib.inputs;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.lwjgl.glfw.GLFW.*;

// The translation of the GLFW order to the engine one (the constants of GLFW are copied at compilation: no GLFW call),
// and the names of the engine buttons
class GlfwGamepadSourceTest {
    @Test
    void eachGlfwButtonGivesTheEngineButtonAtTheSamePlace() {
        int[] table = GlfwGamepadSource.BUTTONS_OF_GLFW;
        assertEquals(GLFW_GAMEPAD_BUTTON_LAST + 1, table.length);
        assertEquals(Gamepad.BUTTON_SOUTH, table[GLFW_GAMEPAD_BUTTON_A]);
        assertEquals(Gamepad.BUTTON_EAST, table[GLFW_GAMEPAD_BUTTON_B]);
        assertEquals(Gamepad.BUTTON_WEST, table[GLFW_GAMEPAD_BUTTON_X]);
        assertEquals(Gamepad.BUTTON_NORTH, table[GLFW_GAMEPAD_BUTTON_Y]);
        assertEquals(Gamepad.BUTTON_LEFT_SHOULDER, table[GLFW_GAMEPAD_BUTTON_LEFT_BUMPER]);
        assertEquals(Gamepad.BUTTON_RIGHT_SHOULDER, table[GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER]);
        assertEquals(Gamepad.BUTTON_BACK, table[GLFW_GAMEPAD_BUTTON_BACK]);
        assertEquals(Gamepad.BUTTON_START, table[GLFW_GAMEPAD_BUTTON_START]);
        assertEquals(Gamepad.BUTTON_GUIDE, table[GLFW_GAMEPAD_BUTTON_GUIDE]);
        assertEquals(Gamepad.BUTTON_LEFT_STICK, table[GLFW_GAMEPAD_BUTTON_LEFT_THUMB]);
        assertEquals(Gamepad.BUTTON_RIGHT_STICK, table[GLFW_GAMEPAD_BUTTON_RIGHT_THUMB]);
        assertEquals(Gamepad.BUTTON_DPAD_UP, table[GLFW_GAMEPAD_BUTTON_DPAD_UP]);
        assertEquals(Gamepad.BUTTON_DPAD_RIGHT, table[GLFW_GAMEPAD_BUTTON_DPAD_RIGHT]);
        assertEquals(Gamepad.BUTTON_DPAD_DOWN, table[GLFW_GAMEPAD_BUTTON_DPAD_DOWN]);
        assertEquals(Gamepad.BUTTON_DPAD_LEFT, table[GLFW_GAMEPAD_BUTTON_DPAD_LEFT]);

        Set<Integer> engineButtons = new HashSet<>();
        for (int button : table)
            assertTrue(engineButtons.add(button), "Two GLFW buttons give " + Gamepad.buttonName(button));
    }

    @Test
    void axesKeepTheirOrder() {
        int[] table = GlfwGamepadSource.AXES_OF_GLFW;
        assertEquals(GLFW_GAMEPAD_AXIS_LAST + 1, table.length);
        assertEquals(Gamepad.AXIS_LEFT_X, table[GLFW_GAMEPAD_AXIS_LEFT_X]);
        assertEquals(Gamepad.AXIS_LEFT_Y, table[GLFW_GAMEPAD_AXIS_LEFT_Y]);
        assertEquals(Gamepad.AXIS_RIGHT_X, table[GLFW_GAMEPAD_AXIS_RIGHT_X]);
        assertEquals(Gamepad.AXIS_RIGHT_Y, table[GLFW_GAMEPAD_AXIS_RIGHT_Y]);
        assertEquals(Gamepad.AXIS_LEFT_TRIGGER, table[GLFW_GAMEPAD_AXIS_LEFT_TRIGGER]);
        assertEquals(Gamepad.AXIS_RIGHT_TRIGGER, table[GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER]);
    }

    @Test
    void namesArePositionsAndParseBack() {
        assertEquals("SOUTH", Gamepad.buttonName(Gamepad.BUTTON_SOUTH));
        assertEquals("LEFT_PADDLE_1", Gamepad.buttonName(Gamepad.BUTTON_LEFT_PADDLE_1));
        assertEquals("MISC_6", Gamepad.buttonName(Gamepad.BUTTON_MISC_6));
        for (int button = 0; button < Gamepad.BUTTONS; ++button)
            assertEquals(button, Gamepad.parseButton(Gamepad.buttonName(button).toLowerCase(java.util.Locale.ROOT)));
        assertEquals(Gamepad.BUTTONS, Gamepad.buttonNames().size());
        // The labels of a model are not names: A is EAST on a Nintendo pad
        assertThrows(IllegalArgumentException.class, () -> Gamepad.parseButton("A"));
    }
}
