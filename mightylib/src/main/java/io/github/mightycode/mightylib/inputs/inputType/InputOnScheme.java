package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.IInputNames;
import io.github.mightycode.mightylib.inputs.IInputSource;
import io.github.mightycode.mightylib.inputs.InputScheme;

import java.util.Objects;

/**
 * An input whose keys and mouse belong to a scheme: a player reads them when they have that scheme, whoever has the
 * others. Without player they are always read. The gamepads in it are not concerned: they stay those of the reader.
 */
public final class InputOnScheme implements IAction {
    private final InputScheme scheme;
    private final IAction input;

    /** @param scheme declared by a plugin (registry.inputs().scheme), else the first reading throws */
    public InputOnScheme(InputScheme scheme, IAction input) {
        this.scheme = Objects.requireNonNull(scheme, "scheme");
        this.input = Objects.requireNonNull(input, "input");
    }

    public InputScheme scheme() { return scheme; }
    public IAction input() { return input; }

    @Override
    public boolean getState(IInputSource inputs) {
        return input.getState(inputs.in(scheme));
    }

    @Override
    public boolean getOldState(IInputSource inputs) {
        return input.getOldState(inputs.in(scheme));
    }

    @Override
    public float getValue(IInputSource inputs) {
        return input.getValue(inputs.in(scheme));
    }

    @Override
    public boolean actionPressed(IInputSource inputs) {
        return input.actionPressed(inputs.in(scheme));
    }

    @Override
    public boolean actionReleased(IInputSource inputs) {
        return input.actionReleased(inputs.in(scheme));
    }

    @Override
    public String text(IInputNames names) { return input.text(names); }
}
