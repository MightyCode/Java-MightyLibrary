package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.inputs.MouseManager;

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

    @Override
    public boolean getState(IInputManager inputManager) {
       switch (inputType){
           case Keyboard:
               return keyboard(inputManager) != null && keyboard(inputManager).getKeyState(inputId);
           case Mouse:
               return mouse(inputManager) != null && mouse(inputManager).getState(inputId);
           case Controller:
               return gamepads(inputManager) != null && gamepads(inputManager).getButton(inputId, GamepadManager.ANY_PLAYER);
           default:
               // Nothing to do for the other values
               break;
       }

       return false;
    }

    @Override
    public boolean actionPressed(IInputManager inputManager) {
        switch (inputType){
            case Keyboard:
                return keyboard(inputManager) != null && keyboard(inputManager).keyPressed(inputId);
            case Mouse:
                return mouse(inputManager) != null && mouse(inputManager).buttonPressed(inputId);
            case Controller:
                return gamepads(inputManager) != null && gamepads(inputManager).buttonPressed(inputId, GamepadManager.ANY_PLAYER);
            default:
                // Nothing to do for the other values
                break;
        }

        return false;
    }

    @Override
    public boolean actionReleased(IInputManager inputManager) {
        switch (inputType){
            case Keyboard:
                return keyboard(inputManager) != null && keyboard(inputManager).keyReleased(inputId);
            case Mouse:
                return mouse(inputManager) != null && mouse(inputManager).buttonReleased(inputId);
            case Controller:
                return gamepads(inputManager) != null && gamepads(inputManager).buttonReleased(inputId, GamepadManager.ANY_PLAYER);
            default:
                // Nothing to do for the other values
                break;
        }

        return false;
    }

    private static KeyboardManager keyboard(IInputManager inputManager) {
        return inputManager.getKeyboardManager();
    }

    private static MouseManager mouse(IInputManager inputManager) {
        return inputManager.getMouseManager();
    }

    private static GamepadManager gamepads(IInputManager inputManager) {
        return inputManager.getGamepadManager();
    }
}
