package io.github.mightycode.mightylib.inputs;

import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_MIDDLE;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT;

// The names of the inputs on a keyboard (null: without window, their fixed names) and a gamepad (null: any model)
final class DeviceNames implements IInputNames {
    private final KeyboardManager keyboard;
    private final Gamepad gamepad;

    DeviceNames(KeyboardManager keyboard, Gamepad gamepad) {
        this.keyboard = keyboard;
        this.gamepad = gamepad;
    }

    @Override
    public String key(int key) { return keyboard == null ? KeyNames.Of(key) : keyboard.keyLabel(key); }

    @Override
    public String mouseButton(int button) {
        switch (button) {
            case GLFW_MOUSE_BUTTON_LEFT:
                return "Left click";
            case GLFW_MOUSE_BUTTON_RIGHT:
                return "Right click";
            case GLFW_MOUSE_BUTTON_MIDDLE:
                return "Middle click";
            default:
                return "Mouse " + (button + 1);
        }
    }

    @Override
    public String button(int button) {
        return gamepad == null ? Gamepad.buttonText(EGamepadType.UNKNOWN, button) : gamepad.buttonText(button);
    }

    @Override
    public String axis(int axis, int direction) {
        return gamepad == null ? Gamepad.axisText(EGamepadType.UNKNOWN, axis, direction)
                : gamepad.axisText(axis, direction);
    }
}
