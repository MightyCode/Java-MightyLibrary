package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputAxis;
import io.github.mightycode.mightylib.inputs.InputPlayers;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.inputType.IAxis;
import io.github.mightycode.mightylib.inputs.inputType.InputOr;

import java.util.Objects;

/**
 * The actions and axes of a plugin (EngineRegistry.inputs), with their default bindings: those of the engine are bound
 * in every window, the others in the windows of the game (WindowConfig.hasProjectInputs). An identifier is an action
 * or an axis, not both. The keys are constants of the plugin (InputAction.of("game:jump")). The schemes split the
 * keyboard between players (scheme(InputScheme.of("game:left"), 0)); an identifier can be a scheme and an action.
 */
public final class InputsSection {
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
        return declare(scheme, InputPlayers.NO_PLAYER);
    }

    /**
     * A scheme of the keyboard and the player who has it at the start (from 0). The schemes are kept in the order of
     * their declaration (the first free one joins first).
     * @throws IllegalArgumentException if the identifier is outside the namespace of the plugin, or for a negative
     *                                  player
     * @throws IllegalStateException    if the scheme is registered
     */
    public InputsSection scheme(InputScheme scheme, int player) {
        if (player < 0)
            throw new IllegalArgumentException("A player is numbered from 0, not " + player);
        return declare(scheme, player);
    }

    private InputsSection declare(InputScheme scheme, int player) {
        registrations.checkOpen();
        registry.checkNamespace(Objects.requireNonNull(scheme, "scheme").identifier());
        registrations.inputSchemes.register(registry.namespace(), scheme, player);
        return this;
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
