package io.github.mightycode.mightylib.inputs;

/**
 * An axis of rotation of a gamepad held in front of the player, in the frame of SDL: x to the right, y up, z toward
 * the player. A positive angle turns counterclockwise around its axis (right-hand rule).
 */
public enum EGyroAxis {
    /** Around x: the front of the pad goes up or down (x of the gyroscope). */
    PITCH,
    /** Around y: the pad turns left or right, flat (y of the gyroscope). */
    YAW,
    /** Around z: the pad tilts to a side like a steering wheel (z of the gyroscope). */
    ROLL
}
