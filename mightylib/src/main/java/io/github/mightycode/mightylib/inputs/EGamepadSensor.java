package io.github.mightycode.mightylib.inputs;

/**
 * A motion sensor of a gamepad ({@code Gamepad.hasSensor}): off by default, turned on by
 * {@code Gamepad.setSensorsEnabled} or {@code GamepadManager.setSensorsEnabled}. Read through SDL only.
 */
public enum EGamepadSensor {
    /** Gyroscope: rotation speed in radians per second (Switch Pro, Joy-Con, DualShock 4, DualSense...). */
    GYRO,
    /** Accelerometer: acceleration in meters per second squared, gravity included. */
    ACCEL
}
