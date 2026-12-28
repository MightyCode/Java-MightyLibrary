package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.options.ChoiceType;
import io.github.mightycode.mightylib.options.IOptionEffect;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.OptionDeclaration;
import io.github.mightycode.mightylib.options.OptionType;
import io.github.mightycode.mightylib.scenes.screen.IOptionBlock;
import io.github.mightycode.mightylib.scenes.screen.IOptionBlockFactory;
import io.github.mightycode.mightylib.scenes.screen.IOptionWidgetFactory;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The options of the player a plugin declares (EngineRegistry.options), and the defaults it changes in those of the
 * previous plugins; the widgets and the blocks of its types of options. Their values are read and changed in Engine.options.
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
        registrations.optionOrder.add(option.identifier());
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

    /**
     * Shows options just after another one of their page, in this order: those of this plugin or of a previous one (the
     * engine included). An option of another page than this one stays where it is, with a warning. Without any move, a
     * page follows the order of the registrations. The options of a heading stay together ({@link Option#heading}): one
     * moved next to an option of another heading only moves among those of its own.
     * @throws IllegalStateException    if one of these options, or the anchor, is not registered
     * @throws IllegalArgumentException without any option, or if one is given twice or is the anchor
     */
    public OptionsSection moveAfter(Option<?> anchor, Option<?>... options) {
        return move(anchor, 1, options);
    }

    /** {@link #moveAfter}, just before the other option. */
    public OptionsSection moveBefore(Option<?> anchor, Option<?>... options) {
        return move(anchor, 0, options);
    }

    private OptionsSection move(Option<?> anchor, int offset, Option<?>... options) {
        // The pages of now: a previous plugin may have replaced one of them
        String page = registered(anchor).option().page();
        if (options.length == 0)
            throw new IllegalArgumentException("No option to move next to " + anchor);

        Set<Identifier> given = new HashSet<>();
        List<Identifier> moved = new ArrayList<>(options.length);
        for (Option<?> option : options) {
            String own = registered(option).option().page();
            if (option.identifier().equals(anchor.identifier()))
                throw new IllegalArgumentException("The option " + option + " can't be moved next to itself");
            if (!given.add(option.identifier()))
                throw new IllegalArgumentException("The option " + option + " is moved twice next to " + anchor);

            if (own.equals(page))
                moved.add(option.identifier());
            else
                Logger.Warn(Logger.CATEGORY_CONFIG, "Option " + option + " not moved next to " + anchor + " by "
                        + registry.namespace() + ": it is in the page \"" + own + "\", not in \"" + page + "\"");
        }
        registrations.optionOrder.removeAll(moved);
        registrations.optionOrder.addAll(registrations.optionOrder.indexOf(anchor.identifier()) + offset, moved);
        return this;
    }

    /**
     * The pages shown first, in this order; the others follow, in the order of their first registered option. Those of
     * the last plugin come before the ones the previous plugins gave: a mod places its page after one of the game with
     * {@code pages("Sound", "Mod")}. A page no plugin gives an option is left out, with a warning.
     */
    public OptionsSection pages(String... pages) {
        registrations.checkOpen();
        Set<String> first = new LinkedHashSet<>(List.of(pages));
        first.addAll(registrations.optionPages);
        registrations.optionPages.clear();
        registrations.optionPages.addAll(first);
        return this;
    }

    /**
     * Gives the options of this type their widget in the screens of options. A type extending another one takes its
     * widget unless it has its own; without any, a screen only shows the text of the value.
     * @param type the class of {@link Option#type}; {@link ChoiceType#TypeClass} for the choices
     * @throws IllegalStateException if this type has a widget
     */
    public <T> OptionsSection widget(Class<? extends OptionType<T>> type, IOptionWidgetFactory<T> widget) {
        registrations.checkOpen();
        registrations.optionWidgets.register(registry.namespace(), Objects.requireNonNull(type, "type"),
                Objects.requireNonNull(widget, "widget"));
        return this;
    }

    /**
     * Replaces the widget a previous plugin (the engine included) gave to the options of this type.
     * @throws IllegalStateException if this type has no widget
     */
    public <T> OptionsSection replaceWidget(Class<? extends OptionType<T>> type, IOptionWidgetFactory<T> widget) {
        registrations.checkOpen();
        registrations.optionWidgets.replace(registry.namespace(), Objects.requireNonNull(type, "type"),
                Objects.requireNonNull(widget, "widget"));
        return this;
    }

    /**
     * Shows the options of this type together in their page, as lines of a block ({@link IOptionBlock}) at the place of
     * the first one, instead of a widget by option. A type extending another one takes its block unless it has its own.
     * @param type the class of {@link Option#type}
     * @throws IllegalStateException if this type has a block
     */
    public <T> OptionsSection block(Class<? extends OptionType<T>> type, IOptionBlockFactory<T> block) {
        registrations.checkOpen();
        registrations.optionBlocks.register(registry.namespace(), Objects.requireNonNull(type, "type"),
                Objects.requireNonNull(block, "block"));
        return this;
    }

    /**
     * Replaces the block a previous plugin (the engine included) gave to the options of this type.
     * @throws IllegalStateException if this type has no block
     */
    public <T> OptionsSection replaceBlock(Class<? extends OptionType<T>> type, IOptionBlockFactory<T> block) {
        registrations.checkOpen();
        registrations.optionBlocks.replace(registry.namespace(), Objects.requireNonNull(type, "type"),
                Objects.requireNonNull(block, "block"));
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
