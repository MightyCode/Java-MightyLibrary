package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.inputs.ActionInputs;
import io.github.mightycode.mightylib.inputs.ActionSet;
import io.github.mightycode.mightylib.inputs.ControlType;
import io.github.mightycode.mightylib.inputs.EConflictRule;
import io.github.mightycode.mightylib.inputs.EngineActions;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputAxis;
import io.github.mightycode.mightylib.inputs.InputPlayers;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.inputs.inputType.ActionBindings;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.inputType.IAxis;
import io.github.mightycode.mightylib.inputs.inputType.InputOr;
import io.github.mightycode.mightylib.inputs.internal.ControlInputs;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.OptionDeclaration;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The actions and axes of a plugin (EngineRegistry.inputs), with their default bindings: those of the engine are bound
 * in every window, the others in the windows of the game (WindowConfig.hasProjectInputs). An identifier is an action
 * or an axis, not both. The keys are constants of the plugin (InputAction.of("game:jump")). The schemes split the
 * keyboard between players (scheme(InputScheme.of("game:left"), 0)); an identifier can be a scheme and an action.
 *
 * <p>The player changes the inputs of the actions opened to them:
 * <pre>{@code
 * registry.inputs()
 *     .action(JUMP, any(key(GLFW_KEY_SPACE), button(Gamepad.BUTTON_SOUTH)))
 *     .set(ON_FOOT, JUMP)                        // meets the actions on foot, not those of the car
 *     .remappable(JUMP, "Jump")
 *     .onConflict(EConflictRule.SHARE, MAP)      // the map keeps its key when another action takes it
 *     .forbid(key(GLFW_KEY_F12));
 * }</pre>
 * These settings are apart from the bindings: they stay when a plugin replaces or extends one.
 */
public final class InputsSection {
    /** The page of the options where the actions are, without another one ({@link #remappable}). */
    public static final String CONTROLS_PAGE = "Controls";

    // The first player of a scheme (InputPlayers.NO_PLAYER: nobody) and its label (null: the words of its identifier)
    static final class Scheme {
        final int player;
        final String label;

        private Scheme(int player, String label) {
            this.player = player;
            this.label = label;
        }
    }

    // An action or an axis and its default binding (null: not bound by default)
    static final class Input {
        final InputAction action;
        final InputAxis axis;
        final IAction actionBinding;
        final IAxis axisBinding;

        private Input(InputAction action, IAction actionBinding, InputAxis axis, IAxis axisBinding) {
            this.action = action;
            this.actionBinding = actionBinding;
            this.axis = axis;
            this.axisBinding = axisBinding;
        }
    }

    private final Registrations registrations;
    private final EngineRegistry registry;

    InputsSection(Registrations registrations, EngineRegistry registry) {
        this.registrations = registrations;
        this.registry = registry;
    }

    // Not bound by default: the game binds it later (IInputManager.init)
    public InputsSection action(InputAction action) {
        return action(action, null);
    }

    /**
     * @throws IllegalArgumentException if the identifier is outside the namespace of the plugin
     * @throws IllegalStateException    if the identifier is registered (action or axis)
     */
    public InputsSection action(InputAction action, IAction defaultBinding) {
        registrations.checkOpen();
        registry.checkNamespace(Objects.requireNonNull(action, "action").identifier());
        registrations.inputs.register(registry.namespace(), action.identifier(),
                new Input(action, defaultBinding, null, null));
        return this;
    }

    public InputsSection axis(InputAxis axis) {
        return axis(axis, null);
    }

    public InputsSection axis(InputAxis axis, IAxis defaultBinding) {
        registrations.checkOpen();
        registry.checkNamespace(Objects.requireNonNull(axis, "axis").identifier());
        registrations.inputs.register(registry.namespace(), axis.identifier(), new Input(null, null, axis, defaultBinding));
        return this;
    }

    /**
     * A scheme of the keyboard that nobody has at the start: the game gives it to a player
     * ({@link io.github.mightycode.mightylib.inputs.IInputManager#players}).
     * @throws IllegalArgumentException if the identifier is outside the namespace of the plugin
     * @throws IllegalStateException    if the scheme is registered
     */
    public InputsSection scheme(InputScheme scheme) {
        return declare(scheme, InputPlayers.NO_PLAYER, null);
    }

    /**
     * {@link #scheme(InputScheme)} with the name the player reads ("Left side").
     * @throws IllegalArgumentException if the identifier is outside the namespace of the plugin, or for an empty label
     * @throws IllegalStateException    if the scheme is registered
     */
    public InputsSection scheme(InputScheme scheme, String label) {
        return declare(scheme, InputPlayers.NO_PLAYER, checkLabel(scheme, label));
    }

    /**
     * A scheme of the keyboard and the player who has it at the start (from 0). The schemes are kept in the order of
     * their declaration (the first free one joins first).
     * @throws IllegalArgumentException if the identifier is outside the namespace of the plugin, or for a negative
     *                                  player
     * @throws IllegalStateException    if the scheme is registered
     */
    public InputsSection scheme(InputScheme scheme, int player) {
        return declare(scheme, checkPlayer(player), null);
    }

    /**
     * {@link #scheme(InputScheme, int)} with the name the player reads ("Left side").
     * @throws IllegalArgumentException if the identifier is outside the namespace of the plugin, for a negative player
     *                                  or an empty label
     * @throws IllegalStateException    if the scheme is registered
     */
    public InputsSection scheme(InputScheme scheme, int player, String label) {
        return declare(scheme, checkPlayer(player), checkLabel(scheme, label));
    }

    private static int checkPlayer(int player) {
        if (player < 0)
            throw new IllegalArgumentException("A player is numbered from 0, not " + player);
        return player;
    }

    private static String checkLabel(InputScheme scheme, String label) {
        if (label == null || label.isBlank())
            throw new IllegalArgumentException("The label of the scheme " + scheme + " can't be empty");
        return label;
    }

    private InputsSection declare(InputScheme scheme, int player, String label) {
        registrations.checkOpen();
        registry.checkNamespace(Objects.requireNonNull(scheme, "scheme").identifier());
        registrations.inputSchemes.register(registry.namespace(), scheme, new Scheme(player, label));
        return this;
    }

    /**
     * Gives the gamepad of a player their own inputs, with the name the player reads ("Gamepad - Left player"): the
     * buttons of the actions are declared once, the same for all, then each player given here changes theirs without
     * changing those of the others. The gamepads of nobody and of another player keep the defaults. The last plugin gives
     * the label.
     * <pre>{@code
     * registry.inputs().gamepad(0, "Gamepad - Left player").gamepad(1, "Gamepad - Right player");
     * }</pre>
     * Without any call, the gamepads share one choice ({@code InputGroup.GAMEPADS}).
     * @param player from 0, the one who has the gamepad ({@link InputPlayers#playerOf})
     * @throws IllegalArgumentException for a negative player or an empty label
     */
    public InputsSection gamepad(int player, String label) {
        registrations.checkOpen();
        checkPlayer(player);
        if (label == null || label.isBlank())
            throw new IllegalArgumentException("The label of the gamepad of the player " + player + " can't be empty");
        registrations.gamepadLabels.put(player, label);
        return this;
    }

    // ---- The inputs the player chooses ----

    private void checkRegistered(InputAction action) {
        registrations.checkOpen();
        Input input = registrations.inputs.get(Objects.requireNonNull(action, "action").identifier());
        if (input == null)
            throw new IllegalStateException("The action " + action + " can't be changed by " + registry.namespace()
                    + ": nothing registered it");
        if (input.action == null)
            throw new IllegalStateException(action + " is an axis, not an action");
    }

    private void checkRegistered(InputAxis axis) {
        registrations.checkOpen();
        Input input = registrations.inputs.get(Objects.requireNonNull(axis, "axis").identifier());
        if (input == null)
            throw new IllegalStateException("The axis " + axis + " can't be changed by " + registry.namespace()
                    + ": nothing registered it");
        if (input.axis == null)
            throw new IllegalStateException(axis + " is an action, not an axis");
    }

    private void log(String message) {
        Logger.Info(Logger.CATEGORY_ENGINE, message + " by " + registry.namespace());
    }

    /**
     * Puts actions of this plugin or of a previous one (the engine included) in a set, besides those they are in: only
     * the actions used at the same time may not have the same input ({@link ActionSet}).
     * @throws IllegalStateException if one of them is not registered
     */
    public InputsSection set(ActionSet set, InputAction action, InputAction... others) {
        Objects.requireNonNull(set, "set");
        for (InputAction each : list(action, others)) {
            checkRegistered(each);
            registrations.controlRules.addToSet(each.identifier(), set);
        }
        return this;
    }

    /** {@link #set(ActionSet, InputAction, InputAction...)} for axes: no action of the set takes their inputs. */
    public InputsSection set(ActionSet set, InputAxis axis, InputAxis... others) {
        Objects.requireNonNull(set, "set");
        for (InputAxis each : list(axis, others)) {
            checkRegistered(each);
            registrations.controlRules.addToSet(each.identifier(), set);
        }
        return this;
    }

    @SafeVarargs
    private static <T> List<T> list(T first, T... others) {
        List<T> all = new ArrayList<>(List.of(others));
        all.add(0, first);
        return all;
    }

    /** {@link #remappable(InputAction, String, String)} in the page {@link #CONTROLS_PAGE}. */
    public InputsSection remappable(InputAction action, String label) {
        return remappable(action, label, CONTROLS_PAGE);
    }

    /**
     * Lets the player choose the inputs of an action of this plugin or of a previous one ({@code MenuActions.PAUSE}),
     * read and changed in {@code Engine.controls}. They are kept in an option of the action ({@link ControlType}), which
     * this call registers. Called again by a later plugin, it changes the label and the page.
     * @param label the name the player reads
     * @param page  the page of options of the action
     * @throws IllegalStateException    if the action is not registered
     * @throws IllegalArgumentException for one of {@link EngineActions}, or for an empty label or page
     */
    public InputsSection remappable(InputAction action, String label, String page) {
        checkRegistered(action);
        if (InputsAccess.registry().isOfEngine(action))
            throw new IllegalArgumentException("The action " + action + " is a tool of the engine: its inputs are not "
                    + "for the player to change");

        boolean opened = registrations.controlRules.open(action);
        // What the previous plugins said of it stays: its heading
        Option<ActionInputs> option = (opened ? ControlType.option(action) : optionOf(action)).label(label).page(page);
        OptionDeclaration<ActionInputs> declaration = new OptionDeclaration<>(option,
                (engine, value) -> InputsAccess.controls().apply(engine.controls()), registry.namespace());
        if (opened) {
            registrations.options.register(registry.namespace(), option.identifier(), declaration);
            registrations.optionOrder.add(option.identifier());
        } else {
            registrations.options.replace(registry.namespace(), option.identifier(), declaration);
        }
        return this;
    }

    private Option<ActionInputs> optionOf(InputAction action) { return declarationOf(action).option(); }

    private OptionDeclaration<ActionInputs> declarationOf(InputAction action) {
        @SuppressWarnings("unchecked") // Only remappable registers it, and a plugin replaces it by the same values
        OptionDeclaration<ActionInputs> declaration = (OptionDeclaration<ActionInputs>)
                registrations.options.get(ControlType.option(action).identifier());
        return declaration;
    }

    /**
     * Shows actions the player may change ({@link #remappable}) under a heading of their page ("On foot"), empty for
     * none: the actions of a heading are together, in the order of the page ({@link Option#heading(String)}). The last
     * plugin wins.
     * @throws IllegalStateException if one of them is not registered, or not open to the player yet
     */
    public InputsSection heading(String heading, InputAction action, InputAction... others) {
        for (InputAction each : list(action, others)) {
            checkRemappable(each);
            OptionDeclaration<ActionInputs> declaration = declarationOf(each);
            registrations.options.update(declaration.option().identifier(), new OptionDeclaration<>(
                    declaration.option().heading(heading), declaration.effect(), declaration.plugin()));
        }
        return this;
    }

    private void checkRemappable(InputAction action) {
        checkRegistered(action);
        if (!registrations.controlRules.isRemappable(action))
            throw new IllegalStateException("The action " + action + " is not open to the player: call remappable first");
    }

    /**
     * Keeps inputs of an action the player may change ({@link #remappable}): they always start it, the others are the
     * ones to change ({@code impose(MOVE_LEFT, key(GLFW_KEY_LEFT))}). No other action takes them, unless this one shares
     * its inputs ({@link #onConflict(EConflictRule, InputAction, InputAction...)}).
     * @param entry one of the defaults of the action, with its scheme if it has one ({@code on(LEFT, key(...))}): one that
     *              the last plugin does not leave among them is not imposed, with a warning
     * @throws IllegalStateException    if the action is not registered, or not open to the player yet
     * @throws IllegalArgumentException for an input the engine cannot describe
     */
    public InputsSection impose(InputAction action, IAction entry, IAction... others) {
        checkRemappable(action);
        for (IAction each : list(entry, others)) {
            ActionBindings bindings = ActionBindings.Of(each);
            if (!bindings.others().isEmpty())
                throw new IllegalArgumentException("An input the engine can't describe is not imposed to " + action
                        + ": it is never changed");
            registrations.controlRules.impose(action, each);
        }
        return this;
    }

    /**
     * What happens to any action whose input is chosen for another one ({@link EConflictRule#SWAP} otherwise): the last
     * plugin wins. An action with its own rule, or that the player cannot change, does not follow it.
     */
    public InputsSection onConflict(EConflictRule rule) {
        registrations.checkOpen();
        EConflictRule previous = registrations.controlRules.setRule(Objects.requireNonNull(rule, "rule"));
        if (previous != null && previous != rule)
            log("Rule of the conflicts of inputs changed from " + previous + " to " + rule);
        return this;
    }

    /**
     * What happens to these actions when one of their inputs is chosen for another one, before the rule of all of them:
     * the last plugin wins. An action the player cannot change follows {@link EConflictRule#SHARE} only.
     * @throws IllegalStateException if one of them is not registered
     */
    public InputsSection onConflict(EConflictRule rule, InputAction action, InputAction... others) {
        Objects.requireNonNull(rule, "rule");
        for (InputAction each : list(action, others)) {
            checkRegistered(each);
            EConflictRule previous = registrations.controlRules.setRule(each, rule);
            if (previous != null && previous != rule)
                log("Rule of the conflicts of " + each + " changed from " + previous + " to " + rule);
        }
        return this;
    }

    /**
     * Inputs the player cannot choose for any action, nor hold with others; the defaults of an action stay allowed to it.
     * The engine forbids the Windows keys and the guide button of the gamepads, taken by the system.
     * @throws IllegalArgumentException for a choice ({@code any}), an input with a scheme or one of the game
     */
    public InputsSection forbid(IAction entry, IAction... others) {
        registrations.checkOpen();
        for (IAction each : list(entry, others))
            registrations.controlRules.forbid(keyOf(each));
        return this;
    }

    /**
     * {@link #forbid(IAction, IAction...)} for one action.
     * @throws IllegalStateException if the action is not registered
     */
    public InputsSection forbid(InputAction action, IAction entry, IAction... others) {
        checkRegistered(action);
        for (IAction each : list(entry, others))
            registrations.controlRules.forbid(action, keyOf(each));
        return this;
    }

    /**
     * Gives back to every action inputs a previous plugin (the engine included) forbade to all of them; those forbidden
     * to one action stay so.
     * @throws IllegalArgumentException as {@link #forbid(IAction, IAction...)}
     */
    public InputsSection allow(IAction entry, IAction... others) {
        registrations.checkOpen();
        for (IAction each : list(entry, others))
            registrations.controlRules.allow(keyOf(each));
        return this;
    }

    /**
     * How many inputs of an action a screen that lets the player choose them shows for each group, two without this
     * call: more when an action has more, as {@code Controls.choose} is not bounded by it. The last plugin wins.
     * @throws IllegalArgumentException for a number under 1
     */
    public InputsSection slots(int count) {
        registrations.checkOpen();
        if (count < 1)
            throw new IllegalArgumentException("A screen shows one input of an action at least, not " + count);
        registrations.controlRules.setSlots(count);
        return this;
    }

    private static String keyOf(IAction entry) {
        String key = ControlInputs.Key(entry);
        if (key == null)
            throw new IllegalArgumentException("One key, button or axis is expected, or several held together, without "
                    + "scheme");
        return key;
    }

    /**
     * Replaces the default binding of an action of a previous plugin (the engine included).
     * @throws IllegalStateException if no action has this identifier
     */
    public InputsSection replace(InputAction action, IAction defaultBinding) {
        registrations.checkOpen();
        Input existing = registrations.inputs.get(Objects.requireNonNull(action, "action").identifier());
        if (existing != null && existing.action == null)
            throw new IllegalStateException(action + " is an axis, not an action");

        registrations.inputs.replace(registry.namespace(), action.identifier(),
                new Input(action, defaultBinding, null, null));
        return this;
    }

    /**
     * Adds an input after the ones an action of a previous plugin (the engine included) starts with by default, which it
     * keeps: {@code extend(MenuActions.UP, key(GLFW_KEY_W))}. The action stays the one of its plugin. The plugins are
     * registered in their order: a {@link #replace} by a later one drops the addition.
     * @throws IllegalStateException if no action has this identifier
     */
    public InputsSection extend(InputAction action, IAction addition) {
        registrations.checkOpen();
        Objects.requireNonNull(addition, "addition");
        Input existing = registrations.inputs.get(Objects.requireNonNull(action, "action").identifier());
        if (existing == null)
            throw new IllegalStateException("Input " + action + " can't be extended by " + registry.namespace()
                    + ": nothing registered it");
        if (existing.action == null)
            throw new IllegalStateException(action + " is an axis, not an action");

        IAction binding = existing.actionBinding == null ? addition : new InputOr(existing.actionBinding, addition);
        registrations.inputs.update(action.identifier(), new Input(action, binding, null, null));
        return this;
    }

    public InputsSection replace(InputAxis axis, IAxis defaultBinding) {
        registrations.checkOpen();
        Input existing = registrations.inputs.get(Objects.requireNonNull(axis, "axis").identifier());
        if (existing != null && existing.axis == null)
            throw new IllegalStateException(axis + " is an action, not an axis");

        registrations.inputs.replace(registry.namespace(), axis.identifier(), new Input(null, null, axis, defaultBinding));
        return this;
    }
}
