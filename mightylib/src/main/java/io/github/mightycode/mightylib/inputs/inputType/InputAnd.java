package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.IInputSource;

/**
 * Two inputs held together: on when both are, as strong as the weakest of the two.
 */
public final class InputAnd implements IAction {
    private final IAction input1;
    private final IAction input2;

    public InputAnd(IAction input1, IAction input2){
        this.input1 = input1;
        this.input2 = input2;
    }

    @Override
    public boolean getState(IInputSource inputs) {
        return input1.getState(inputs) && input2.getState(inputs);
    }

    // The weakest of the two : 0 if one of them is not used
    @Override
    public float getValue(IInputSource inputs) {
        return Math.min(input1.getValue(inputs), input2.getValue(inputs));
    }

    @Override
    public boolean actionPressed(IInputSource inputs) {
        return (input1.getState(inputs) && input2.actionPressed(inputs))
                || (input2.getState(inputs) && input1.actionPressed(inputs));
    }

    @Override
    public boolean actionReleased(IInputSource inputs) {
        return (input1.getState(inputs) && input2.actionReleased(inputs))
                || (input2.getState(inputs) && input1.actionReleased(inputs));
    }
}
