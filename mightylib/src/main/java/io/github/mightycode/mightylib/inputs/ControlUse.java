package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.IAction;

/** An action, or an axis, that a choice of the player concerns, in one group of its inputs. Immutable. */
public final class ControlUse {
    private final ControlMember member;
    private final InputGroup group;
    private final IAction entry;

    ControlUse(ControlMember member, InputGroup group, IAction entry) {
        this.member = member;
        this.group = group;
        this.entry = entry;
    }

    /** Null for an axis. */
    public InputAction action() { return member.action; }

    /** Null for an action. */
    public InputAxis axis() { return member.axis; }

    /** The label the player reads, or the words of its identifier for what they cannot change. */
    public String name() { return member.name; }

    public InputGroup group() { return group; }

    /**
     * The input it has in that place now: the one it received, the same one when it shares it or did not give it; null
     * when it lost it.
     */
    public IAction entry() { return entry; }

    ControlMember member() { return member; }

    @Override
    public String toString() { return member + " in " + group; }
}
