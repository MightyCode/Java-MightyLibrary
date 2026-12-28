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

    /**
     * The text of one entry of an action ({@link ActionBindings}), to write it in a file: {@code key:LEFT_SHIFT},
     * {@code mouse:LEFT} (then {@code RIGHT}, {@code MIDDLE}, {@code 4} to {@code 8}), {@code button:SOUTH},
     * {@code axis:LEFT_X:NEGATIVE} (with its threshold when it is not a half: {@code axis:LEFT_X:NEGATIVE:0.35});
     * inputs held together {@code key:LEFT_CONTROL+key:S}, with a choice in them
     * {@code (key:LEFT_SHIFT|key:RIGHT_SHIFT)+key:TAB}. It names positions, whatever the layout and the gamepad:
     * {@link #parse} reads it back.
     * @throws IllegalArgumentException for an input of the game, an input with its scheme, a key or a click held with a
     *                                  gamepad, or a choice alone, which is several entries
     */
    public static String format(IAction entry) { return BindingText.Format(entry); }

    /**
     * The entry written by {@link #format}, in upper or lower case.
     * @throws IllegalArgumentException for a text that is not one, the message names the wrong part; or that has more
     *                                  than 1000 characters
     */
    public static IAction parse(String text) { return BindingText.Parse(text); }
}
