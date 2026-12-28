package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.IAction;

import java.util.List;

/**
 * An input that several actions used at the same time have, though none of them shares it ({@link Controls#conflicts}).
 * Immutable.
 */
public final class ControlConflict {
    private final IAction entry;
    private final List<ControlUse> uses;

    ControlConflict(IAction entry, List<ControlUse> uses) {
        this.entry = entry;
        this.uses = List.copyOf(uses);
    }

    public IAction entry() { return entry; }

    /** Two at least, in the order of the registrations; the same action twice when two of its schemes have the input. */
    public List<ControlUse> uses() { return uses; }

    @Override
    public String toString() { return ControlMember.Key(entry) + ": " + uses; }
}
