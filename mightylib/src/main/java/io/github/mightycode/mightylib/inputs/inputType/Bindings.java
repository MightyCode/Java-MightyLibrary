package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.InputScheme;

/**
 * Short names for the usual bindings, to import statically where a plugin declares its actions:
 * <pre>{@code
 * registry.inputs().action(JUMP, any(key(GLFW_KEY_SPACE), button(Gamepad.BUTTON_SOUTH)));
 * registry.inputs().action(FIRE, any(on(LEFT, key(GLFW_KEY_SPACE)), on(RIGHT, key(GLFW_KEY_ENTER))));
 * }</pre>
 * Each one makes the class of this package it names: the constructors do the same.
 */
public final class Bindings {
    private Bindings() {}

    /** One of the inputs at least: {@link InputOr} of all of them. */
    public static IAction any(IAction first, IAction second, IAction... others) {
        IAction result = new InputOr(first, second);
        for (IAction other : others)
            result = new InputOr(result, other);
        return result;
    }

    /** Every input held together: {@link InputAnd} of all of them. */
    public static IAction all(IAction first, IAction second, IAction... others) {
        IAction result = new InputAnd(first, second);
        for (IAction other : others)
            result = new InputAnd(result, other);
        return result;
    }

    /** @param key its position on a US keyboard, a GLFW_KEY_ constant, whatever the layout of the system */
    public static IAction key(int key) {
        return new InputSimple(key, EInputType.Keyboard);
    }

    /** @param button a GLFW_MOUSE_BUTTON_ constant */
    public static IAction mouse(int button) {
        return new InputSimple(button, EInputType.Mouse);
    }

    /** @param button a Gamepad.BUTTON_ constant */
    public static IAction button(int button) {
        return new InputGamepadButton(button);
    }

    /**
     * A stick pushed beyond the half in a direction, or a trigger.
     * @param axis      a Gamepad.AXIS_ constant
     * @param direction {@link InputGamepadAxis#POSITIVE} (right, down, a trigger) or {@link InputGamepadAxis#NEGATIVE}
     * @throws IllegalArgumentException for another direction
     */
    public static IAction stick(int axis, int direction) {
        return new InputGamepadAxis(axis, direction);
    }

    /** The keys and the mouse of the input belong to the scheme: {@link InputOnScheme}. */
    public static IAction on(InputScheme scheme, IAction input) {
        return new InputOnScheme(scheme, input);
    }

    /**
     * The keys and the mouse of the axis belong to the scheme: {@link AxisOnScheme}. The actions an
     * {@link AxisButtons} reads by their key keep the schemes of their own bindings.
     */
    public static AxisBinding on(InputScheme scheme, IAxis axis) {
        return new AxisOnScheme(scheme, axis);
    }
}
