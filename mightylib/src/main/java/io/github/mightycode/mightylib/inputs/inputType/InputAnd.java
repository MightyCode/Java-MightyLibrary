package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.IInputNames;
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

    public IAction first() { return input1; }
    public IAction second() { return input2; }

    @Override
    public boolean getState(IInputSource inputs) {
        return input1.getState(inputs) && input2.getState(inputs);
    }

    @Override
    public boolean getOldState(IInputSource inputs) {
        return input1.getOldState(inputs) && input2.getOldState(inputs);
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

    // Released by one while the other was held until then: both in the same tick are one release
    @Override
    public boolean actionReleased(IInputSource inputs) {
        return (input1.actionReleased(inputs) && input2.getOldState(inputs))
                || (input2.actionReleased(inputs) && input1.getOldState(inputs));
    }

    @Override
    public String text(IInputNames names) {
        String text1 = input1.text(names);
        String text2 = input2.text(names);
        return text1.isEmpty() || text2.isEmpty() ? "" : text1 + " + " + text2;
    }
}
