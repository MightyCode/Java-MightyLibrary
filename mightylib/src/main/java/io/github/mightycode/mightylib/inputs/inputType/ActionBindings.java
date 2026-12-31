package io.github.mightycode.mightylib.inputs.inputType;

import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.IInputDevice;
import io.github.mightycode.mightylib.inputs.InputGroup;
import io.github.mightycode.mightylib.inputs.InputPlayers;
import io.github.mightycode.mightylib.inputs.InputScheme;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * What a binding is made of: the inputs that start the action, listed by device in the order of their declaration.
 * An entry is one key, button or axis, or several held together ({@link InputAnd}); any of them is enough. Read from a
 * binding by {@link #Of}, or from an action of a window by {@code IInputManager.bindings}; {@link #with} changes the
 * entries of a group and {@link #binding} gives the binding back. Immutable.
 */
public final class ActionBindings {
    /** Without any entry: an action that is not bound. */
    public static final ActionBindings NONE = new ActionBindings();

    // In the order the schemes appear; unmodifiable lists once built
    private final Map<InputScheme, List<IAction>> schemes = new LinkedHashMap<>();
    private final List<InputScheme> schemeKeys;
    private final List<IAction> gamepads;
    // By player, those who have their own in place of the common ones; an empty list for one without any
    private final Map<Integer, List<IAction>> players;
    private final List<IAction> others;

    // The groups that have an entry, the gamepads last
    private final List<InputGroup> groups;
    // Null without any entry
    private final IAction binding;

    private ActionBindings() {
        schemeKeys = List.of();
        gamepads = List.of();
        players = Map.of();
        others = List.of();
        groups = List.of();
        binding = null;
    }

    private ActionBindings(IAction binding) {
        this.binding = binding;
        // An entry, or several by player
        List<IAction> gamepadInputs = new ArrayList<>();
        List<IAction> otherEntries = new ArrayList<>();
        add(binding, InputScheme.KEYBOARD_MOUSE, gamepadInputs, otherEntries);

        schemes.replaceAll((scheme, entries) -> Collections.unmodifiableList(entries));
        schemeKeys = List.copyOf(schemes.keySet());
        gamepads = entriesOf(InputPlayers.NO_PLAYER, gamepadInputs);
        Set<Integer> withOwn = new TreeSet<>();
        for (IAction input : gamepadInputs) {
            if (input instanceof InputByPlayer)
                withOwn.addAll(((InputByPlayer) input).players().keySet());
        }
        Map<Integer, List<IAction>> ofPlayers = new TreeMap<>();
        for (int player : withOwn)
            ofPlayers.put(player, entriesOf(player, gamepadInputs));
        players = Collections.unmodifiableMap(ofPlayers);
        others = Collections.unmodifiableList(otherEntries);
        groups = groupsOf(schemeKeys, gamepads, players);
    }

    // What the gamepad of this player reads
    private static List<IAction> entriesOf(int player, List<IAction> gamepadInputs) {
        List<IAction> entries = new ArrayList<>();
        for (IAction input : gamepadInputs) {
            if (!(input instanceof InputByPlayer)) {
                entries.add(input);
                continue;
            }
            IAction own = ((InputByPlayer) input).of(player);
            if (own != null)
                entries.addAll(Of(own).gamepads);
        }
        return Collections.unmodifiableList(entries);
    }

    // Of lists already checked, unmodifiable and not empty for the schemes
    private ActionBindings(Map<InputScheme, List<IAction>> schemes, List<IAction> gamepads,
                           Map<Integer, List<IAction>> players, List<IAction> others) {
        this.schemes.putAll(schemes);
        schemeKeys = List.copyOf(schemes.keySet());
        this.gamepads = gamepads;
        this.players = players;
        this.others = others;
        groups = groupsOf(schemeKeys, gamepads, players);
        binding = bindingOf(schemes, gamepads, players, others);
    }

    private static List<InputGroup> groupsOf(List<InputScheme> schemes, List<IAction> gamepads,
                                              Map<Integer, List<IAction>> players) {
        List<InputGroup> groups = new ArrayList<>();
        for (InputScheme scheme : schemes)
            groups.add(InputGroup.of(scheme));
        if (!gamepads.isEmpty())
            groups.add(InputGroup.GAMEPADS);
        players.forEach((player, entries) -> {
            if (!entries.isEmpty())
                groups.add(InputGroup.gamepad(player));
        });
        return List.copyOf(groups);
    }

    // The schemes, the gamepads, then the others, which keep their own scheme
    private static IAction bindingOf(Map<InputScheme, List<IAction>> schemes, List<IAction> gamepads,
                                     Map<Integer, List<IAction>> players, List<IAction> others) {
        List<IAction> all = new ArrayList<>();
        for (Map.Entry<InputScheme, List<IAction>> scheme : schemes.entrySet()) {
            boolean ofEngine = scheme.getKey().equals(InputScheme.KEYBOARD_MOUSE);
            for (IAction entry : scheme.getValue())
                all.add(ofEngine ? entry : new InputOnScheme(scheme.getKey(), entry));
        }
        if (players.isEmpty()) {
            all.addAll(gamepads);
        } else {
            Map<Integer, IAction> ofPlayers = new TreeMap<>();
            players.forEach((player, entries) -> ofPlayers.put(player, anyOf(entries)));
            all.add(new InputByPlayer(anyOf(gamepads), ofPlayers));
        }
        all.addAll(others);
        return anyOf(all);
    }

    // Null without any
    private static IAction anyOf(List<IAction> all) {
        IAction result = null;
        for (IAction entry : all)
            result = result == null ? entry : new InputOr(result, entry);
        return result;
    }

    /** The entries of a binding: the choices ({@link InputOr}) taken apart, each input with its scheme. */
    public static ActionBindings Of(IAction binding) {
        return new ActionBindings(Objects.requireNonNull(binding, "binding"));
    }

    private void add(IAction input, InputScheme scheme, List<IAction> gamepadInputs, List<IAction> otherEntries) {
        if (input instanceof ActionInput) {
            add(((ActionInput) input).actionInput(), scheme, gamepadInputs, otherEntries);
        } else if (input instanceof InputOnScheme) {
            add(((InputOnScheme) input).input(), ((InputOnScheme) input).scheme(), gamepadInputs, otherEntries);
        } else if (input instanceof InputOr) {
            add(((InputOr) input).first(), scheme, gamepadInputs, otherEntries);
            add(((InputOr) input).second(), scheme, gamepadInputs, otherEntries);
        } else if (input instanceof InputByPlayer) {
            gamepadInputs.add(input);
        } else {
            Group group = groupOf(input, scheme);
            if (group == Group.GAMEPADS)
                gamepadInputs.add(withoutScheme(input));
            else if (group.scheme != null)
                schemes.computeIfAbsent(group.scheme, key -> new ArrayList<>()).add(withoutScheme(input));
            else
                // Read alone, it still needs the scheme that was around it
                otherEntries.add(scheme.equals(InputScheme.KEYBOARD_MOUSE) ? input : new InputOnScheme(scheme, input));
        }
    }

    // The devices an input reads, when they are all of one group
    private static final class Group {
        private static final Group GAMEPADS = new Group(null);
        private static final Group OTHER = new Group(null);

        // Null for the gamepads and for what is of no group
        private final InputScheme scheme;

        private Group(InputScheme scheme) {
            this.scheme = scheme;
        }

        private Group with(Group other) {
            boolean same = this == other || (scheme != null && scheme.equals(other.scheme));
            return same ? this : OTHER;
        }
    }

    private static Group groupOf(IAction input, InputScheme scheme) {
        if (input instanceof InputGamepadButton || input instanceof InputGamepadAxis)
            return Group.GAMEPADS;
        if (input instanceof InputSimple) {
            switch (((InputSimple) input).type()) {
                case Keyboard:
                case Mouse:
                    return ((InputSimple) input).hasCode() ? new Group(scheme) : Group.OTHER;
                case Controller:
                    return Group.GAMEPADS;
                default:
                    return Group.OTHER;
            }
        }

        if (input instanceof ActionInput)
            return groupOf(((ActionInput) input).actionInput(), scheme);
        if (input instanceof InputOnScheme)
            return groupOf(((InputOnScheme) input).input(), ((InputOnScheme) input).scheme());
        if (input instanceof InputAnd)
            return groupOf(((InputAnd) input).first(), scheme).with(groupOf(((InputAnd) input).second(), scheme));
        if (input instanceof InputOr)
            return groupOf(((InputOr) input).first(), scheme).with(groupOf(((InputOr) input).second(), scheme));
        return Group.OTHER;
    }

    // Buttons and axes alone, the same whoever has the gamepad
    static boolean AreOfGamepads(IAction input) {
        ActionBindings bindings = Of(input);
        return bindings.schemes.isEmpty() && bindings.players.isEmpty() && bindings.others.isEmpty();
    }

    // Not an entry of the others: its inputs are described, and of the same devices
    static boolean IsOfOneGroup(IAction entry) {
        return groupOf(entry, InputScheme.KEYBOARD_MOUSE) != Group.OTHER;
    }

    // An entry of a group does not repeat its scheme: all(on(LEFT, a), on(LEFT, b)) is all(a, b) of LEFT
    private static IAction withoutScheme(IAction input) {
        if (input instanceof ActionInput)
            return withoutScheme(((ActionInput) input).actionInput());
        if (input instanceof InputOnScheme)
            return withoutScheme(((InputOnScheme) input).input());

        if (input instanceof InputAnd) {
            InputAnd both = (InputAnd) input;
            IAction first = withoutScheme(both.first());
            IAction second = withoutScheme(both.second());
            return first == both.first() && second == both.second() ? both : new InputAnd(first, second);
        }
        if (input instanceof InputOr) {
            InputOr either = (InputOr) input;
            IAction first = withoutScheme(either.first());
            IAction second = withoutScheme(either.second());
            return first == either.first() && second == either.second() ? either : new InputOr(first, second);
        }
        return input;
    }

    /**
     * These entries with others in a group, in this order; empty to have none there. A group that had none comes after
     * the other schemes. The gamepad of a player ({@link InputGroup#gamepad}) no longer follows the common entries of the
     * gamepads, the other players still do. The same object when nothing changes.
     * @throws IllegalArgumentException for an entry the group does not accept ({@link InputGroup#accepts})
     */
    public ActionBindings with(InputGroup group, List<IAction> entries) {
        List<IAction> listed = new ArrayList<>(entries.size());
        for (IAction entry : entries) {
            if (!group.accepts(entry))
                throw new IllegalArgumentException("The input " + describe(entry) + " is not one of the group " + group);
            listed.add(withoutScheme(entry));
        }
        boolean isOfPlayer = group.player() != InputPlayers.NO_PLAYER;
        // The same as the common ones are still those of the player alone from now on
        if (areSame(entries(group), listed) && (!isOfPlayer || players.containsKey(group.player())))
            return this;

        List<IAction> unmodifiable = Collections.unmodifiableList(listed);
        if (isOfPlayer) {
            Map<Integer, List<IAction>> ofPlayers = new TreeMap<>(players);
            ofPlayers.put(group.player(), unmodifiable);
            return orNone(schemes, gamepads, Collections.unmodifiableMap(ofPlayers));
        }
        if (group.scheme() == null)
            return orNone(schemes, unmodifiable, players);

        Map<InputScheme, List<IAction>> changed = new LinkedHashMap<>(schemes);
        if (listed.isEmpty())
            changed.remove(group.scheme());
        else
            changed.put(group.scheme(), unmodifiable);
        return orNone(changed, gamepads, players);
    }

    private ActionBindings orNone(Map<InputScheme, List<IAction>> newSchemes, List<IAction> newGamepads,
                                  Map<Integer, List<IAction>> newPlayers) {
        boolean isEmpty = newSchemes.isEmpty() && newGamepads.isEmpty() && others.isEmpty();
        for (List<IAction> entries : newPlayers.values())
            isEmpty &= entries.isEmpty();
        return isEmpty ? NONE : new ActionBindings(newSchemes, newGamepads, newPlayers, others);
    }

    private static String describe(IAction entry) {
        try {
            return Bindings.format(entry);
        } catch (IllegalArgumentException e) {
            return entry.getClass().getSimpleName() + " (" + e.getMessage() + ")";
        }
    }

    // Accepted by a group, the new ones have a text; an entry of the binding may have none
    private static boolean areSame(List<IAction> entries, List<IAction> others) {
        if (entries.size() != others.size())
            return false;
        for (int i = 0; i < entries.size(); ++i) {
            if (entries.get(i) != others.get(i) && !describe(entries.get(i)).equals(describe(others.get(i))))
                return false;
        }
        return true;
    }

    /**
     * The binding of these entries, to give to an action: the one given to {@link #Of} as long as nothing changed in it.
     * Null without any entry.
     */
    public IAction binding() { return binding; }

    /**
     * The groups that have an entry: the schemes in the order they appear in the binding, then the gamepads,
     * and each player who has their own entries; unmodifiable.
     */
    public List<InputGroup> groups() { return groups; }

    /**
     * The entries of a group; empty if the action has none there. For the gamepad of a player, those it reads: the common
     * ones of the gamepads when the player has not their own. Unmodifiable.
     */
    public List<IAction> entries(InputGroup group) {
        return group.scheme() == null ? gamepads(group.player()) : entries(group.scheme());
    }

    private List<IAction> gamepads(int player) { return players.getOrDefault(player, gamepads); }

    /** The schemes that have an entry, in the order they appear in the binding; unmodifiable. */
    public List<InputScheme> schemes() { return schemeKeys; }

    /**
     * The entries of a scheme, or those of a {@link Gamepad}: of the player who has it now when they have their own, else
     * the common ones; empty if the action has none there. Unmodifiable.
     * @throws IllegalArgumentException for a device that is neither a scheme nor a gamepad
     */
    public List<IAction> entries(IInputDevice device) {
        Objects.requireNonNull(device, "device");
        if (device instanceof Gamepad)
            return gamepads(((Gamepad) device).getPlayer());
        if (!(device instanceof InputScheme))
            throw new IllegalArgumentException("A device is an InputScheme or a Gamepad, not a "
                    + device.getClass().getName());

        List<IAction> entries = schemes.get(device);
        return entries == null ? List.of() : entries;
    }

    /** The common entries of the gamepads, for each player who has not their own; unmodifiable. */
    public List<IAction> gamepads() { return gamepads; }

    /**
     * The entries the engine cannot describe: an {@link IAction} of the game, inputs of several groups held together
     * (a key with a gamepad button), and a code that no keyboard or mouse has. They start the
     * action like the others, but have no text of {@link Bindings#format}. Unmodifiable.
     */
    public List<IAction> others() { return others; }
}
