package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionBindings;
import io.github.mightycode.mightylib.inputs.inputType.AxisButtons;
import io.github.mightycode.mightylib.inputs.inputType.AxisGamepad;
import io.github.mightycode.mightylib.inputs.inputType.AxisOnScheme;
import io.github.mightycode.mightylib.inputs.inputType.AxisSum;
import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.inputType.IAxis;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis;
import io.github.mightycode.mightylib.inputs.internal.ControlInputs;
import io.github.mightycode.mightylib.inputs.internal.ControlRules;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/*
 * An action or an axis as the rules of the controls see it: what the plugins declared, which does not change. Its inputs
 * are compared by their key (ControlInputs), by group; those the player may change are apart from the fixed ones (the
 * imposed ones, all those of an action they cannot change, those of an axis).
 */
final class ControlMember {
    // One of them is null
    final InputAction action;
    final InputAxis axis;
    final String name;
    final boolean remappable;
    // Those of an axis are NONE: it only takes its inputs
    final ActionBindings defaults;
    // Its schemes, or that of the engine, then the gamepads (InputRegistry.gamepadGroups)
    final List<InputGroup> groups;
    final Map<InputGroup, List<String>> changeable = new LinkedHashMap<>();
    final Map<InputGroup, List<String>> fixed = new LinkedHashMap<>();
    // The entries of the default binding by key, with their threshold
    private final Map<InputGroup, Map<String, IAction>> defaultEntries = new LinkedHashMap<>();
    private final Set<String> defaultKeys = new HashSet<>();
    private final Map<InputGroup, List<IAction>> imposed = new HashMap<>();
    private final float threshold;
    private final Set<ActionSet> sets;
    private final ControlRules rules;
    private final InputRegistry registry;

    // label: null for the words of its identifier
    ControlMember(InputRegistry registry, InputAction action, String label) {
        this.registry = registry;
        this.action = action;
        axis = null;
        rules = registry.rules();
        remappable = rules.isRemappable(action);
        name = label == null ? InputGroup.Words(action.identifier()) : label;
        sets = registry.sets(action);
        defaults = registry.defaults(action);
        List<IAction> onGamepads = new ArrayList<>(defaults.gamepads());
        registry.gamepadGroups().forEach(group -> onGamepads.addAll(defaults.entries(group)));
        threshold = ControlInputs.ThresholdOf(onGamepads);
        groups = groupsOf(defaults);
        for (InputGroup group : listedIn(defaults)) {
            List<String> imposed = imposedKeys(group);
            // The player has no place for those of another player the game did not declare
            boolean isFixed = !remappable || (group.player() != InputPlayers.NO_PLAYER && !groups.contains(group));
            for (IAction entry : defaults.entries(group))
                add(group, entry, isFixed || imposed.contains(Key(entry)));
        }
    }

    // Those imposed on the gamepads are for each player
    private List<String> imposedKeys(InputGroup group) {
        ActionInputs imposed = registry.imposed(action);
        List<String> keys = ControlInputs.Keys(imposed.entries(group));
        if (group.player() != InputPlayers.NO_PLAYER)
            keys.addAll(ControlInputs.Keys(imposed.entries(InputGroup.GAMEPADS)));
        return keys;
    }

    // The groups where these inputs are read: the common ones of the gamepads in the group of each player
    private Set<InputGroup> listedIn(ActionBindings bindings) {
        Set<InputGroup> listed = new LinkedHashSet<>();
        for (InputScheme scheme : bindings.schemes())
            listed.add(InputGroup.of(scheme));
        for (InputGroup group : registry.gamepadGroups()) {
            if (!bindings.entries(group).isEmpty())
                listed.add(group);
        }
        for (InputGroup group : bindings.groups()) {
            if (group.player() != InputPlayers.NO_PLAYER)
                listed.add(group);
        }
        return listed;
    }

    ControlMember(InputRegistry registry, InputAxis axis) {
        this.registry = registry;
        action = null;
        this.axis = axis;
        rules = registry.rules();
        remappable = false;
        name = InputGroup.Words(axis.identifier());
        sets = registry.sets(axis);
        defaults = ActionBindings.NONE;
        threshold = InputGamepadAxis.DEFAULT_THRESHOLD;
        groups = List.of();
        IAxis binding = registry.defaultAxis(axis);
        if (binding != null)
            addAxis(binding, InputScheme.KEYBOARD_MOUSE);
    }

    private List<InputGroup> groupsOf(ActionBindings defaults) {
        List<InputGroup> groups = new ArrayList<>();
        for (InputScheme scheme : defaults.schemes()) {
            // Not declared: reading the action is the error
            if (registry.isDeclared(scheme))
                groups.add(registry.group(scheme));
        }
        if (groups.isEmpty())
            groups.add(registry.group(InputScheme.KEYBOARD_MOUSE));
        groups.addAll(registry.gamepadGroups());
        return List.copyOf(groups);
    }

    // A stick is taken in both directions. The actions an AxisButtons reads by their key are in its others: it follows them
    private void addAxis(IAxis source, InputScheme scheme) {
        if (source instanceof AxisSum) {
            for (IAxis each : ((AxisSum) source).axes())
                addAxis(each, scheme);
        } else if (source instanceof AxisOnScheme) {
            addAxis(((AxisOnScheme) source).axis(), ((AxisOnScheme) source).scheme());
        } else if (source instanceof AxisGamepad) {
            int gamepadAxis = ((AxisGamepad) source).axis();
            for (InputGroup group : registry.gamepadGroups()) {
                add(group, Bindings.stick(gamepadAxis, InputGamepadAxis.POSITIVE), true);
                add(group, Bindings.stick(gamepadAxis, InputGamepadAxis.NEGATIVE), true);
            }
        } else if (source instanceof AxisButtons) {
            for (IAction input : List.of(((AxisButtons) source).negative(), ((AxisButtons) source).positive())) {
                ActionBindings bindings = ActionBindings.Of(Bindings.on(scheme, input));
                for (InputGroup group : listedIn(bindings)) {
                    for (IAction entry : bindings.entries(group))
                        add(group, entry, true);
                }
            }
        }
    }

    private void add(InputGroup group, IAction entry, boolean isFixed) {
        String key = Key(entry);
        // A code no device has takes nothing; a default written twice is one input
        if (key == null || defaultEntries.computeIfAbsent(group, each -> new LinkedHashMap<>())
                .putIfAbsent(key, entry) != null)
            return;
        defaultKeys.add(key);
        InputScheme scheme = group.scheme();
        InputGroup labelled = scheme != null && registry.isDeclared(scheme) ? registry.group(scheme) : group;
        (isFixed ? fixed : changeable).computeIfAbsent(labelled, each -> new ArrayList<>()).add(key);
    }

    static String Key(IAction entry) { return ControlInputs.Key(entry); }

    static List<String> Keys(List<IAction> entries) { return ControlInputs.Keys(entries); }

    List<String> changeable(InputGroup group) { return changeable.getOrDefault(group, List.of()); }

    List<String> fixed(InputGroup group) { return fixed.getOrDefault(group, List.of()); }

    // The entries of the fixed ones, made once
    List<IAction> imposed(InputGroup group) {
        return imposed.computeIfAbsent(group, each -> entries(each, fixed(each)));
    }

    // The game gives it an input there: it keeps one at least
    boolean needsOne(InputGroup group) { return defaultEntries.containsKey(group); }

    boolean isDefault(String key) { return defaultKeys.contains(key); }

    boolean isDefault(InputGroup group, String key) {
        return defaultEntries.getOrDefault(group, Map.of()).containsKey(key);
    }

    // The entry to bind: a default as the game wrote it, another one with the threshold of the action
    IAction entry(InputGroup group, String key) {
        IAction own = defaultEntries.getOrDefault(group, Map.of()).get(key);
        return own != null ? own : ControlInputs.WithThreshold(Bindings.parse(key), threshold);
    }

    List<IAction> entries(InputGroup group, Collection<String> keys) {
        List<IAction> entries = new ArrayList<>(keys.size());
        for (String key : keys)
            entries.add(entry(group, key));
        return List.copyOf(entries);
    }

    EConflictRule rule() { return rules.rule(action); }

    // What the player cannot take from it is shared only when a plugin says so of this action
    boolean shares(boolean isFixed) {
        if (action == null)
            return false;
        return isFixed ? rules.isSharedByName(action) : rule() == EConflictRule.SHARE;
    }

    // For a choice only: a default of the action stays allowed to it
    boolean isForbidden(String key) {
        return !isDefault(key) && rules.isForbidden(action, Bindings.parse(key));
    }

    // Whether the two are used at the same time (ActionSet)
    boolean meets(ControlMember other) {
        if (sets.contains(ActionSet.EVERYWHERE) || other.sets.contains(ActionSet.EVERYWHERE))
            return true;
        for (ActionSet set : sets) {
            if (other.sets.contains(set))
                return true;
        }
        return (sets.isEmpty() && !other.isOfMenusOnly()) || (other.sets.isEmpty() && !isOfMenusOnly());
    }

    private boolean isOfMenusOnly() { return sets.size() == 1 && sets.contains(ActionSet.MENUS); }

    @Override
    public String toString() { return String.valueOf(action != null ? action : axis); }
}
