package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.EGyroAxis;
import io.github.mightycode.mightylib.inputs.IInputSource;

/**
 * The angle the gamepad turned around an axis during the tick (radians, {@code Gamepad.getGyroDelta}) times a scale:
 * aiming or steering with the gyroscope, added to a stick in an {@code AxisSum}. No drift correction nor smoothing.
 * The sensors must be on ({@code GamepadManager.setSensorsEnabled}). Of the gamepad of the player who reads it, or of
 * any gamepad without player (the value farthest from 0).
 */
public final class AxisGamepadGyro extends AxisBinding {
    private final EGyroAxis axis;
    private final float scale;

    /** @param scale what one radian gives (pixels of the cursor, degrees of the camera...) */
    public AxisGamepadGyro(EGyroAxis axis, float scale) {
        if (axis == null)
            throw new IllegalArgumentException("A gyroscope axis is needed");
        if (!Float.isFinite(scale))
            throw new IllegalArgumentException("Scale must be finite : " + scale);
        this.axis = axis;
        this.scale = scale;
    }

    public EGyroAxis axis() { return axis; }
    public float gyroScale() { return scale; }

    @Override
    protected float raw(IInputSource inputs) {
        return inputs.gamepadGyroDelta(axis) * scale;
    }
}
