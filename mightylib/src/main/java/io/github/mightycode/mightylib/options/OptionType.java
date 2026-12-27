package io.github.mightycode.mightylib.options;

import org.json.JSONObject;

import java.util.List;

/**
 * The values an option takes: how one is written in the file of the options and read back, and the ones allowed.
 * {@link ToggleType}, {@link RangeType}, {@link IntegerType} and {@link ChoiceType} come with the engine; a game gives
 * its own to {@link Option#of}. Immutable, without engine: it is part of a constant.
 */
public interface OptionType<T> {
    /** The class of the values. */
    Class<T> valueClass();

    /** The value in JSON: a Boolean, a Number, a String, a JSONObject or a JSONArray. */
    Object write(T value);

    /**
     * The value written by {@link #write}.
     * @param json never null; anything the file holds, not always of this type
     * @throws IllegalArgumentException if it is not a value of this type, or is out of its bounds; the message says why
     */
    T read(Object json);

    /**
     * The allowed value nearest to this one (bounds, step), itself when it is allowed.
     * @param values the other options, for what is allowed to depend on them
     * @return null when no value is near: a choice that is not in the list
     */
    T constrain(T value, IOptionValues values);

    /**
     * The value a person types (the command option).
     * @throws IllegalArgumentException as {@link #read}
     */
    default T parse(String text) {
        return read(JSONObject.stringToValue(text));
    }

    /** The value as {@link #parse} reads it. */
    default String format(T value) {
        return String.valueOf(write(value));
    }

    /**
     * The values proposed to who types one, as {@link #parse} reads them; empty when there are too many.
     * @param values the other options, as in {@link #constrain}
     */
    default List<String> completions(IOptionValues values) {
        return List.of();
    }

    /**
     * The values allowed, in a few words ("0 to 1, step 0.05").
     * @param values the other options, as in {@link #constrain}
     */
    default String allowed(IOptionValues values) {
        return valueClass().getSimpleName();
    }
}
