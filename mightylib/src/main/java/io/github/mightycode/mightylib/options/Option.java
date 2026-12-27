package io.github.mightycode.mightylib.options;

import io.github.mightycode.mightylib.registry.Identifier;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * An option of the player: a typed constant, without value ({@code Option.toggle("game:subtitles", true)}). A plugin
 * registers it (EngineRegistry.options); its value belongs to each engine ({@link EngineOptions#get}). Immutable: the
 * methods that describe it (label, page...) give another option of the same identifier. Equal to any other option with
 * the same identifier.
 */
public final class Option<T> {
    /** The page of the options that say none. */
    public static final String DEFAULT_PAGE = "General";

    private final Identifier identifier;
    private final OptionType<T> type;
    private final T defaultValue;
    private final String label;
    private final String description;
    private final String page;
    private final EOptionScope scope;
    private final boolean toConfirm;

    private Option(Identifier identifier, OptionType<T> type, T defaultValue, String label, String description,
                   String page, EOptionScope scope, boolean toConfirm) {
        this.identifier = identifier;
        this.type = type;
        this.defaultValue = defaultValue;
        this.label = label;
        this.description = description;
        this.page = page;
        this.scope = scope;
        this.toConfirm = toConfirm;
    }

    // ---- Kinds of options ----

    /** On or off. */
    public static Option<Boolean> toggle(String identifier, boolean defaultValue) {
        return of(Identifier.parse(identifier), ToggleType.INSTANCE, defaultValue);
    }

    /**
     * A number from min to max, by steps from min; a step of 0 allows any number.
     * @throws IllegalArgumentException if the bounds are not ordered, or the default is not one of the values
     */
    public static Option<Float> range(String identifier, float defaultValue, float min, float max, float step) {
        return of(Identifier.parse(identifier), new RangeType(min, max, step), defaultValue);
    }

    /**
     * A whole number from min to max, included.
     * @throws IllegalArgumentException if the bounds are not ordered, or the default is out of them
     */
    public static Option<Integer> integer(String identifier, int defaultValue, int min, int max) {
        return of(Identifier.parse(identifier), new IntegerType(min, max), defaultValue);
    }

    /** One of the constants of the enum of the default value. */
    public static <E extends Enum<E>> Option<E> choice(String identifier, E defaultValue) {
        return of(Identifier.parse(identifier), ChoiceType.OfEnum(defaultValue.getDeclaringClass()), defaultValue);
    }

    /**
     * One of these texts: identifiers, that do not change with the language of the game.
     * @throws IllegalArgumentException if a choice is given twice, or the default is not one of them
     */
    public static Option<String> choice(String identifier, String defaultValue, List<String> choices) {
        return of(Identifier.parse(identifier), ChoiceType.OfTexts(choices), defaultValue);
    }

    /**
     * One of the texts of a list that depends on the machine. The function is called at the start of the engine, once
     * its window is open (it may list the screens), then each time the list is needed, on the main thread. The default
     * is always allowed: put it in the list for the player to see it.
     */
    public static Option<String> choice(String identifier, String defaultValue, Supplier<List<String>> choices) {
        return of(Identifier.parse(identifier), ChoiceType.OfFunction(choices), defaultValue);
    }

    /**
     * An option of any type, one of the game included.
     * @throws IllegalArgumentException if the type does not allow the default value
     */
    public static <T> Option<T> of(Identifier identifier, OptionType<T> type, T defaultValue) {
        Objects.requireNonNull(identifier, "identifier");
        Objects.requireNonNull(type, "type of the option " + identifier);
        CheckDefault(identifier, type, defaultValue);
        return new Option<>(identifier, type, defaultValue, identifier.path(), "", DEFAULT_PAGE, EOptionScope.PLAYER,
                false);
    }

    private static <T> void CheckDefault(Identifier identifier, OptionType<T> type, T value) {
        Objects.requireNonNull(value, "default value of the option " + identifier);
        // Its list is not known yet
        if (type instanceof ChoiceType && ((ChoiceType<T>) type).isDynamic())
            return;
        if (!value.equals(type.constrain(value)))
            throw new IllegalArgumentException("The default value " + value + " of the option " + identifier
                    + " is not allowed: " + type.allowed());
    }

    // ---- Description ----

    /** This option with the name the player reads (the path of its identifier otherwise). */
    public Option<T> label(String label) {
        return new Option<>(identifier, type, defaultValue, NotEmpty(label, "label"), description, page, scope,
                toConfirm);
    }

    /** This option with the sentence that explains it to the player (empty otherwise). */
    public Option<T> description(String description) {
        return new Option<>(identifier, type, defaultValue, label, Objects.requireNonNull(description, "description"),
                page, scope, toConfirm);
    }

    /** This option in a page of the options, by its title ({@link #DEFAULT_PAGE} otherwise). */
    public Option<T> page(String page) {
        return new Option<>(identifier, type, defaultValue, label, description, NotEmpty(page, "page"), scope,
                toConfirm);
    }

    /** This option with its value kept for the player or for the machine ({@link EOptionScope#PLAYER} otherwise). */
    public Option<T> scope(EOptionScope scope) {
        return new Option<>(identifier, type, defaultValue, label, description, page,
                Objects.requireNonNull(scope, "scope"), toConfirm);
    }

    /**
     * This option applied at each change but kept only once the player confirms it ({@link EngineOptions#confirm}): a
     * change that makes the game unusable (a mode the screen can't show) is undone after a delay, or by the next run.
     */
    public Option<T> toConfirm() {
        return new Option<>(identifier, type, defaultValue, label, description, page, scope, true);
    }

    /**
     * This option with another default value.
     * @throws IllegalArgumentException if the type does not allow it
     */
    public Option<T> defaultValue(T defaultValue) {
        CheckDefault(identifier, type, defaultValue);
        return new Option<>(identifier, type, defaultValue, label, description, page, scope, toConfirm);
    }

    private static String NotEmpty(String text, String what) {
        if (text == null || text.isEmpty())
            throw new IllegalArgumentException("The " + what + " of an option can't be empty");
        return text;
    }

    public Identifier identifier() { return identifier; }

    public OptionType<T> type() { return type; }

    /** The default of this constant; a plugin may have changed the one of an engine ({@link EngineOptions#registered}). */
    public T defaultValue() { return defaultValue; }

    public String label() { return label; }

    public String description() { return description; }

    public String page() { return page; }

    public EOptionScope scope() { return scope; }

    /** Its changes are kept once the player confirms them ({@link #toConfirm}). */
    public boolean needsConfirmation() { return toConfirm; }

    @Override
    public boolean equals(Object other) {
        return other instanceof Option && identifier.equals(((Option<?>) other).identifier);
    }

    @Override
    public int hashCode() { return identifier.hashCode(); }

    @Override
    public String toString() { return identifier.toString(); }
}
