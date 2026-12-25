package io.github.mightycode.mightylib.inputs;

/**
 * The readings of the actions and axes, in the current tick. The code that only reads (a player controller) takes this
 * type: it does not have to know whose inputs they are. An action or axis that is not declared in the registry is an
 * error (IllegalStateException); declared but not bound in this window, it is never pressed.
 */
public interface IInputs {
    /** Whether the action is held. */
    boolean getState(InputAction action);

    /**
     * Strength of the action, from 0 to 1 : 1 when a key or a button is held (or the action is simulated), progressive
     * for a gamepad axis. For a speed, a movement : value * maxSpeed.
     */
    float getValue(InputAction action);

    /** Whether the action started to be held at this tick. */
    boolean inputPressed(InputAction action);

    /** Whether the action stopped being held at this tick. */
    boolean inputReleased(InputAction action);

    /**
     * Whether the action was pressed at this tick or in the given number of ticks of the game before it (a jump
     * pressed just before landing): 0 is {@link #inputPressed} of this tick. The last press of each bound action is
     * remembered at the start of each tick, simulated or not, unless the action was hidden then (blocked manager,
     * focus), a focus change later in that tick hid that press, or the clock of the presses was paused then (a key of
     * the pause menu), except at a tick a step of the pause moves ({@code Clock.step}). The ticks are those of that
     * clock ({@link IInputManager#setPressClock}): a pause or a freeze keeps the press, a slow motion at 0.5 makes a
     * tick of the game last two.
     * @throws IllegalArgumentException for a negative number of ticks
     */
    boolean pressedWithin(InputAction action, int ticks);

    /**
     * Same as {@link #pressedWithin}, and when true forgets that press, so that it serves once: the next calls answer
     * false until the action is pressed again. {@link #inputPressed} of this tick is not changed.
     * @throws IllegalArgumentException for a negative number of ticks
     */
    boolean consumePressed(InputAction action, int ticks);

    /**
     * How long the action has been held, in real seconds: 0 at the tick it starts and while it is not held. To hold a
     * button to confirm ({@code heldTime(START) >= 0.5f}), or to fill a gauge meanwhile. It runs in a pause, and starts
     * again from 0 when the action was hidden (blocked manager, focus). An action held through a change of scene keeps
     * its time, as does the key that validated a menu: wait for {@link #inputPressed} first where that matters. For the
     * strength of a throw, keep the time of the last tick held: it is 0 again at the tick of the release.
     */
    float heldTime(InputAction action);

    /**
     * Same as getState (Press, Release) or inputPressed/inputReleased (Pressed, Released), chosen by the enum; false
     * for a null action.
     */
    boolean isInput(InputAction action, EInputState state);

    /** Value of the axis for this tick, 0 if not bound. */
    float getAxis(InputAxis axis);
}
