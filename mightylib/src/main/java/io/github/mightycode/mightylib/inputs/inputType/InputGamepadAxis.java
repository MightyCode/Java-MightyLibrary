package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.IInputNames;
import io.github.mightycode.mightylib.inputs.IInputSource;

/**
 * A gamepad axis ({@code Gamepad.AXIS_...}) used as a button : held while it is pushed beyond a threshold in a
 * direction (stick up : LEFT_Y with NEGATIVE, y is positive downward ; trigger : POSITIVE).
 * The analog value is read with GamepadManager.getAxis or Gamepad.getAxis. Of the gamepad of the player who reads it,
 * or of any gamepad without player.
 */
public final class InputGamepadAxis implements IAction {
    public static final int POSITIVE = 1;
    public static final int NEGATIVE = -1;
    public static final float DEFAULT_THRESHOLD = 0.5f;

    private final int axis;
    private final int direction;
    private final float threshold;

    public InputGamepadAxis(int axis, int direction) {
        this(axis, direction, DEFAULT_THRESHOLD);
    }

    public InputGamepadAxis(int axis, int direction, float threshold) {
        if (direction != POSITIVE && direction != NEGATIVE)
            throw new IllegalArgumentException("Direction must be POSITIVE or NEGATIVE : " + direction);
        // Not a number is refused too
        if (!(threshold > 0 && threshold <= 1))
            throw new IllegalArgumentException("Threshold must be in ]0, 1] : " + threshold);

        this.axis = axis;
        this.direction = direction;
        this.threshold = threshold;
    }

    public int axis() { return axis; }
    public int direction() { return direction; }
    public float threshold() { return threshold; }

    private boolean beyond(float value) {
        return value * direction >= threshold;
    }

    // Without player, the axis farthest from 0 among the gamepads decides
    @Override
    public boolean getState(IInputSource inputs) {
        return inputs.isGamepadAxisBeyond(axis, direction, threshold);
    }

    // How far the axis is pushed in the direction, from 0 to 1, without threshold (the dead zone already applies)
    @Override
    public float getValue(IInputSource inputs) {
        return Math.max(0, inputs.gamepadAxis(axis) * direction);
    }

    @Override
    public boolean actionPressed(IInputSource inputs) {
        return beyond(inputs.gamepadAxis(axis)) && !beyond(inputs.gamepadOldAxis(axis));
    }

    @Override
    public boolean actionReleased(IInputSource inputs) {
        return !beyond(inputs.gamepadAxis(axis)) && beyond(inputs.gamepadOldAxis(axis));
    }

    @Override
    public String text(IInputNames names) { return names.axis(axis, direction); }
}
