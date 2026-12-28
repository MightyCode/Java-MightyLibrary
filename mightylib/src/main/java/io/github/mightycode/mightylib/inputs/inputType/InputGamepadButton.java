package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.IInputNames;
import io.github.mightycode.mightylib.inputs.IInputSource;

/**
 * A gamepad button ({@code Gamepad.BUTTON_...}), of the gamepad of the player who reads it, or of any gamepad without
 * player.
 */
public final class InputGamepadButton implements IAction {
    private final int button;

    public InputGamepadButton(int button) {
        this.button = button;
    }

    public int button() { return button; }

    @Override
    public boolean getState(IInputSource inputs) {
        return inputs.gamepadButton(button);
    }

    @Override
    public boolean actionPressed(IInputSource inputs) {
        return inputs.gamepadButtonPressed(button);
    }

    @Override
    public boolean actionReleased(IInputSource inputs) {
        return inputs.gamepadButtonReleased(button);
    }

    @Override
    public String text(IInputNames names) { return names.button(button); }
}
