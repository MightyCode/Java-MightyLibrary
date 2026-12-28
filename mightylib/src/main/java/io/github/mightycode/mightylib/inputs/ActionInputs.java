package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis;
import io.github.mightycode.mightylib.inputs.internal.ControlInputs;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The inputs a player chose for an action, by group: the value of its option ({@link ControlType}). Only the groups they
 * changed are in it, the others follow the defaults of the game; a group in it without any input has none. The inputs the
 * game imposes are not in it, nor is the threshold of an axis, which stays that of the action. Immutable; equal to
 * another one with the same inputs.
 */
public final class ActionInputs {
    /** Nothing changed: the defaults of the game everywhere. */
    public static final ActionInputs NONE = new ActionInputs(Map.of());

    // Unmodifiable lists
    private final Map<InputGroup, List<IAction>> groups;
    // The text of each entry: what is compared
    private final Map<InputGroup, List<String>> keys = new LinkedHashMap<>();

    private ActionInputs(Map<InputGroup, List<IAction>> groups) {
        this.groups = groups;
        groups.forEach((group, entries) -> keys.put(group, ControlInputs.Keys(entries)));
    }

    /**
     * This value with the inputs of a group, in their order; one given twice is kept once.
     * @throws IllegalArgumentException for an entry the group does not accept ({@link InputGroup#accepts})
     */
    public ActionInputs with(InputGroup group, List<IAction> entries) {
        Map<String, IAction> listed = new LinkedHashMap<>();
        for (IAction entry : entries) {
            IAction own = group.entry(entry);
            if (own == null)
                throw new IllegalArgumentException("An input is not one of the group " + group);
            listed.putIfAbsent(ControlInputs.Key(own),
                    ControlInputs.WithThreshold(own, InputGamepadAxis.DEFAULT_THRESHOLD));
        }
        Map<InputGroup, List<IAction>> changed = new LinkedHashMap<>(groups);
        changed.put(group, List.copyOf(listed.values()));
        return new ActionInputs(changed);
    }

    /** This value with a group that follows the defaults of the game again. */
    public ActionInputs without(InputGroup group) {
        if (!groups.containsKey(group))
            return this;
        Map<InputGroup, List<IAction>> changed = new LinkedHashMap<>(groups);
        changed.remove(group);
        return changed.isEmpty() ? NONE : new ActionInputs(changed);
    }

    /** Nothing is changed. */
    public boolean isEmpty() { return groups.isEmpty(); }

    /** The groups changed; unmodifiable. */
    public Set<InputGroup> groups() { return Set.copyOf(groups.keySet()); }

    public boolean isChanged(InputGroup group) { return groups.containsKey(group); }

    /** The inputs chosen in a group; empty for a group without any, changed or not. Unmodifiable. */
    public List<IAction> entries(InputGroup group) { return groups.getOrDefault(group, List.of()); }

    @Override
    public boolean equals(Object other) {
        return other instanceof ActionInputs && keys.equals(((ActionInputs) other).keys);
    }

    @Override
    public int hashCode() { return keys.hashCode(); }

    @Override
    public String toString() {
        List<String> texts = new ArrayList<>(keys.size());
        keys.forEach((group, entries) -> texts.add(group + " " + entries));
        return texts.isEmpty() ? "defaults" : String.join(", ", texts);
    }
}
