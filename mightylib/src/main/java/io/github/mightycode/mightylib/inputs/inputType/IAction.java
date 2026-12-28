package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.IInputNames;
import io.github.mightycode.mightylib.inputs.IInputSource;

/**
 * An input an action can be bound to: whether it is held, its strength from 0 to 1, and whether it was just pressed.
 * It reads the devices of who reads the action (all of them, those of a player), given at each call.
 */
public interface IAction {
    boolean getState(IInputSource inputs);

    boolean actionPressed(IInputSource inputs);

    boolean actionReleased(IInputSource inputs);

    /**
     * Whether it was held at the previous tick: what an input made of others needs to tell a press from a hold. Found
     * from the three readings above, to override only when they do not say it.
     */
    default boolean getOldState(IInputSource inputs) {
        return actionReleased(inputs) || (getState(inputs) && !actionPressed(inputs));
    }

    // Strength of the action, from 0 to 1 : 1 when held for a key or a button, progressive for a gamepad axis
    default float getValue(IInputSource inputs) {
        return getState(inputs) ? 1 : 0;
    }

    /**
     * What to show the player for this input ("Left Shift + Tab"), "" when it has no name. An input of a game can tell
     * its own; the devices it reads are still unknown to {@code IInputs.lastDevice}.
     * @param names the keys and the buttons as the player knows them
     */
    default String text(IInputNames names) { return ""; }
}
