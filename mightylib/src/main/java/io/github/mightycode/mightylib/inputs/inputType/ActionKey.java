package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.IInputSource;
import io.github.mightycode.mightylib.inputs.InputAction;

import java.util.Objects;

// An action read by its key, for the reader of the binding: its binding in that window
final class ActionKey implements IAction {
    private final InputAction action;

    ActionKey(InputAction action) {
        this.action = Objects.requireNonNull(action, "action");
    }

    @Override
    public boolean getState(IInputSource inputs) {
        return inputs.actions().getState(action);
    }

    @Override
    public float getValue(IInputSource inputs) {
        return inputs.actions().getValue(action);
    }

    @Override
    public boolean actionPressed(IInputSource inputs) {
        return inputs.actions().inputPressed(action);
    }

    @Override
    public boolean actionReleased(IInputSource inputs) {
        return inputs.actions().inputReleased(action);
    }

    @Override
    public String toString() {
        return action.toString();
    }
}
