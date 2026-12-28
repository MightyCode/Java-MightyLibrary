package io.github.mightycode.mightylib.inputs.internal;

import io.github.mightycode.mightylib.inputs.ActionSet;
import io.github.mightycode.mightylib.inputs.EConflictRule;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.registry.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the plugins say of the inputs a player may choose, apart from the bindings, which a later plugin can replace.
 * Filled during the registration (InputsSection, which checks its keys), then only read.
 */
public final class ControlRules {
    // By identifier of an action or an axis
    private final Map<Identifier, Set<ActionSet>> sets = new HashMap<>();
    // The actions open to the player, in the order they were first opened
    private final Set<InputAction> remappable = new LinkedHashSet<>();
    // Null: the one of the engine
    private EConflictRule everyRule;
    private final Map<InputAction, EConflictRule> rules = new HashMap<>();
    // By key (ControlInputs)
    private final Set<String> forbidden = new HashSet<>();
    private final Map<InputAction, Set<String>> forbiddenOf = new HashMap<>();
    // As the plugins gave them: checked against the defaults once every plugin is done
    private final Map<InputAction, List<IAction>> imposed = new LinkedHashMap<>();

    private int slots = 2;

    public int slots() { return slots; }

    public void setSlots(int slots) { this.slots = slots; }

    public void addToSet(Identifier actionOrAxis, ActionSet set) {
        sets.computeIfAbsent(actionOrAxis, key -> new LinkedHashSet<>()).add(set);
    }

    public Set<ActionSet> sets(Identifier actionOrAxis) { return sets.getOrDefault(actionOrAxis, Set.of()); }

    // True the first time
    public boolean open(InputAction action) { return remappable.add(action); }

    public boolean isRemappable(InputAction action) { return remappable.contains(action); }

    public Set<InputAction> remappable() { return remappable; }

    // Returns the previous one, null for none
    public EConflictRule setRule(EConflictRule rule) {
        EConflictRule previous = everyRule;
        everyRule = rule;
        return previous;
    }

    public EConflictRule setRule(InputAction action, EConflictRule rule) { return rules.put(action, rule); }

    // Of an action open to the player
    public EConflictRule rule(InputAction action) {
        return rules.getOrDefault(action, everyRule == null ? EConflictRule.SWAP : everyRule);
    }

    // What cannot be changed is shared only when a plugin says so of its action
    public boolean isSharedByName(InputAction action) { return rules.get(action) == EConflictRule.SHARE; }

    public void forbid(String key) { forbidden.add(key); }

    public void forbid(InputAction action, String key) {
        forbiddenOf.computeIfAbsent(action, each -> new HashSet<>()).add(key);
    }

    public void allow(String key) { forbidden.remove(key); }

    // A combination that has a forbidden input is forbidden too
    public boolean isForbidden(InputAction action, IAction entry) {
        Set<String> ofAction = forbiddenOf.getOrDefault(action, Set.of());
        List<String> keys = ControlInputs.Parts(entry);
        keys.add(ControlInputs.Key(entry));
        for (String key : keys) {
            if (forbidden.contains(key) || ofAction.contains(key))
                return true;
        }
        return false;
    }

    public void impose(InputAction action, IAction entry) {
        imposed.computeIfAbsent(action, each -> new ArrayList<>()).add(entry);
    }

    public Map<InputAction, List<IAction>> imposed() { return imposed; }
}
