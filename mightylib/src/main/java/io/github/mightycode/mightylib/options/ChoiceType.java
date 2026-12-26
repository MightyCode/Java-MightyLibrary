package io.github.mightycode.mightylib.options;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * One value of a list ({@link Option#choice}): the constants of an enum, or texts. Each choice has an identifier,
 * written in the file: the name of the constant in lower case, or the text itself. A list given by a function depends
 * on the machine: it is read again at each call, and a value kept that is no more in it gives the default without being
 * forgotten.
 */
public final class ChoiceType<T> implements OptionType<T> {
    private final Class<T> valueClass;
    private final Supplier<List<T>> choices;
    private final boolean dynamic;

    private ChoiceType(Class<T> valueClass, Supplier<List<T>> choices, boolean dynamic) {
        this.valueClass = valueClass;
        this.choices = choices;
        this.dynamic = dynamic;
    }

    static <E extends Enum<E>> ChoiceType<E> OfEnum(Class<E> type) {
        List<E> constants = List.copyOf(EnumSet.allOf(type));
        return new ChoiceType<>(type, () -> constants, false);
    }

    static ChoiceType<String> OfTexts(List<String> texts) {
        List<String> copy = List.copyOf(texts);
        if (copy.isEmpty() || copy.stream().distinct().count() != copy.size())
            throw new IllegalArgumentException("Choices " + copy + ": at least one, each one once");
        return new ChoiceType<>(String.class, () -> copy, false);
    }

    static ChoiceType<String> OfFunction(Supplier<List<String>> texts) {
        return new ChoiceType<>(String.class, Objects.requireNonNull(texts, "choices"), true);
    }

    /** The values, in the order to show them; a function gives the ones of now. */
    public List<T> choices() { return List.copyOf(choices.get()); }

    /** The choices are given by a function: they depend on the machine. */
    public boolean isDynamic() { return dynamic; }

    /** The identifier of a choice, in the file and in the commands. */
    public String id(T value) {
        return value instanceof Enum ? ((Enum<?>) value).name().toLowerCase(Locale.ROOT) : value.toString();
    }

    @Override
    public Class<T> valueClass() { return valueClass; }

    @Override
    public Object write(T value) { return id(value); }

    /** Any text when the choices depend on the machine ({@link #constrain} tells the absent ones). */
    @Override
    public T read(Object json) {
        if (json instanceof String) {
            if (dynamic)
                return valueClass.cast(json);
            for (T choice : choices()) {
                if (id(choice).equals(json))
                    return choice;
            }
        }
        throw new IllegalArgumentException("one of " + completions() + " expected, not " + json);
    }

    @Override
    public T constrain(T value) { return choices().contains(value) ? value : null; }

    @Override
    public T parse(String text) { return read(text); }

    @Override
    public List<String> completions() {
        List<String> ids = new ArrayList<>();
        for (T choice : choices())
            ids.add(id(choice));
        return ids;
    }

    @Override
    public String allowed() { return String.join(", ", completions()); }
}
