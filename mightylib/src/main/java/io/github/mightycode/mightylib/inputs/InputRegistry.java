package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionBindings;
import io.github.mightycode.mightylib.inputs.inputType.AxisInput;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.inputType.IAxis;
import io.github.mightycode.mightylib.inputs.internal.ControlInputs;
import io.github.mightycode.mightylib.inputs.internal.ControlRules;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * The actions and axes of an engine (Engine.inputs), declared by the plugins (EngineRegistry.inputs) with their default
 * bindings, read by every IInputManager. An identifier is an action or an axis, not both. Each element gets a dense
 * index at its declaration, valid during this launch only (simulation of the inputs, never saved). The schemes of the
 * keyboard are declared here too, with their first player, apart from the actions and axes.
 * Frozen once built: a key that is not declared is an error wherever it is used.
 */
public final class InputRegistry {
    static {
        InputsAccess.setRegistry(new InputsAccess.IRegistryAccess() {
            @Override
            public void setRules(InputRegistry registry, ControlRules rules) { registry.setRules(rules); }

            @Override
            public boolean isOfEngine(InputAction action) { return EngineActions.isSeenUnderFocus(action); }
        });
    }

    private static final class Element<K, B> {
        private final K key;
        private final int index;
        // Null: not bound by default
        private final B defaultBinding;

        private Element(K key, int index, B defaultBinding) {
            this.key = key;
            this.index = index;
            this.defaultBinding = defaultBinding;
        }
    }

    private static final class Scheme {
        private final int index;
        // InputPlayers.NO_PLAYER: nobody at the start
        private final int player;
        private final InputGroup group;

        private Scheme(int index, int player, InputGroup group) {
            this.index = index;
            this.player = player;
            this.group = group;
        }
    }

    private final Map<InputAction, Element<InputAction, IAction>> actions = new LinkedHashMap<>();
    private final Map<InputAxis, Element<InputAxis, IAxis>> axes = new LinkedHashMap<>();
    // Indexed apart from the actions and axes: 0, 1, 2... in declaration order
    private final Map<InputScheme, Scheme> schemes = new HashMap<>();
    private final List<InputScheme> schemeKeys = new ArrayList<>();
    private final List<InputScheme> schemeKeysView = Collections.unmodifiableList(schemeKeys);
    // By player: those whose gamepad has a group of its own. Empty: all the gamepads share one
    private final Map<Integer, InputGroup> gamepads = new TreeMap<>();
    private List<InputGroup> gamepadGroups = List.of(InputGroup.GAMEPADS);
    // What the plugins say of the inputs the player may choose; the imposed ones, checked at the freeze
    private ControlRules rules = new ControlRules();
    private final Map<InputAction, ActionInputs> imposed = new HashMap<>();
    private int nextIndex;
    private boolean frozen;

    /** Without action nor axis; the scheme of the engine is there ({@link InputScheme#KEYBOARD_MOUSE}). */
    public InputRegistry() {
        declareScheme(InputScheme.KEYBOARD_MOUSE, 0);
    }

    /**
     * @param defaultBinding null: not bound by default (the game binds it later)
     * @throws IllegalArgumentException if the identifier is already an action or an axis
     */
    public InputRegistry declareAction(InputAction action, IAction defaultBinding) {
        checkFree(Objects.requireNonNull(action, "action").identifier());
        actions.put(action, new Element<>(action, nextIndex++, defaultBinding));
        return this;
    }

    public InputRegistry declareAxis(InputAxis axis, IAxis defaultBinding) {
        checkFree(Objects.requireNonNull(axis, "axis").identifier());
        axes.put(axis, new Element<>(axis, nextIndex++, defaultBinding));
        return this;
    }

    /**
     * @param player who has the scheme at the start, {@link InputPlayers#NO_PLAYER} for nobody
     * @throws IllegalArgumentException if the scheme is already declared
     */
    public InputRegistry declareScheme(InputScheme scheme, int player) {
        return declareScheme(InputGroup.of(scheme), player);
    }

    /**
     * {@link #declareScheme(InputScheme, int)} with the name the player reads ("Left side").
     * @throws IllegalArgumentException if the scheme is already declared, or for an empty label
     */
    public InputRegistry declareScheme(InputScheme scheme, int player, String label) {
        if (label == null || label.isBlank())
            throw new IllegalArgumentException("The label of the scheme " + scheme + " can't be empty");
        return declareScheme(InputGroup.Labelled(Objects.requireNonNull(scheme, "scheme"), label), player);
    }

    private InputRegistry declareScheme(InputGroup group, int player) {
        InputScheme scheme = group.scheme();
        checkNotFrozen(scheme.identifier());
        if (player < 0 && player != InputPlayers.NO_PLAYER)
            throw new IllegalArgumentException("A player is numbered from 0, not " + player);
        if (schemes.containsKey(scheme))
            throw new IllegalArgumentException("The scheme " + scheme + " is already declared");

        schemes.put(scheme, new Scheme(schemeKeys.size(), player, group));
        schemeKeys.add(scheme);
        return this;
    }

    /**
     * Gives the gamepad of a player a group of its own, with the name the player reads ("Gamepad - Left player"): the
     * actions keep the same defaults there, and each player their own choices.
     * @throws IllegalArgumentException for a negative player, one already declared, or an empty label
     */
    public InputRegistry declareGamepad(int player, String label) {
        if (frozen)
            throw new IllegalStateException("The inputs are frozen: declare the gamepad of the player " + player
                    + " in IPlugin.register (registry.inputs().gamepad)");
        if (label == null || label.isBlank())
            throw new IllegalArgumentException("The label of the gamepad of the player " + player + " can't be empty");
        if (gamepads.containsKey(player))
            throw new IllegalArgumentException("The gamepad of the player " + player + " is already declared");

        gamepads.put(player, InputGroup.Labelled(player, label));
        gamepadGroups = List.copyOf(gamepads.values());
        return this;
    }

    // Nothing can be declared afterward
    public InputRegistry freeze() {
        frozen = true;
        rules.imposed().forEach((action, entries) -> imposed.put(action, checkImposed(action, entries)));
        return this;
    }

    // Among the defaults the last plugin left: one that is no longer there is not added
    private ActionInputs checkImposed(InputAction action, List<IAction> entries) {
        ActionBindings defaults = defaults(action);
        ActionInputs kept = ActionInputs.NONE;
        for (IAction given : entries) {
            ActionBindings asked = ActionBindings.Of(given);
            for (InputGroup group : asked.groups()) {
                List<String> keys = ControlInputs.Keys(defaults.entries(group));
                List<IAction> ofGroup = new ArrayList<>(kept.entries(group));
                for (IAction entry : asked.entries(group)) {
                    if (keys.contains(ControlInputs.Key(entry)))
                        ofGroup.add(entry);
                    else
                        Logger.Warn(Logger.CATEGORY_CONFIG, "The input " + ControlInputs.Key(entry) + " of " + group
                                + " is not imposed to the action " + action + ": it is not one of its defaults");
                }
                if (!ofGroup.isEmpty())
                    kept = kept.with(group, ofGroup);
            }
        }
        return kept;
    }

    void setRules(ControlRules rules) {
        if (frozen)
            throw new IllegalStateException("The inputs are frozen");
        this.rules = rules;
    }

    ControlRules rules() { return rules; }

    // The inputs of an action the player cannot take from it, though they may change its others
    ActionInputs imposed(InputAction action) { return imposed.getOrDefault(action, ActionInputs.NONE); }

    /**
     * The sets of the action, in the order the plugins put it in; empty without any. Unmodifiable.
     * @throws IllegalStateException if the action is not declared
     */
    public Set<ActionSet> sets(InputAction action) {
        index(action);
        return Collections.unmodifiableSet(rules.sets(action.identifier()));
    }

    /**
     * The sets of the axis, as {@link #sets(InputAction)}.
     * @throws IllegalStateException if the axis is not declared
     */
    public Set<ActionSet> sets(InputAxis axis) {
        index(axis);
        return Collections.unmodifiableSet(rules.sets(axis.identifier()));
    }

    /**
     * The group of a scheme with the label it was declared with.
     * @throws IllegalStateException if the scheme is not declared
     */
    public InputGroup group(InputScheme scheme) { return element(scheme).group; }

    /**
     * The groups where the players give buttons to the actions: one by player with a gamepad group of their own, in the
     * order of the players, else {@link InputGroup#GAMEPADS} alone. Unmodifiable.
     */
    public List<InputGroup> gamepadGroups() { return gamepadGroups; }

    // In declaration order
    Set<InputAction> declaredActions() { return Collections.unmodifiableSet(actions.keySet()); }

    Set<InputAxis> declaredAxes() { return Collections.unmodifiableSet(axes.keySet()); }

    // The entries the action starts with, none when it is not bound by default
    ActionBindings defaults(InputAction action) {
        index(action);
        IAction binding = actions.get(action).defaultBinding;
        return binding == null ? ActionBindings.NONE : ActionBindings.Of(binding);
    }

    // Null when it is not bound by default
    IAxis defaultAxis(InputAxis axis) {
        index(axis);
        return axes.get(axis).defaultBinding;
    }

    boolean isFrozen() { return frozen; }

    private void checkNotFrozen(Identifier identifier) {
        if (frozen)
            throw new IllegalStateException("The inputs are frozen: declare " + identifier
                    + " in IPlugin.register (registry.inputs())");
    }

    private void checkFree(Identifier identifier) {
        checkNotFrozen(identifier);
        if (actions.containsKey(InputAction.of(identifier)))
            throw new IllegalArgumentException("Identifier " + identifier + " is already an action");
        if (axes.containsKey(InputAxis.of(identifier)))
            throw new IllegalArgumentException("Identifier " + identifier + " is already an axis");
    }

    public boolean isDeclared(InputAction action) {
        return actions.containsKey(action);
    }

    public boolean isDeclared(InputAxis axis) {
        return axes.containsKey(axis);
    }

    public boolean isDeclared(InputScheme scheme) {
        return schemes.containsKey(scheme);
    }

    /**
     * @throws IllegalStateException if the action is not declared
     */
    int index(InputAction action) {
        Element<InputAction, IAction> element = actions.get(action);
        if (element == null)
            throw new IllegalStateException("The action " + action + " is not declared: declare it in IPlugin.register"
                    + " (registry.inputs().action)");

        return element.index;
    }

    int index(InputAxis axis) {
        Element<InputAxis, IAxis> element = axes.get(axis);
        if (element == null)
            throw new IllegalStateException("The axis " + axis + " is not declared: declare it in IPlugin.register"
                    + " (registry.inputs().axis)");

        return element.index;
    }

    int index(InputScheme scheme) {
        return element(scheme).index;
    }

    // The player who has the scheme at the start, InputPlayers.NO_PLAYER for nobody
    int firstPlayer(InputScheme scheme) {
        return element(scheme).player;
    }

    private Scheme element(InputScheme scheme) {
        Scheme element = schemes.get(scheme);
        if (element == null)
            throw new IllegalStateException("The scheme " + scheme + " is not declared: declare it in IPlugin.register"
                    + " (registry.inputs().scheme)");

        return element;
    }

    // The engine's (namespace mightylib) are bound in every window, the others in the windows of the game
    static boolean IsBoundIn(Identifier identifier, boolean pluginInputs) {
        return pluginInputs || Identifier.ENGINE_NAMESPACE.equals(identifier.namespace());
    }

    // The default bindings of a window, in declaration order
    List<AxisInput> defaultAxes(boolean pluginInputs) {
        List<AxisInput> bindings = new ArrayList<>();
        for (Element<InputAxis, IAxis> element : axes.values()) {
            if (element.defaultBinding != null && IsBoundIn(element.key.identifier(), pluginInputs))
                bindings.add(new AxisInput(element.key, element.defaultBinding));
        }

        return bindings;
    }

    /**
     * Actions matching the name : the full identifier, or else the path alone (case-insensitive) in any namespace.
     * One element = found, several = ambiguous, none = unknown.
     */
    public List<InputAction> matchActions(String name) {
        return match(actions.keySet(), name, InputAction::identifier);
    }

    public List<InputAxis> matchAxes(String name) {
        return match(axes.keySet(), name, InputAxis::identifier);
    }

    public List<InputScheme> matchSchemes(String name) {
        return match(schemeKeys, name, InputScheme::identifier);
    }

    // The only action matching the name, null if unknown or ambiguous
    public InputAction findAction(String name) {
        List<InputAction> found = matchActions(name);
        return found.size() == 1 ? found.get(0) : null;
    }

    public InputAxis findAxis(String name) {
        List<InputAxis> found = matchAxes(name);
        return found.size() == 1 ? found.get(0) : null;
    }

    // Sorted by identifier
    public List<InputAction> getActions() {
        List<InputAction> sorted = new ArrayList<>(actions.keySet());
        sorted.sort(Comparator.comparing(InputAction::identifier));
        return sorted;
    }

    public List<InputAxis> getAxes() {
        List<InputAxis> sorted = new ArrayList<>(axes.keySet());
        sorted.sort(Comparator.comparing(InputAxis::identifier));
        return sorted;
    }

    /** The schemes in the order of their declaration, that of the engine first. */
    public List<InputScheme> getSchemes() {
        return schemeKeysView;
    }

    private static <T> List<T> match(Iterable<T> elements, String name, Function<T, Identifier> identifierOf) {
        List<T> result = new ArrayList<>();
        if (name == null)
            return result;

        if (name.indexOf(':') >= 0) {
            Identifier identifier;
            try {
                identifier = Identifier.parse(name.toLowerCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                // Not a valid identifier : nothing matches
                return result;
            }

            for (T element : elements) {
                if (identifierOf.apply(element).equals(identifier))
                    result.add(element);
            }
            return result;
        }

        for (T element : elements) {
            if (identifierOf.apply(element).path().equalsIgnoreCase(name))
                result.add(element);
        }

        result.sort(Comparator.comparing(identifierOf));
        return result;
    }
}
