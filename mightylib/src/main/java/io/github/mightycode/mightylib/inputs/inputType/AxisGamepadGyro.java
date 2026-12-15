package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.EGyroAxis;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.inputs.IInputManager;

/**
 * The angle the gamepad turned around an axis during the tick (radians, {@code Gamepad.getGyroDelta}) times a scale:
 * aiming or steering with the gyroscope, added to a stick in an {@code AxisSum}. No drift correction nor smoothing.
 * The sensors must be on ({@code GamepadManager.setSensorsEnabled}). Of a player, or of any gamepad (the value
 * farthest from 0).
 */
public final class AxisGamepadGyro extends AxisBinding {
    private final EGyroAxis axis;
    private final float scale;
    private final int player;

    /** @param scale what one radian gives (pixels of the cursor, degrees of the camera...) */
    public AxisGamepadGyro(EGyroAxis axis, float scale) {
        this(axis, scale, GamepadManager.ANY_PLAYER);
    }

    public AxisGamepadGyro(EGyroAxis axis, float scale, int player) {
        if (axis == null)
            throw new IllegalArgumentException("A gyroscope axis is needed");
        if (!Float.isFinite(scale))
            throw new IllegalArgumentException("Scale must be finite : " + scale);
        this.axis = axis;
        this.scale = scale;
        this.player = player;
    }

    public EGyroAxis axis() { return axis; }
    public float gyroScale() { return scale; }
    public int player() { return player; }

    @Override
    protected float raw(IInputManager inputManager) {
        // No gamepad without window
        GamepadManager gamepads = inputManager.getGamepadManager();
        return gamepads == null ? 0 : gamepads.getGyroDelta(axis, player) * scale;
    }
}
