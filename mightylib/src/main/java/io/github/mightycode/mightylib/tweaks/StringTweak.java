package io.github.mightycode.mightylib.tweaks;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** A tweakable text (never {@code null}). Declared by {@link Tweaks#stringValue}. */
public final class StringTweak extends Tweak<StringTweak> {
    // The texts allowed (oneOf), null for any
    private volatile List<String> choices;

    StringTweak(TweakKey key, String defaultValue) {
        super(key, ETweakType.STRING, TweakValue.OfText(Objects.requireNonNull(defaultValue, "defaultValue")));
    }

    /** The value of the engine of the thread, the default without engine. Allocates nothing. */
    public String get() {
        return current().text;
    }

    public String defaultValue() {
        return defaultValue.text;
    }

    /**
     * Sets the value of the engine of the thread.
     * @throws IllegalStateException without engine on the thread
     */
    public void set(String value) {
        Objects.requireNonNull(value, "value");
        if (current().text.equals(value))
            return;
        TweakValue slot = writable();
        slot.text = value;
        written(slot);
    }

    /**
     * Gives a new default to a tweak of a group, from its object (the setter of the object that the game calls): the
     * value read follows it, unless it was tweaked (the tweaked value wins until reset). The place reported in the file
     * of the changes becomes the caller outside of the engine.
     * @throws IllegalStateException for a global tweak, whose default is the one of its declaration
     */
    public StringTweak setDefault(String value) {
        Objects.requireNonNull(value, "value");
        TweakValue next = nextDefault();
        next.text = value;
        redefineDefault(next);
        return this;
    }

    /**
     * The texts the value may take, the default among them: another text is refused (command, file of the changes),
     * the debug tools propose them.
     * @throws IllegalArgumentException for no choice, or a default that is not one of them
     */
    public StringTweak oneOf(String... choices) {
        List<String> list = List.of(choices);
        if (list.isEmpty())
            throw new IllegalArgumentException("The tweak " + id() + " needs at least one choice");
        if (!list.contains(defaultValue.text))
            throw new IllegalArgumentException("The default \"" + defaultValue.text + "\" of the tweak " + id()
                    + " is not one of " + list);
        this.choices = list;
        boundsChanged();
        return this;
    }

    @Override
    StringTweak self() {
        return this;
    }

    @Override
    String format(TweakValue value) {
        return value.text;
    }

    @Override
    TweakValue parse(String text) {
        List<String> allowed = choices;
        if (allowed != null && !allowed.contains(text))
            throw new IllegalArgumentException("\"" + text + "\" is not one of " + String.join(", ", allowed));
        return TweakValue.OfText(text);
    }

    @Override
    List<String> valueSuggestions() {
        List<String> allowed = choices;
        return allowed != null ? allowed : Collections.emptyList();
    }

    @Override
    String constraintsText() {
        List<String> allowed = choices;
        return allowed != null ? String.join("|", allowed) : "";
    }
}
