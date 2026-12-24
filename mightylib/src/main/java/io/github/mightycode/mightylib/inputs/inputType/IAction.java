package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.IInputSource;

/**
 * An input an action can be bound to: whether it is held, its strength from 0 to 1, and whether it was just pressed.
 * It reads the devices of who reads the action (all of them, those of a player), given at each call.
 */
public interface IAction {
    boolean getState(IInputSource inputs);

    boolean actionPressed(IInputSource inputs);

    boolean actionReleased(IInputSource inputs);

    // Strength of the action, from 0 to 1 : 1 when held for a key or a button, progressive for a gamepad axis
    default float getValue(IInputSource inputs) {
        return getState(inputs) ? 1 : 0;
    }
}
