package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.IInputSource;
import io.github.mightycode.mightylib.inputs.InputAction;

/**
 * An axis from two actions (keys, buttons, axes as buttons) : value of the positive one minus value of the
 * negative one, from -1 to 1. Ex : new AxisButtons(key A, key D) for a horizontal move, or
 * new AxisButtons(MOVE_LEFT, MOVE_RIGHT) from two actions, read for the same reader as the axis (their bindings in the
 * window, simulation included).
 */
public final class AxisButtons extends AxisBinding {
    private final IAction negative;
    private final IAction positive;

    public AxisButtons(IAction negative, IAction positive) {
        this.negative = negative;
        this.positive = positive;
    }

    public AxisButtons(InputAction negative, InputAction positive) {
        this(new ActionKey(negative), new ActionKey(positive));
    }

    public IAction negative() { return negative; }
    public IAction positive() { return positive; }

    @Override
    protected float raw(IInputSource inputs) {
        return positive.getValue(inputs) - negative.getValue(inputs);
    }
}
