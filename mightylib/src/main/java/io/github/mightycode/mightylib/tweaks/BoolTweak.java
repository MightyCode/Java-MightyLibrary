package io.github.mightycode.mightylib.tweaks;

import java.util.List;
import java.util.Locale;

/** A tweakable switch: {@code true} or {@code false}. Declared by {@link Tweaks#boolValue}. */
public final class BoolTweak extends Tweak<BoolTweak> {
    private static final List<String> VALUES = List.of("true", "false");

    BoolTweak(TweakKey key, boolean defaultValue) {
        super(key, ETweakType.BOOL, TweakValue.OfInt(defaultValue ? 1 : 0));
    }

    /** The value of the engine of the thread, the default without engine. Allocates nothing. */
    public boolean get() {
        return current().i != 0;
    }

    public boolean defaultValue() {
        return defaultValue.i != 0;
    }

    /**
     * Sets the value of the engine of the thread.
     * @throws IllegalStateException without engine on the thread
     */
    public void set(boolean value) {
        int bit = value ? 1 : 0;
        if (current().i == bit)
            return;
        TweakValue slot = writable();
        slot.i = bit;
        written(slot);
    }

    /**
     * Gives a new default to a tweak of a group, from its object (the setter of the object that the game calls): the
     * value read follows it, unless it was tweaked (the tweaked value wins until reset). The place reported in the file
     * of the changes becomes the caller outside of the engine.
     * @throws IllegalStateException for a global tweak, whose default is the one of its declaration
     */
    public BoolTweak setDefault(boolean value) {
        TweakValue next = nextDefault();
        next.i = value ? 1 : 0;
        redefineDefault(next);
        return this;
    }

    @Override
    BoolTweak self() {
        return this;
    }

    @Override
    String format(TweakValue value) {
        return value.i != 0 ? "true" : "false";
    }

    @Override
    TweakValue parse(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.equals("true"))
            return TweakValue.OfInt(1);
        if (lower.equals("false"))
            return TweakValue.OfInt(0);
        throw new IllegalArgumentException("Expected true or false, got ->" + text + "<-");
    }

    @Override
    List<String> valueSuggestions() {
        return VALUES;
    }
}
