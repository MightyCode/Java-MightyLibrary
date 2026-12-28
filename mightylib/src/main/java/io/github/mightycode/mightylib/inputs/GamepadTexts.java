package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis;

import static io.github.mightycode.mightylib.inputs.Gamepad.*;

// English names of the buttons and axes of the gamepads for the player, by model: what is printed or told by the maker,
// else the usual name of the place
final class GamepadTexts {
    private static final String[] BUTTONS_BY_DEFAULT = new String[BUTTONS];

    static {
        BUTTONS_BY_DEFAULT[BUTTON_SOUTH] = "Bottom button";
        BUTTONS_BY_DEFAULT[BUTTON_EAST] = "Right button";
        BUTTONS_BY_DEFAULT[BUTTON_WEST] = "Left button";
        BUTTONS_BY_DEFAULT[BUTTON_NORTH] = "Top button";
        BUTTONS_BY_DEFAULT[BUTTON_BACK] = "Back";
        BUTTONS_BY_DEFAULT[BUTTON_GUIDE] = "Guide";
        BUTTONS_BY_DEFAULT[BUTTON_START] = "Start";
        BUTTONS_BY_DEFAULT[BUTTON_LEFT_STICK] = "Left stick press";
        BUTTONS_BY_DEFAULT[BUTTON_RIGHT_STICK] = "Right stick press";
        BUTTONS_BY_DEFAULT[BUTTON_LEFT_SHOULDER] = "Left bumper";
        BUTTONS_BY_DEFAULT[BUTTON_RIGHT_SHOULDER] = "Right bumper";
        BUTTONS_BY_DEFAULT[BUTTON_DPAD_UP] = "D-pad up";
        BUTTONS_BY_DEFAULT[BUTTON_DPAD_DOWN] = "D-pad down";
        BUTTONS_BY_DEFAULT[BUTTON_DPAD_LEFT] = "D-pad left";
        BUTTONS_BY_DEFAULT[BUTTON_DPAD_RIGHT] = "D-pad right";
        BUTTONS_BY_DEFAULT[BUTTON_MISC_1] = "Extra button 1";
        BUTTONS_BY_DEFAULT[BUTTON_RIGHT_PADDLE_1] = "Right paddle 1";
        BUTTONS_BY_DEFAULT[BUTTON_LEFT_PADDLE_1] = "Left paddle 1";
        BUTTONS_BY_DEFAULT[BUTTON_RIGHT_PADDLE_2] = "Right paddle 2";
        BUTTONS_BY_DEFAULT[BUTTON_LEFT_PADDLE_2] = "Left paddle 2";
        BUTTONS_BY_DEFAULT[BUTTON_TOUCHPAD] = "Touchpad";
        BUTTONS_BY_DEFAULT[BUTTON_MISC_2] = "Extra button 2";
        BUTTONS_BY_DEFAULT[BUTTON_MISC_3] = "Extra button 3";
        BUTTONS_BY_DEFAULT[BUTTON_MISC_4] = "Extra button 4";
        BUTTONS_BY_DEFAULT[BUTTON_MISC_5] = "Extra button 5";
        BUTTONS_BY_DEFAULT[BUTTON_MISC_6] = "Extra button 6";
    }

    private GamepadTexts() {}

    // The label is the one of the pad itself, when it has one: a face button
    static String OfButton(EGamepadType type, EGamepadButtonLabel label, int button) {
        if (label != EGamepadButtonLabel.UNKNOWN)
            return label.text();

        String text = OfModel(type, button);
        return text != null ? text : BUTTONS_BY_DEFAULT[button];
    }

    // Null: the usual name
    private static String OfModel(EGamepadType type, int button) {
        switch (type) {
            case XBOX_360:
                return button == BUTTON_LEFT_SHOULDER || button == BUTTON_RIGHT_SHOULDER ? OfXbox(button) : null;
            case XBOX_ONE:
                return OfXbox(button);
            case PS3:
            case PS4:
            case PS5:
                return OfPlayStation(type, button);
            case SWITCH_PRO:
            case JOYCON_PAIR:
            case JOYCON_LEFT:
            case JOYCON_RIGHT:
                return OfNintendo(type, button);
            default:
                return null;
        }
    }

    private static String OfXbox(int button) {
        switch (button) {
            case BUTTON_BACK:
                return "View";
            case BUTTON_GUIDE:
                return "Xbox";
            case BUTTON_START:
                return "Menu";
            case BUTTON_LEFT_SHOULDER:
                return "LB";
            case BUTTON_RIGHT_SHOULDER:
                return "RB";
            case BUTTON_MISC_1:
                return "Share";
            case BUTTON_RIGHT_PADDLE_1:
                return "P1";
            case BUTTON_RIGHT_PADDLE_2:
                return "P2";
            case BUTTON_LEFT_PADDLE_1:
                return "P3";
            case BUTTON_LEFT_PADDLE_2:
                return "P4";
            default:
                return null;
        }
    }

    private static String OfPlayStation(EGamepadType type, int button) {
        switch (button) {
            case BUTTON_BACK:
                if (type == EGamepadType.PS5)
                    return "Create";
                return type == EGamepadType.PS4 ? "Share" : "Select";
            case BUTTON_GUIDE:
                return "PS";
            case BUTTON_START:
                return type == EGamepadType.PS3 ? "Start" : "Options";
            case BUTTON_LEFT_STICK:
                return "L3";
            case BUTTON_RIGHT_STICK:
                return "R3";
            case BUTTON_LEFT_SHOULDER:
                return "L1";
            case BUTTON_RIGHT_SHOULDER:
                return "R1";
            case BUTTON_MISC_1:
                return type == EGamepadType.PS5 ? "Mute" : null;
            default:
                return null;
        }
    }

    private static String OfNintendo(EGamepadType type, int button) {
        // Held sideways, a Joy-Con alone has its two shoulder buttons on the rail, and one of the two small ones
        boolean alone = type == EGamepadType.JOYCON_LEFT || type == EGamepadType.JOYCON_RIGHT;
        switch (button) {
            case BUTTON_BACK:
                return alone ? null : "-";
            case BUTTON_GUIDE:
                return type == EGamepadType.JOYCON_LEFT ? null : "Home";
            case BUTTON_START:
                return type == EGamepadType.JOYCON_LEFT ? "-" : "+";
            case BUTTON_LEFT_SHOULDER:
                return alone ? "SL" : "L";
            case BUTTON_RIGHT_SHOULDER:
                return alone ? "SR" : "R";
            case BUTTON_MISC_1:
                return alone ? null : "Capture";
            default:
                return null;
        }
    }

    static String OfAxis(EGamepadType type, int axis) {
        switch (axis) {
            case AXIS_LEFT_X:
            case AXIS_LEFT_Y:
                return "Left stick";
            case AXIS_RIGHT_X:
            case AXIS_RIGHT_Y:
                return "Right stick";
            default:
                return OfTrigger(type, axis == AXIS_LEFT_TRIGGER);
        }
    }

    // A stick with its direction: y is positive downward. A trigger has one direction only
    static String OfAxis(EGamepadType type, int axis, int direction) {
        String text = OfAxis(type, axis);
        boolean positive = direction == InputGamepadAxis.POSITIVE;
        switch (axis) {
            case AXIS_LEFT_X:
            case AXIS_RIGHT_X:
                return text + (positive ? " right" : " left");
            case AXIS_LEFT_Y:
            case AXIS_RIGHT_Y:
                return text + (positive ? " down" : " up");
            default:
                return text;
        }
    }

    private static String OfTrigger(EGamepadType type, boolean left) {
        switch (type) {
            case XBOX_360:
            case XBOX_ONE:
                return left ? "LT" : "RT";
            case PS3:
            case PS4:
            case PS5:
                return left ? "L2" : "R2";
            case SWITCH_PRO:
            case JOYCON_PAIR:
                return left ? "ZL" : "ZR";
            default:
                return left ? "Left trigger" : "Right trigger";
        }
    }
}
