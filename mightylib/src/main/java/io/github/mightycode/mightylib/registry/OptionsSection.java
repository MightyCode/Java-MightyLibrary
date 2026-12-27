package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.options.IOptionEffect;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.OptionDeclaration;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.Objects;

/**
 * The options of the player a plugin declares (EngineRegistry.options), and the defaults it changes in those of the
 * previous plugins. Their values are read and changed in Engine.options.
 */
public final class OptionsSection {
    private final Registrations registrations;
    private final EngineRegistry registry;

    OptionsSection(Registrations registrations, EngineRegistry registry) {
        this.registrations = registrations;
        this.registry = registry;
    }

    /**
     * Registers an option without effect: the game reads its value when it needs it.
     * @throws IllegalArgumentException if the identifier is outside the namespace of the plugin
     * @throws IllegalStateException    if an option has this identifier
     */
    public <T> OptionsSection register(Option<T> option) {
        return declare(option, null);
    }

    /**
     * Registers an option with its effect, called at the start (in the order of the registrations) then at each change,
     * on the main thread.
     * @throws IllegalArgumentException if the identifier is outside the namespace of the plugin
     * @throws IllegalStateException    if an option has this identifier
     */
    public <T> OptionsSection register(Option<T> option, IOptionEffect<? super T> effect) {
        return declare(option, Objects.requireNonNull(effect, "effect"));
    }

    private <T> OptionsSection declare(Option<T> option, IOptionEffect<? super T> effect) {
        registrations.checkOpen();
        registry.checkNamespace(option.identifier());
        registrations.options.register(registry.namespace(), option.identifier(),
                new OptionDeclaration<>(option, effect, registry.namespace()));
        return this;
    }

    /**
     * Replaces the option of a previous plugin (the engine included) with this identifier: bounds, choices, label,
     * page... Its effect stays.
     * @throws IllegalStateException    if no option has this identifier
     * @throws IllegalArgumentException if its values are of another class: the previous plugin reads them
     */
    public <T> OptionsSection replace(Option<T> option) {
        return replaceWith(option, registered(option).effect());
    }

    /** {@link #replace(Option)}, with another effect. */
    public <T> OptionsSection replace(Option<T> option, IOptionEffect<? super T> effect) {
        // Checks the option
        registered(option);
        return replaceWith(option, Objects.requireNonNull(effect, "effect"));
    }

    private <T> OptionsSection replaceWith(Option<T> option, IOptionEffect<? super T> effect) {
        registrations.options.replace(registry.namespace(), option.identifier(),
                new OptionDeclaration<>(option, effect, registry.namespace()));
        return this;
    }

    /**
     * Gives an option of this plugin or of a previous one (the engine included) another default value: the last plugin
     * wins. The players who never changed the option follow it.
     * @throws IllegalStateException    if no option has this identifier
     * @throws IllegalArgumentException if the option does not allow this value
     */
    public <T> OptionsSection defaultValue(Option<T> option, T value) {
        OptionDeclaration<T> declaration = registered(option);
        registrations.options.update(option.identifier(), new OptionDeclaration<>(
                declaration.option().defaultValue(value), declaration.effect(), declaration.plugin()));
        Logger.Info(Logger.CATEGORY_ENGINE, "Default of the option " + option + " set to " + value + " by "
                + registry.namespace());
        return this;
    }

    /**
     * Hides an option of this plugin or of a previous one (the engine included) from the screens of options
     * ({@link Option#hidden}); its value, its effect and the commands stay.
     * @throws IllegalStateException if no option has this identifier
     */
    public <T> OptionsSection hide(Option<T> option) {
        OptionDeclaration<T> declaration = registered(option);
        registrations.options.update(option.identifier(), new OptionDeclaration<>(declaration.option().hidden(),
                declaration.effect(), declaration.plugin()));
        Logger.Info(Logger.CATEGORY_ENGINE, "Option " + option + " hidden by " + registry.namespace());
        return this;
    }

    private <T> OptionDeclaration<T> registered(Option<T> option) {
        registrations.checkOpen();
        OptionDeclaration<?> declaration = registrations.options.get(option.identifier());
        if (declaration == null)
            throw new IllegalStateException("Option " + option + " can't be changed by " + registry.namespace()
                    + ": nothing registered it");
        if (declaration.option().type().valueClass() != option.type().valueClass())
            throw new IllegalArgumentException("The values of the option " + option + " are "
                    + declaration.option().type().valueClass().getSimpleName() + ", not "
                    + option.type().valueClass().getSimpleName());

        @SuppressWarnings("unchecked") // Same class of values
        OptionDeclaration<T> same = (OptionDeclaration<T>) declaration;
        return same;
    }
}
