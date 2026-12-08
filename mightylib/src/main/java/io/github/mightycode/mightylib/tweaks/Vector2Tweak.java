package io.github.mightycode.mightylib.tweaks;

import org.joml.Vector2f;
import org.joml.Vector2fc;

/**
 * A tweakable 2D vector of finite decimals, as text {@code x y}. Declared by {@link Tweaks#vector2Value}.
 */
public final class Vector2Tweak extends Tweak<Vector2Tweak> {
    Vector2Tweak(TweakKey key, float x, float y) {
        super(key, ETweakType.VECTOR2, TweakValue.OfFloats(TweakFormat.CheckFinite(x, key.id),
                TweakFormat.CheckFinite(y, key.id), 0, 0));
    }

    /** Writes the value of the engine of the thread (the default without engine) into out; gives out back. */
    public Vector2f get(Vector2f out) {
        TweakValue value = current();
        return out.set(value.x, value.y);
    }

    public float x() {
        return current().x;
    }

    public float y() {
        return current().y;
    }

    /** Writes the default into out; gives out back. */
    public Vector2f defaultValue(Vector2f out) {
        return out.set(defaultValue.x, defaultValue.y);
    }

    /**
     * Sets the value of the engine of the thread.
     * @throws IllegalArgumentException for NaN or an infinity
     * @throws IllegalStateException without engine on the thread
     */
    public void set(float x, float y) {
        TweakFormat.CheckFinite(x, id());
        TweakFormat.CheckFinite(y, id());
        TweakValue value = current();
        if (Float.floatToIntBits(value.x) == Float.floatToIntBits(x)
                && Float.floatToIntBits(value.y) == Float.floatToIntBits(y))
            return;
        TweakValue slot = writable();
        slot.x = x;
        slot.y = y;
        written(slot);
    }

    public void set(Vector2fc value) {
        set(value.x(), value.y());
    }

    /**
     * Gives a new default to a tweak of a group, from its object (the setter of the object that the game calls): the
     * value read follows it, unless it was tweaked (the tweaked value wins until reset). The place reported in the file
     * of the changes becomes the caller outside of the engine.
     * @throws IllegalStateException for a global tweak, whose default is the one of its declaration
     */
    public Vector2Tweak setDefault(float x, float y) {
        TweakFormat.CheckFinite(x, id());
        TweakFormat.CheckFinite(y, id());
        TweakValue next = nextDefault();
        next.x = x;
        next.y = y;
        redefineDefault(next);
        return this;
    }

    @Override
    Vector2Tweak self() {
        return this;
    }

    @Override
    String format(TweakValue value) {
        return TweakFormat.Float(value.x) + " " + TweakFormat.Float(value.y);
    }

    @Override
    TweakValue parse(String text) {
        float[] values = TweakFormat.ParseFloats(text, 2, 2, "two numbers x y");
        return TweakValue.OfFloats(values[0], values[1], 0, 0);
    }
}
