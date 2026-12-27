package io.github.mightycode.mightylib.options;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;

/**
 * One value of a list ({@link Option#choice}): the constants of an enum, or texts. Each choice has an identifier,
 * written in the file: the name of the constant in lower case, or the text itself. A list given by a function depends
 * on the machine or on other options: a value kept that is not in it when the engine starts gives the default for this run, without being
 * forgotten.
 */
public final class ChoiceType<T> implements OptionType<T> {
    private final Class<T> valueClass;
    private final Function<IOptionValues, List<T>> choices;
    private final boolean dynamic;

    private ChoiceType(Class<T> valueClass, Function<IOptionValues, List<T>> choices, boolean dynamic) {
        this.valueClass = valueClass;
        this.choices = choices;
        this.dynamic = dynamic;
    }

    /**
     * This class as the one of a type of values, for what asks it (EngineRegistry.options().replaceWidget): one widget
     * for the choices of every class of values.
     */
    @SuppressWarnings("unchecked") // One class at run time, whatever its values
    public static <T> Class<ChoiceType<T>> TypeClass() {
        return (Class<ChoiceType<T>>) (Class<?>) ChoiceType.class;
    }

    static <E extends Enum<E>> ChoiceType<E> OfEnum(Class<E> type) {
        List<E> constants = List.copyOf(EnumSet.allOf(type));
        return new ChoiceType<>(type, values -> constants, false);
    }

    static ChoiceType<String> OfTexts(List<String> texts) {
        List<String> copy = List.copyOf(texts);
        if (copy.isEmpty() || copy.stream().distinct().count() != copy.size())
            throw new IllegalArgumentException("Choices " + copy + ": at least one, each one once");
        return new ChoiceType<>(String.class, values -> copy, false);
    }

    static ChoiceType<String> OfFunction(Function<IOptionValues, List<String>> texts) {
        return new ChoiceType<>(String.class, Objects.requireNonNull(texts, "choices"), true);
    }

    /** The values, in the order to show them; a function gives the ones of now, for these values of the other options. */
    public List<T> choices(IOptionValues values) { return List.copyOf(choices.apply(values)); }

    /** The choices are given by a function: they depend on the machine or on other options. */
    public boolean isDynamic() { return dynamic; }

    /** The identifier of a choice, in the file and in the commands. */
    public String id(T value) {
        return value instanceof Enum ? ((Enum<?>) value).name().toLowerCase(Locale.ROOT) : value.toString();
    }

    @Override
    public Class<T> valueClass() { return valueClass; }

    @Override
    public Object write(T value) { return id(value); }

    /** Any text when the choices are given by a function ({@link #constrain} tells the absent ones). */
    @Override
    public T read(Object json) {
        if (json instanceof String) {
            if (dynamic)
                return valueClass.cast(json);
            // The same list whatever the values
            for (T choice : choices(IOptionValues.DEFAULTS)) {
                if (id(choice).equals(json))
                    return choice;
            }
        }
        throw new IllegalArgumentException("one of " + completions(IOptionValues.DEFAULTS) + " expected, not " + json);
    }

    @Override
    public T constrain(T value, IOptionValues values) { return choices(values).contains(value) ? value : null; }

    @Override
    public T parse(String text) { return read(text); }

    @Override
    public List<String> completions(IOptionValues values) {
        List<String> ids = new ArrayList<>();
        for (T choice : choices(values))
            ids.add(id(choice));
        return ids;
    }

    @Override
    public String allowed(IOptionValues values) { return String.join(", ", completions(values)); }
}
