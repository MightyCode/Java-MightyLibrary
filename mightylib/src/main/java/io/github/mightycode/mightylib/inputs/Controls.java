package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionBindings;
import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.OptionDraft;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The inputs the player chooses for the actions the plugins open to them (Engine.controls, {@code
 * registry.inputs().remappable}): read, changed, given back to their defaults, in every window at once, and kept for the
 * next runs. A choice that takes the input of another action follows the rule of that one ({@link EConflictRule}); an
 * action keeps at least one input in each group where the game gives it one. It works without window. Main thread.
 *
 * <p>The inputs are listed by group, the schemes of the keyboard and the gamepads ({@link InputGroup}), together or by
 * player:
 * <pre>{@code
 * ControlChange change = controls.choose(JUMP, InputGroup.GAMEPADS, 0, button(Gamepad.BUTTON_WEST));
 * help.setText(change.message(inputs));
 * }</pre>
 */
public final class Controls {
    static {
        InputsAccess.setControls(new InputsAccess.IControlsAccess() {
            @Override
            public Controls create(InputRegistry registry, EngineOptions options) {
                Controls controls = new Controls(registry, options);
                controls.settle();
                return controls;
            }

            @Override
            public void setWindows(Controls controls, Consumer<Collection<InputAction>> windows) {
                controls.windows = windows;
            }

            @Override
            public void apply(Controls controls) { controls.apply(); }
        });
    }

    // The inputs of an action for a value of its option
    private static final class Current {
        private final ActionInputs value;
        // By group, in the order of ControlMember.groups
        private final Map<InputGroup, List<IAction>> entries = new HashMap<>();
        private final Set<InputGroup> changed = new HashSet<>();
        private final ActionBindings bindings;

        private Current(ControlMember member, ActionInputs value) {
            this.value = value;
            ActionBindings result = member.defaults;
            for (InputGroup group : member.groups) {
                List<String> keys = Keys(member, group, value);
                List<IAction> own = member.entries(group, keys);
                entries.put(group, own);
                // The order of the game as long as nothing changed; then the choice of the player comes first
                if (!keys.equals(member.changeable(group))) {
                    changed.add(group);
                    List<IAction> all = new ArrayList<>(own);
                    all.addAll(member.imposed(group));
                    result = result.with(group, all);
                }
            }
            bindings = result;
        }
    }

    // One that was imposed since it was chosen is not twice there
    private static List<String> Keys(ControlMember member, InputGroup group, ActionInputs value) {
        if (!value.isChanged(group))
            return member.changeable(group);
        List<String> keys = new ArrayList<>();
        for (IAction entry : value.entries(group))
            keys.add(ControlMember.Key(entry));
        keys.removeAll(member.fixed(group));
        return keys;
    }

    private final InputRegistry registry;
    private final EngineOptions options;
    // Every action and axis, in the order of their declaration
    private final List<ControlMember> members = new ArrayList<>();
    private final Map<InputAction, ControlMember> ofActions = new HashMap<>();
    // The ones of the player, in the order they were opened
    private final List<InputAction> actions;
    private final Map<InputAction, Option<ActionInputs>> actionOptions = new HashMap<>();
    // Made again when the value of the option is another one
    private final Map<InputAction, Current> currents = new HashMap<>();
    // Those of the version of the options
    private List<ControlConflict> conflicts;
    private int conflictsVersion;
    // Each window binds these actions again
    private Consumer<Collection<InputAction>> windows = actions -> {};
    // The version of the options the windows have
    private int appliedVersion = -1;

    Controls(InputRegistry registry, EngineOptions options) {
        this.registry = registry;
        this.options = options;
        actions = List.copyOf(registry.rules().remappable());
        for (InputAction action : actions)
            actionOptions.put(action, options.registered(ControlType.option(action)));
        for (InputAction action : registry.declaredActions()) {
            Option<ActionInputs> option = actionOptions.get(action);
            ControlMember member = new ControlMember(registry, action, option == null ? null : option.label());
            members.add(member);
            ofActions.put(action, member);
        }
        for (InputAxis axis : registry.declaredAxes())
            members.add(new ControlMember(registry, axis));
    }

    // ---- The actions and their inputs ----

    /** The actions the player can change, in the order the plugins opened them; unmodifiable. */
    public List<InputAction> actions() { return actions; }

    /** @throws IllegalStateException if the action is not declared */
    public boolean isRemappable(InputAction action) { return member(action).remappable; }

    /**
     * The name the player reads; the words of its identifier for an action they cannot change.
     * @throws IllegalStateException if the action is not declared
     */
    public String label(InputAction action) { return member(action).name; }

    /**
     * The page of options of the action.
     * @throws IllegalArgumentException if the player cannot change the action
     */
    public String page(InputAction action) { return option(action).page(); }

    /**
     * The option that keeps the inputs of the action. A value set in it without {@link #choose} follows no rule: what it
     * breaks is in {@link #conflicts}.
     * @throws IllegalArgumentException if the player cannot change the action
     */
    public Option<ActionInputs> option(InputAction action) { return actionOptions.get(remappable(action).action); }

    /**
     * Where the player gives inputs to the action: the schemes of its defaults ({@link InputScheme#KEYBOARD_MOUSE} when it
     * has none), then the gamepads, or that of each player with a group of their own, with or without a default there.
     * With the labels the plugins gave; unmodifiable.
     * @throws IllegalStateException if the action is not declared
     */
    public List<InputGroup> groups(InputAction action) { return member(action).groups; }

    /**
     * The inputs of the action the player can change in a group, in their order: the index of {@link #choose}. Empty for
     * an action they cannot change. Unmodifiable.
     * @throws IllegalArgumentException if it is not a group of the action ({@link #groups})
     * @throws IllegalStateException    if the action is not declared
     */
    public List<IAction> entries(InputAction action, InputGroup group) {
        ControlMember member = checked(action, group);
        return member.remappable ? current(member).entries.get(group) : List.of();
    }

    /**
     * The inputs of the action that never change in a group: those the game imposes, all of them for an action the player
     * cannot change. Unmodifiable.
     * @throws IllegalArgumentException if it is not a group of the action ({@link #groups})
     * @throws IllegalStateException    if the action is not declared
     */
    public List<IAction> imposed(InputAction action, InputGroup group) {
        ControlMember member = checked(action, group);
        return member.imposed(group);
    }

    /**
     * How many inputs of an action a screen shows for each group, for the ones to add too ({@code
     * registry.inputs().slots}): two by default, more when an action has more. No limit for {@link #choose}.
     */
    public int slots() { return registry.rules().slots(); }

    /** The action has the inputs of the game in every group. */
    public boolean isDefault(InputAction action) {
        for (InputGroup group : groups(action)) {
            if (!isDefault(action, group))
                return false;
        }
        return true;
    }

    /**
     * The action has the inputs of the game in this group.
     * @throws IllegalArgumentException if it is not a group of the action ({@link #groups})
     */
    public boolean isDefault(InputAction action, InputGroup group) {
        ControlMember member = checked(action, group);
        return !member.remappable || !current(member).changed.contains(group);
    }

    private ControlMember member(InputAction action) {
        // The error of an action that is not declared
        registry.index(action);
        return ofActions.get(action);
    }

    private ControlMember remappable(InputAction action) {
        ControlMember member = member(action);
        if (!member.remappable)
            throw new IllegalArgumentException("The action " + action + " is not open to the player: a plugin does it "
                    + "(registry.inputs().remappable)");
        return member;
    }

    private ControlMember checked(InputAction action, InputGroup group) {
        ControlMember member = member(action);
        if (!member.groups.contains(Objects.requireNonNull(group, "group")))
            throw new IllegalArgumentException("The action " + action + " has no input in " + group + ", only in "
                    + member.groups);
        return member;
    }

    private Current current(ControlMember member) {
        ActionInputs value = options.get(actionOptions.get(member.action));
        Current current = currents.get(member.action);
        if (current == null || current.value != value) {
            current = new Current(member, value);
            currents.put(member.action, current);
        }
        return current;
    }

    // What the action is bound to now, in the windows: NONE for nothing
    ActionBindings bindings(InputAction action) {
        ControlMember member = member(action);
        return member.remappable ? current(member).bindings : member.defaults;
    }

    // ---- The choices of the player ----

    /**
     * Gives an input to the action, in place of another one or after them. An input the action has already elsewhere is
     * exchanged between the two places.
     * @param index the one to replace in {@link #entries}, or their number to add one
     * @param entry one key, button or axis, or several held together; the threshold of an axis is that of the action
     * @throws IllegalArgumentException  if the player cannot change the action, if it is not a group of the action, or if
     *                                   the entry is not of this group ({@link InputGroup#accepts})
     * @throws IndexOutOfBoundsException for another index
     */
    public ControlChange choose(InputAction action, InputGroup group, int index, IAction entry) {
        return change(action, group, index, entry, true);
    }

    /**
     * What {@link #choose} would do, without doing it: to ask the player before an exchange.
     * @throws IllegalArgumentException  as {@link #choose}
     * @throws IndexOutOfBoundsException as {@link #choose}
     */
    public ControlChange check(InputAction action, InputGroup group, int index, IAction entry) {
        return change(action, group, index, entry, false);
    }

    private ControlChange change(InputAction action, InputGroup group, int index, IAction entry, boolean apply) {
        ControlMember member = remappable(action);
        checked(action, group);
        IAction listed = group.entry(entry);
        if (listed == null)
            throw new IllegalArgumentException("The input given to " + action + " is not one of " + group);

        ControlBoard board = board();
        List<String> keys = new ArrayList<>(board.keys(member, group));
        if (index < 0 || index > keys.size())
            throw new IndexOutOfBoundsException("The action " + action + " has " + keys.size() + " inputs in " + group
                    + ", no place " + index);

        String key = ControlMember.Key(listed);
        IAction own = member.entry(group, key);
        int place = keys.indexOf(key);
        boolean isAdded = index == keys.size();
        if (member.fixed(group).contains(key) || place == index || (isAdded && place >= 0))
            return new ControlChange(ControlChange.Kind.CHOOSE, member, own, EControlStatus.UNCHANGED);

        if (isAdded) {
            keys.add(key);
        } else {
            if (place >= 0)
                keys.set(place, keys.get(index));
            keys.set(index, key);
        }
        return move(board, member, Map.of(group, keys), ControlChange.Kind.CHOOSE, own, apply);
    }

    /**
     * Takes an input from the action: refused for the last one of a group where the game gives it one.
     * @param index its place in {@link #entries}
     * @throws IllegalArgumentException  if the player cannot change the action, or if it is not a group of the action
     * @throws IndexOutOfBoundsException for an index without input
     */
    public ControlChange remove(InputAction action, InputGroup group, int index) {
        ControlMember member = remappable(action);
        checked(action, group);
        ControlBoard board = board();
        List<String> keys = new ArrayList<>(board.keys(member, group));
        IAction removed = member.entry(group, keys.remove(Objects.checkIndex(index, keys.size())));
        return move(board, member, Map.of(group, keys), ControlChange.Kind.REMOVE, removed, true);
    }

    /**
     * Gives the action the inputs of the game back in every group, with the same rules as a choice: another action that
     * has one of them gets the one left in its place, or keeps it and nothing changes.
     * @throws IllegalArgumentException if the player cannot change the action
     */
    public ControlChange reset(InputAction action) {
        return reset(remappable(action), groups(action));
    }

    /**
     * {@link #reset(InputAction)} in one group.
     * @throws IllegalArgumentException if the player cannot change the action, or if it is not a group of the action
     */
    public ControlChange reset(InputAction action, InputGroup group) {
        remappable(action);
        return reset(checked(action, group), List.of(group));
    }

    private ControlChange reset(ControlMember member, List<InputGroup> groups) {
        ControlBoard board = board();
        Map<InputGroup, List<String>> targets = new LinkedHashMap<>();
        for (InputGroup group : groups) {
            if (board.isChanged(member, group))
                targets.put(group, member.changeable(group));
        }
        if (targets.isEmpty())
            return new ControlChange(ControlChange.Kind.RESET, member, null, EControlStatus.UNCHANGED);
        return move(board, member, targets, ControlChange.Kind.RESET, null, true);
    }

    /**
     * Gives several actions the inputs of the game back at once, those of a page: they let go what they have of each
     * other whatever their rules, the actions apart follow theirs as in {@link #reset(InputAction)}. An action that can't
     * have its defaults back keeps what it has, all of it or the groups concerned; the ones that prevent it are then in
     * {@link ControlChange#others}, after those that exchanged an input.
     * @return done when one of them changed at least
     * @throws IllegalArgumentException if the player cannot change one of them
     */
    public ControlChange reset(Collection<InputAction> actions) {
        Set<ControlMember> asked = new LinkedHashSet<>();
        for (InputAction action : actions)
            asked.add(remappable(action));
        ControlBoard.Outcome outcome = board().reset(asked);
        if (outcome.status == EControlStatus.DONE)
            write(outcome.board);
        return new ControlChange(asked.size() == this.actions.size(), outcome.status, outcome.others);
    }

    /** Gives every action the inputs of the game back at once: no rule applies. */
    public ControlChange resetAll() {
        boolean isChanged = false;
        for (InputAction action : actions)
            isChanged |= !isDefault(action);
        // Also those already at their defaults: what the file holds for them is forgotten
        options.reset(actionOptions.values());
        return new ControlChange(true, isChanged ? EControlStatus.DONE : EControlStatus.UNCHANGED, List.of());
    }

    private ControlChange move(ControlBoard board, ControlMember member, Map<InputGroup, List<String>> targets,
                               ControlChange.Kind kind, IAction entry, boolean apply) {
        ControlBoard.Outcome outcome = board.move(member, targets);
        if (apply && outcome.status == EControlStatus.DONE)
            write(outcome.board);
        return new ControlChange(kind, member, entry, outcome.status, outcome.others);
    }

    // The inputs of now
    private ControlBoard board() {
        ControlBoard board = new ControlBoard(members);
        for (InputAction action : actions) {
            ControlMember member = ofActions.get(action);
            ActionInputs value = options.get(actionOptions.get(action));
            for (InputGroup group : member.groups)
                board.set(member, group, Keys(member, group, value));
        }
        return board;
    }

    // Every value before the first effect: the windows see an exchange as one change
    private void write(ControlBoard board) {
        OptionDraft draft = options.draft();
        for (InputAction action : actions) {
            ControlMember member = ofActions.get(action);
            Option<ActionInputs> option = actionOptions.get(action);
            ActionInputs value = options.get(option);
            ActionInputs next = value;
            // Those of a scheme no longer there stay in the value
            for (InputGroup group : member.groups) {
                List<String> keys = board.keys(member, group);
                if (!board.isChanged(member, group))
                    next = next.without(group);
                else if (!keys.equals(ControlMember.Keys(next.entries(group))) || !next.isChanged(group))
                    next = next.with(group, Parsed(keys));
            }
            if (!next.equals(value))
                draft.set(option, next);
        }
        draft.apply();
    }

    private static List<IAction> Parsed(List<String> keys) {
        List<IAction> entries = new ArrayList<>(keys.size());
        for (String key : keys)
            entries.add(Bindings.parse(key));
        return entries;
    }

    /**
     * The inputs that several actions have at the same time though none of them shares it: a value changed without rule (an
     * option set by the code, a file changed by hand), or an update of the game that left no input to exchange. Empty
     * otherwise; unmodifiable.
     */
    public List<ControlConflict> conflicts() {
        if (conflicts != null && conflictsVersion == options.version())
            return conflicts;

        ControlBoard board = board();
        List<ControlConflict> found = new ArrayList<>();
        for (String key : board.changedKeys()) {
            // The gamepads of two players are two conflicts
            Map<Integer, List<ControlUse>> uses = new LinkedHashMap<>();
            for (ControlBoard.Holder holder : board.conflicting(key)) {
                int player = registry.gamepadGroups().contains(holder.group) ? holder.group.player()
                        : InputPlayers.NO_PLAYER;
                uses.computeIfAbsent(player, each -> new ArrayList<>())
                        .add(new ControlUse(holder.member, holder.group, holder.member.entry(holder.group, key)));
            }
            for (List<ControlUse> each : uses.values())
                found.add(new ControlConflict(Bindings.parse(key), each));
        }
        conflictsVersion = options.version();
        conflicts = List.copyOf(found);
        return conflicts;
    }

    // By the effect of each option that changes: the first one tells the windows all of them. A window only changes the
    // actions whose inputs did
    private void apply() {
        if (appliedVersion == options.version())
            return;
        appliedVersion = options.version();
        windows.accept(actions);
    }

    // Before the windows: what the last run kept, against the game of now
    void settle() {
        ControlBoard board = board();
        ControlStart.Settle(board, members);
        write(board);
        for (ControlConflict conflict : conflicts())
            Logger.Warn(Logger.CATEGORY_CONFIG, "Several actions have the same input, chosen by the player: " + conflict);
    }
}
