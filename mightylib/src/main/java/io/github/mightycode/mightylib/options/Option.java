package io.github.mightycode.mightylib.options;

import io.github.mightycode.mightylib.registry.Identifier;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * An option of the player: a typed constant, without value ({@code Option.toggle("game:subtitles", true)}). A plugin
 * registers it (EngineRegistry.options); its value belongs to each engine ({@link EngineOptions#get}). Immutable: the
 * methods that describe it (label, page...) give another option of the same identifier. Equal to any other option with
 * the same identifier.
 */
public final class Option<T> {
    /** The page of the options that say none. */
    public static final String DEFAULT_PAGE = "General";

    // What the methods of description change, written once on a copy (with) and only read after
    private static final class Details<T> {
        T defaultValue;
        String label;
        String description = "";
        String page = DEFAULT_PAGE;
        String heading = "";
        List<Identifier> formerIdentifiers = List.of();
        EOptionScope scope = EOptionScope.PLAYER;
        boolean toConfirm;
        boolean hidden;
        // Null: the default text of the value, always enabled
        Function<? super T, String> valueText;
        Predicate<IOptionValues> condition;

        Details(T defaultValue, String label) {
            this.defaultValue = defaultValue;
            this.label = label;
        }

        Details(Details<T> other) {
            defaultValue = other.defaultValue;
            label = other.label;
            description = other.description;
            page = other.page;
            heading = other.heading;
            formerIdentifiers = other.formerIdentifiers;
            scope = other.scope;
            toConfirm = other.toConfirm;
            hidden = other.hidden;
            valueText = other.valueText;
            condition = other.condition;
        }
    }

    private final Identifier identifier;
    private final OptionType<T> type;
    private final Details<T> details;

    private Option(Identifier identifier, OptionType<T> type, Details<T> details) {
        this.identifier = identifier;
        this.type = type;
        this.details = details;
    }

    private Option<T> with(Consumer<Details<T>> change) {
        Details<T> copy = new Details<>(details);
        change.accept(copy);
        return new Option<>(identifier, type, copy);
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
     * One of the texts of a list that depends on the machine, or on other options. The function is called at the start
     * of the engine, once its window is open (it may list the screens), then each time the list is needed, on the main
     * thread. It reads the other options in the values it is given, never in the engine: they may be the ones a player
     * is choosing. The default is always allowed: put it in the list for the player to see it.
     */
    public static Option<String> choice(String identifier, String defaultValue,
                                        Function<IOptionValues, List<String>> choices) {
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
        return new Option<>(identifier, type, new Details<>(defaultValue, identifier.path()));
    }

    private static <T> void CheckDefault(Identifier identifier, OptionType<T> type, T value) {
        Objects.requireNonNull(value, "default value of the option " + identifier);
        // Its list is not known yet
        if (type instanceof ChoiceType && ((ChoiceType<T>) type).isDynamic())
            return;
        if (!value.equals(type.constrain(value, IOptionValues.DEFAULTS)))
            throw new IllegalArgumentException("The default value " + value + " of the option " + identifier
                    + " is not allowed: " + type.allowed(IOptionValues.DEFAULTS));
    }

    // ---- Description ----

    /** This option with the name the player reads (the path of its identifier otherwise). */
    public Option<T> label(String label) {
        return with(copy -> copy.label = NotEmpty(label, "label"));
    }

    /** This option with the sentence that explains it to the player (empty otherwise). */
    public Option<T> description(String description) {
        return with(copy -> copy.description = Objects.requireNonNull(description, "description"));
    }

    /** This option in a page of the options, by its title ({@link #DEFAULT_PAGE} otherwise). */
    public Option<T> page(String page) {
        return with(copy -> copy.page = NotEmpty(page, "page"));
    }

    /**
     * This option under a heading of its page, by its text; empty for none, the default. Those of the same heading are
     * shown together, where the first of them is; those without any come first in the page.
     */
    public Option<T> heading(String heading) {
        return with(copy -> copy.heading = Objects.requireNonNull(heading, "heading"));
    }

    /** This option with its value kept for the player or for the machine ({@link EOptionScope#PLAYER} otherwise). */
    public Option<T> scope(EOptionScope scope) {
        return with(copy -> copy.scope = Objects.requireNonNull(scope, "scope"));
    }

    /**
     * This option with the identifiers it had in the previous versions of the game, the latest one first: without a
     * value kept for its own, the option takes the one a player kept for the first of them that has any, in the files
     * of its {@link #scope}. Another call replaces them.
     * @throws IllegalArgumentException for an identifier given twice, or that is the one of this option
     */
    public Option<T> formerly(String... identifiers) {
        Set<Identifier> former = new LinkedHashSet<>();
        for (String text : identifiers) {
            Identifier parsed = Identifier.parse(text);
            if (parsed.equals(identifier) || !former.add(parsed))
                throw new IllegalArgumentException("The option " + identifier + " can't have been formerly " + parsed
                        + (parsed.equals(identifier) ? ": it is its identifier" : " twice"));
        }
        return with(copy -> copy.formerIdentifiers = List.copyOf(former));
    }

    /**
     * This option applied at each change but kept only once the player confirms it ({@link EngineOptions#confirm}): a
     * change that makes the game unusable (a mode the screen can't show) is undone after a delay, or by the next run.
     */
    public Option<T> toConfirm() {
        return with(copy -> copy.toConfirm = true);
    }

    /**
     * This option with the text the player reads for each value ({@link RangeType#Percent}), asked again each time it
     * is shown. Otherwise: On or Off, the constant of an enum in words ("Very hard"), the value as in the commands.
     */
    public Option<T> valueText(Function<? super T, String> text) {
        return with(copy -> copy.valueText = Objects.requireNonNull(text, "text"));
    }

    /**
     * This option without effect unless the condition holds: a screen of options dims it, its value can still be
     * changed and is kept. The condition reads the other options in the values it is given, never in the engine: they
     * may be the ones a player is choosing.
     */
    public Option<T> enabledWhen(Predicate<IOptionValues> condition) {
        return with(copy -> copy.condition = Objects.requireNonNull(condition, "condition"));
    }

    /** This option absent from the screens of options; the code and the commands still read and change it. */
    public Option<T> hidden() {
        return with(copy -> copy.hidden = true);
    }

    /**
     * This option with another default value.
     * @throws IllegalArgumentException if the type does not allow it
     */
    public Option<T> defaultValue(T defaultValue) {
        CheckDefault(identifier, type, defaultValue);
        return with(copy -> copy.defaultValue = defaultValue);
    }

    private static String NotEmpty(String text, String what) {
        if (text == null || text.isEmpty())
            throw new IllegalArgumentException("The " + what + " of an option can't be empty");
        return text;
    }

    public Identifier identifier() { return identifier; }

    public OptionType<T> type() { return type; }

    /** The default of this constant; a plugin may have changed the one of an engine ({@link EngineOptions#registered}). */
    public T defaultValue() { return details.defaultValue; }

    public String label() { return details.label; }

    public String description() { return details.description; }

    public String page() { return details.page; }

    /** Empty for none ({@link #heading(String)}). */
    public String heading() { return details.heading; }

    public EOptionScope scope() { return details.scope; }

    /** Those of the previous versions of the game, the latest one first; empty for none ({@link #formerly}). */
    public List<Identifier> formerIdentifiers() { return details.formerIdentifiers; }

    /** Its changes are kept once the player confirms them ({@link #toConfirm}). */
    public boolean needsConfirmation() { return details.toConfirm; }

    /** The text the player reads for this value ({@link #valueText}). */
    public String text(T value) {
        Objects.requireNonNull(value, "value");
        if (details.valueText != null)
            return Objects.requireNonNull(details.valueText.apply(value), "text of a value of the option " + identifier);
        if (value instanceof Boolean)
            return (Boolean) value ? "On" : "Off";
        if (value instanceof Enum)
            return Words((Enum<?>) value);
        return type.format(value);
    }

    private static String Words(Enum<?> constant) {
        String name = constant.name().replace('_', ' ');
        return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
    }

    /** The option has an effect with these values of the others ({@link #enabledWhen}). */
    public boolean isEnabled(IOptionValues values) {
        return details.condition == null || details.condition.test(values);
    }

    /** Absent from the screens of options ({@link #hidden}). */
    public boolean isHidden() { return details.hidden; }

    @Override
    public boolean equals(Object other) {
        return other instanceof Option && identifier.equals(((Option<?>) other).identifier);
    }

    @Override
    public int hashCode() { return identifier.hashCode(); }

    @Override
    public String toString() { return identifier.toString(); }
}
