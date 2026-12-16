package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.GamepadManager;

/**
 * A gamepad button ({@code Gamepad.BUTTON_...}) of a player, or of any gamepad (GamepadManager.ANY_PLAYER).
 */
public final class InputGamepadButton implements IAction {
    private final int button;
    private final int player;

    public InputGamepadButton(int button) {
        this(button, GamepadManager.ANY_PLAYER);
    }

    public InputGamepadButton(int button, int player) {
        this.button = button;
        this.player = player;
    }

    public int button() { return button; }
    public int player() { return player; }

    @Override
    public boolean getState(IInputManager inputManager) {
        GamepadManager gamepads = inputManager.getGamepadManager();
        return gamepads != null && gamepads.getButton(button, player);
    }

    @Override
    public boolean actionPressed(IInputManager inputManager) {
        GamepadManager gamepads = inputManager.getGamepadManager();
        return gamepads != null && gamepads.buttonPressed(button, player);
    }

    @Override
    public boolean actionReleased(IInputManager inputManager) {
        GamepadManager gamepads = inputManager.getGamepadManager();
        return gamepads != null && gamepads.buttonReleased(button, player);
    }
}
