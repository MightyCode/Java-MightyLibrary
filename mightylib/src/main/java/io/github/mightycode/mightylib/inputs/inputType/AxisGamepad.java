package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.IInputSource;

/**
 * A gamepad axis ({@code Gamepad.AXIS_...}) : sticks from -1 to 1 (y positive downward), triggers from 0 to 1,
 * dead zone applied. Of the gamepad of the player who reads it, or of any gamepad without player (the value farthest
 * from 0).
 */
public final class AxisGamepad extends AxisBinding {
    private final int axis;

    public AxisGamepad(int axis) {
        this.axis = axis;
    }

    public int axis() { return axis; }

    @Override
    protected float raw(IInputSource inputs) {
        return inputs.gamepadAxis(axis);
    }
}
