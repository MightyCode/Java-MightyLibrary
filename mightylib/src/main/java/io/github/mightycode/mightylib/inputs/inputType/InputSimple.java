package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.IInputNames;
import io.github.mightycode.mightylib.inputs.IInputSource;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.inputs.MouseManager;
import org.lwjgl.glfw.GLFW;

/**
 * One key, mouse button or gamepad button, by its code and its device. An absent device (no window) is never pressed.
 */
public final class InputSimple implements IAction {
    private final int inputId;
    private final EInputType inputType;

    public InputSimple(int inputId, EInputType type){
        this.inputId = inputId;
        this.inputType = type;
    }

    public int id() { return inputId; }
    public EInputType type() { return inputType; }

    // Whether a keyboard or a mouse has the code: another one is never pressed and has no name
    boolean hasCode() {
        switch (inputType) {
            case Keyboard:
                return inputId >= GLFW.GLFW_KEY_SPACE && inputId <= GLFW.GLFW_KEY_LAST;
            case Mouse:
                return inputId >= 0 && inputId < MouseManager.MOUSE_BUTTONS;
            default:
                // Those of the gamepads refuse a wrong code
                return true;
        }
    }

    @Override
    public boolean getState(IInputSource inputs) {
        switch (inputType){
            case Keyboard:
                KeyboardManager keyboard = inputs.keyboard();
                return keyboard != null && keyboard.getKeyState(inputId);
            case Mouse:
                MouseManager mouse = inputs.mouse();
                return mouse != null && mouse.getState(inputId);
            case Controller:
                return inputs.gamepadButton(inputId);
            default:
                // Nothing to do for the other values
                return false;
        }
    }

    @Override
    public boolean actionPressed(IInputSource inputs) {
        switch (inputType){
            case Keyboard:
                KeyboardManager keyboard = inputs.keyboard();
                return keyboard != null && keyboard.keyPressed(inputId);
            case Mouse:
                MouseManager mouse = inputs.mouse();
                return mouse != null && mouse.buttonPressed(inputId);
            case Controller:
                return inputs.gamepadButtonPressed(inputId);
            default:
                // Nothing to do for the other values
                return false;
        }
    }

    @Override
    public boolean actionReleased(IInputSource inputs) {
        switch (inputType){
            case Keyboard:
                KeyboardManager keyboard = inputs.keyboard();
                return keyboard != null && keyboard.keyReleased(inputId);
            case Mouse:
                MouseManager mouse = inputs.mouse();
                return mouse != null && mouse.buttonReleased(inputId);
            case Controller:
                return inputs.gamepadButtonReleased(inputId);
            default:
                // Nothing to do for the other values
                return false;
        }
    }

    @Override
    public String text(IInputNames names) {
        if (!hasCode())
            return "";

        switch (inputType) {
            case Keyboard:
                return names.key(inputId);
            case Mouse:
                return names.mouseButton(inputId);
            case Controller:
                return names.button(inputId);
            default:
                return "";
        }
    }
}
