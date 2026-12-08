package io.github.mightycode.mightylib.tweaks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A tweakable constant of an enum, given and proposed by its name. Declared by {@link Tweaks#enumValue}.
 *
 * @param <E> the enum
 */
public final class EnumTweak<E extends Enum<E>> extends Tweak<EnumTweak<E>> {
    private final Class<E> type;
    // Read without allocation (getEnumConstants copies its array at each call)
    private final E[] constants;
    private final List<String> names;

    EnumTweak(TweakKey key, E defaultValue) {
        super(key, ETweakType.ENUM, TweakValue.OfInt(defaultValue.ordinal()));
        this.type = defaultValue.getDeclaringClass();
        this.constants = type.getEnumConstants();
        List<String> list = new ArrayList<>();
        for (E constant : constants)
            list.add(constant.name());
        this.names = Collections.unmodifiableList(list);
    }

    /** The value of the engine of the thread, the default without engine. Allocates nothing. */
    public E get() {
        return constants[current().i];
    }

    public E defaultValue() {
        return constants[defaultValue.i];
    }

    /**
     * Sets the value of the engine of the thread.
     * @throws IllegalStateException without engine on the thread
     */
    public void set(E value) {
        int ordinal = type.cast(value).ordinal();
        if (current().i == ordinal)
            return;
        TweakValue slot = writable();
        slot.i = ordinal;
        written(slot);
    }

    /** The class of the enum. */
    public Class<E> enumType() {
        return type;
    }

    /** The constants of the enum, in their order. */
    public List<E> constants() {
        return List.of(constants);
    }

    /**
     * Gives a new default to a tweak of a group, from its object (the setter of the object that the game calls): the
     * value read follows it, unless it was tweaked (the tweaked value wins until reset). The place reported in the file
     * of the changes becomes the caller outside of the engine.
     * @throws IllegalStateException for a global tweak, whose default is the one of its declaration
     */
    public EnumTweak<E> setDefault(E value) {
        int ordinal = type.cast(value).ordinal();
        TweakValue next = nextDefault();
        next.i = ordinal;
        redefineDefault(next);
        return this;
    }

    @Override
    EnumTweak<E> self() {
        return this;
    }

    @Override
    String format(TweakValue value) {
        return constants[value.i].name();
    }

    @Override
    TweakValue parse(String text) {
        for (E constant : constants) {
            if (constant.name().equalsIgnoreCase(text))
                return TweakValue.OfInt(constant.ordinal());
        }
        throw new IllegalArgumentException("Expected one of " + String.join(", ", names) + ", got ->" + text + "<-");
    }

    @Override
    List<String> valueSuggestions() {
        return names;
    }

    @Override
    String constraintsText() {
        return String.join("|", names);
    }
}
