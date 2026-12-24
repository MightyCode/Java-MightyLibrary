package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.IInputSource;
import io.github.mightycode.mightylib.inputs.InputScheme;

import java.util.Objects;

/**
 * An axis whose keys and mouse belong to a scheme: a player reads them when they have that scheme, whoever has the
 * others. Without player they are always read. The gamepads in it are not concerned: they stay those of the reader.
 * Nor are the actions an {@link AxisButtons} reads by their key: they keep the schemes of their own bindings.
 */
public final class AxisOnScheme extends AxisBinding {
    private final InputScheme scheme;
    private final IAxis axis;

    /** @param scheme declared by a plugin (registry.inputs().scheme), else the first reading throws */
    public AxisOnScheme(InputScheme scheme, IAxis axis) {
        this.scheme = Objects.requireNonNull(scheme, "scheme");
        this.axis = Objects.requireNonNull(axis, "axis");
    }

    public InputScheme scheme() { return scheme; }
    public IAxis axis() { return axis; }

    @Override
    protected float raw(IInputSource inputs) {
        return axis.getAxis(inputs.in(scheme));
    }
}
