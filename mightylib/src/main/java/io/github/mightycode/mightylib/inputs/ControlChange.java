package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;

import java.util.ArrayList;
import java.util.List;

/**
 * What a choice of the player did, or would do ({@link Controls#check}): done or why not, and the other actions it
 * concerns. Immutable.
 */
public final class ControlChange {
    enum Kind { CHOOSE, REMOVE, RESET }

    private final Kind kind;
    private final EControlStatus status;
    // Null for every action
    private final ControlMember member;
    // The input chosen or removed, null for a reset
    private final IAction entry;
    private final List<ControlUse> others;
    // By other: the input it had, and the one it was offered (null: none)
    private final List<IAction> former;
    private final List<IAction> offered;

    ControlChange(Kind kind, ControlMember member, IAction entry, EControlStatus status) {
        this(kind, member, entry, status, List.of());
    }

    ControlChange(Kind kind, ControlMember member, IAction entry, EControlStatus status,
                  List<ControlBoard.Exchange> exchanges) {
        this.kind = kind;
        this.member = member;
        this.entry = entry;
        this.status = status;
        List<ControlUse> uses = new ArrayList<>();
        List<IAction> had = new ArrayList<>();
        List<IAction> could = new ArrayList<>();
        for (ControlBoard.Exchange exchange : exchanges) {
            ControlMember other = exchange.holder.member;
            InputGroup group = exchange.holder.group;
            uses.add(new ControlUse(other, group,
                    exchange.received == null ? null : other.entry(group, exchange.received)));
            had.add(other.entry(group, exchange.key));
            could.add(exchange.offered == null ? null : other.entry(group, exchange.offered));
        }
        others = List.copyOf(uses);
        former = had;
        offered = could;
    }

    /** The choice is applied, or can be; false when nothing changes. */
    public boolean isDone() { return status == EControlStatus.DONE; }

    public EControlStatus status() { return status; }

    /**
     * The other actions: those that had the input and gave it or share it when it is done, those that prevent it
     * otherwise. The action itself is there when two of its schemes exchange their inputs. Unmodifiable.
     */
    public List<ControlUse> others() { return others; }

    /**
     * What to tell the player, in English, the inputs named as they know them ("Space was Jump, which now has X").
     * @param inputs those of the window they read it in, for the labels of its keyboard and of its last gamepad
     */
    public String message(IInputManager inputs) {
        return message(InputsAccess.names().of(inputs));
    }

    String message(IInputNames names) {
        if (others.isEmpty())
            return own(names);

        List<String> parts = new ArrayList<>(others.size());
        for (int i = 0; i < others.size(); ++i)
            parts.add(ofOther(i, names));
        return String.join("; ", parts);
    }

    private String own(IInputNames names) {
        String name = member == null ? "Every action" : member.name;
        String input = entry == null ? "" : text(entry, names);
        switch (status) {
            case DONE:
                if (kind == Kind.RESET)
                    return name + " has its default inputs again";
                return name + (kind == Kind.CHOOSE ? " now has " : " no longer has ") + input;
            case UNCHANGED:
                return name + " already has " + (kind == Kind.RESET ? "its default inputs" : input);
            case FORBIDDEN:
                return input + " can't be chosen for " + name;
            case ONLY_INPUT:
                return input + " is the only input of " + name;
            default:
                // The other refusals come from another action
                return name + " can't have " + input;
        }
    }

    private String ofOther(int index, IInputNames names) {
        ControlUse other = others.get(index);
        String input = text(former.get(index), names);
        // Two schemes of one action have the same name
        String name = other.member() == member ? other.name() + " (" + other.group().label() + ")" : other.name();
        switch (status) {
            case DONE:
                if (other.entry() == null)
                    return input + " was " + name + ", which no longer has it";
                if (ControlMember.Key(other.entry()).equals(ControlMember.Key(former.get(index))))
                    return input + " is also " + name;
                return input + " was " + name + ", which now has " + text(other.entry(), names);
            case FIXED:
                return input + " is always " + name;
            case ONLY_INPUT:
                return input + " is the only input of " + name;
            case NO_SWAP:
                return input + " is " + name + ", which can't have " + text(offered.get(index), names);
            default:
                return input + " is already " + name;
        }
    }

    private static String text(IAction entry, IInputNames names) {
        String text = entry.text(names);
        return text.isEmpty() ? Bindings.format(entry) : text;
    }

    @Override
    public String toString() { return status + (others.isEmpty() ? "" : " " + others); }
}
