package io.github.mightycode.mightylib.inputs;

/**
 * Model of a gamepad ({@code Gamepad.getType}), as SDL recognizes it: to show the right button images or labels. GLFW
 * does not tell the model: its gamepads are {@link #UNKNOWN}.
 */
public enum EGamepadType {
    /** Model not known (GLFW, or a pad SDL does not recognize). Labels of an Xbox pad. */
    UNKNOWN,
    /** A standard pad without a known model. Labels of an Xbox pad. */
    STANDARD,
    XBOX_360,
    XBOX_ONE,
    PS3,
    PS4,
    PS5,
    SWITCH_PRO,
    /** One Joy-Con held sideways, alone. */
    JOYCON_LEFT,
    JOYCON_RIGHT,
    /** Two Joy-Con used as one pad. */
    JOYCON_PAIR,
    /** A virtual gamepad without a chosen model ({@code GamepadManager.connectVirtual()}). Labels of an Xbox pad. */
    VIRTUAL
}
