package io.github.mightycode.mightylib.inputs;

/**
 * The actions and axes of a window for one player ({@link IInputManager#player}): the bindings read the keyboard and
 * the mouse for the schemes the player has, and the gamepad of the player ({@link InputPlayers}). A device taken from
 * the player while an action is held (given to someone else, unplugged) gives no release. Main thread of the engine.
 */
public interface IPlayerInputs extends IInputs {
    /** The number of the player, from 0. */
    int player();

    /** Presses the action for this player during a number of ticks (or Simulation.UNTIL_RELEASE) from the next tick. */
    void simulatePress(InputAction action, int ticks);

    /** Releases the simulated action of this player from the next tick. */
    void simulateRelease(InputAction action);

    /** Whether a simulation holds the action for this player. */
    boolean isSimulated(InputAction action);

    /**
     * Sets the axis of this player to a value, which replaces the real one, during a number of ticks (or
     * Simulation.UNTIL_RELEASE) from the next tick.
     * @throws IllegalArgumentException if the axis is not bound in this window
     */
    void simulateAxis(InputAxis axis, float value, int ticks);

    /** Gives the axis of this player back to the devices from the next tick. */
    void simulateAxisRelease(InputAxis axis);
}
