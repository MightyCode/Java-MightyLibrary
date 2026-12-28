package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.IInputNames;
import io.github.mightycode.mightylib.inputs.IInputSource;
import io.github.mightycode.mightylib.inputs.InputAction;

/**
 * The binding of a registered action to an input, in an IInputManager.
 */
public final class ActionInput implements IAction {
    private final InputAction action;
    private final IAction input;

    public ActionInput(InputAction action, IAction input){
        this.action = action;
        this.input = input;
    }

    public InputAction action() { return action; }
    public IAction actionInput() { return input; }

    @Override
    public boolean getState(IInputSource inputs) {
        return actionInput().getState(inputs);
    }

    @Override
    public boolean getOldState(IInputSource inputs) {
        return actionInput().getOldState(inputs);
    }

    @Override
    public float getValue(IInputSource inputs) {
        return actionInput().getValue(inputs);
    }

    @Override
    public boolean actionPressed(IInputSource inputs) {
        return actionInput().actionPressed(inputs);
    }

    @Override
    public boolean actionReleased(IInputSource inputs) {
        return actionInput().actionReleased(inputs);
    }

    @Override
    public String text(IInputNames names) { return input.text(names); }
}
