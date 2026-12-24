package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.IInputSource;

/**
 * A signed value read at each tick, not bounded : a direction (-1 to 1), a mouse movement in pixels,
 * a rotation in degrees for this tick... Its meaning is given by the bindings that make it (AxisBinding).
 * It reads the devices of who reads the axis (all of them, those of a player), given at each call.
 */
public interface IAxis {
    float getAxis(IInputSource inputs);
}
