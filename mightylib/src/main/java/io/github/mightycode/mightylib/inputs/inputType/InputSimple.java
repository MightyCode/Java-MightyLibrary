package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.GamepadManager;

/**
 * One key, mouse button or gamepad button, by its code and its device.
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
               return inputManager.getKeyboardManager().getKeyState(inputId);
           case Mouse:
               return inputManager.getMouseManager().getState(inputId);
           case Controller:
               return inputManager.getGamepadManager().getButton(inputId, GamepadManager.ANY_PLAYER);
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
                return inputManager.getKeyboardManager().keyPressed(inputId);
            case Mouse:
                return inputManager.getMouseManager().buttonPressed(inputId);
            case Controller:
                return inputManager.getGamepadManager().buttonPressed(inputId, GamepadManager.ANY_PLAYER);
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
                return inputManager.getKeyboardManager().keyReleased(inputId);
            case Mouse:
                return inputManager.getMouseManager().buttonReleased(inputId);
            case Controller:
                return inputManager.getGamepadManager().buttonReleased(inputId, GamepadManager.ANY_PLAYER);
            default:
                // Nothing to do for the other values
                break;
        }

        return false;
    }
}
