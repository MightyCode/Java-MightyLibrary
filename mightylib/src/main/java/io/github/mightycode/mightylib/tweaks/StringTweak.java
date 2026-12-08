package io.github.mightycode.mightylib.tweaks;

import java.util.Objects;

/** A tweakable text (never {@code null}). Declared by {@link Tweaks#stringValue}. */
public final class StringTweak extends Tweak<StringTweak> {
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
        return TweakValue.OfText(text);
    }
}
