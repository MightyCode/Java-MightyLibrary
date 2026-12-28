package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.IInputNames;
import io.github.mightycode.mightylib.inputs.IInputSource;

/**
 * Either of two inputs: on when one of them is, as strong as the strongest of the two.
 */
public final class InputOr implements IAction {
    private final IAction input1;
    private final IAction input2;

    public InputOr(IAction input1, IAction input2){
        this.input1 = input1;
        this.input2 = input2;
    }

    public IAction first() { return input1; }
    public IAction second() { return input2; }

    @Override
    public boolean getState(IInputSource inputs) {
        return input1.getState(inputs) || input2.getState(inputs);
    }

    @Override
    public boolean getOldState(IInputSource inputs) {
        return input1.getOldState(inputs) || input2.getOldState(inputs);
    }

    // The strongest of the two
    @Override
    public float getValue(IInputSource inputs) {
        return Math.max(input1.getValue(inputs), input2.getValue(inputs));
    }

    // Pressed by one while the other was not held yet: both in the same tick are one press
    @Override
    public boolean actionPressed(IInputSource inputs) {
        return (input1.actionPressed(inputs) && !input2.getOldState(inputs))
                || (input2.actionPressed(inputs) && !input1.getOldState(inputs));
    }

    @Override
    public boolean actionReleased(IInputSource inputs) {
        return (!input1.getState(inputs) && input2.actionReleased(inputs))
                || (!input2.getState(inputs) && input1.actionReleased(inputs));
    }

    @Override
    public String text(IInputNames names) {
        String text = input1.text(names);
        return text.isEmpty() ? input2.text(names) : text;
    }
}
