package io.github.mightycode.mightylib.tweaks;

import org.joml.Vector4f;
import org.joml.Vector4fc;

/**
 * A tweakable RGBA color of finite decimals (1 = full, not bounded: a color of a linear rendering may go above), as
 * text {@code r g b a}; the command also reads {@code r g b} (alpha 1) and {@code #rrggbb} or {@code #rrggbbaa}.
 * Declared by {@link Tweaks#colorValue}.
 */
public final class ColorTweak extends Tweak<ColorTweak> {
    ColorTweak(TweakKey key, float r, float g, float b, float a) {
        super(key, ETweakType.COLOR, TweakValue.OfFloats(TweakFormat.CheckFinite(r, key.id),
                TweakFormat.CheckFinite(g, key.id), TweakFormat.CheckFinite(b, key.id),
                TweakFormat.CheckFinite(a, key.id)));
    }

    /**
     * Writes the value of the engine of the thread (the default without engine) into out (a
     * {@link io.github.mightycode.mightylib.utils.math.color.Color4f} works); gives out back.
     */
    public <V extends Vector4f> V get(V out) {
        TweakValue value = current();
        out.set(value.x, value.y, value.z, value.w);
        return out;
    }

    public float r() {
        return current().x;
    }

    public float g() {
        return current().y;
    }

    public float b() {
        return current().z;
    }

    public float a() {
        return current().w;
    }

    /** Writes the default into out; gives out back. */
    public <V extends Vector4f> V defaultValue(V out) {
        out.set(defaultValue.x, defaultValue.y, defaultValue.z, defaultValue.w);
        return out;
    }

    /**
     * Sets the value of the engine of the thread.
     * @throws IllegalArgumentException for NaN or an infinity
     * @throws IllegalStateException without engine on the thread
     */
    public void set(float r, float g, float b, float a) {
        TweakFormat.CheckFinite(r, id());
        TweakFormat.CheckFinite(g, id());
        TweakFormat.CheckFinite(b, id());
        TweakFormat.CheckFinite(a, id());
        TweakValue value = current();
        if (Float.floatToIntBits(value.x) == Float.floatToIntBits(r)
                && Float.floatToIntBits(value.y) == Float.floatToIntBits(g)
                && Float.floatToIntBits(value.z) == Float.floatToIntBits(b)
                && Float.floatToIntBits(value.w) == Float.floatToIntBits(a))
            return;
        TweakValue slot = writable();
        slot.x = r;
        slot.y = g;
        slot.z = b;
        slot.w = a;
        written(slot);
    }

    public void set(Vector4fc value) {
        set(value.x(), value.y(), value.z(), value.w());
    }

    /**
     * Gives a new default to a tweak of a group, from its object (the setter of the object that the game calls): the
     * value read follows it, unless it was tweaked (the tweaked value wins until reset). The place reported in the file
     * of the changes becomes the caller outside of the engine.
     * @throws IllegalStateException for a global tweak, whose default is the one of its declaration
     */
    public ColorTweak setDefault(float r, float g, float b, float a) {
        TweakFormat.CheckFinite(r, id());
        TweakFormat.CheckFinite(g, id());
        TweakFormat.CheckFinite(b, id());
        TweakFormat.CheckFinite(a, id());
        TweakValue next = nextDefault();
        next.x = r;
        next.y = g;
        next.z = b;
        next.w = a;
        redefineDefault(next);
        return this;
    }

    @Override
    ColorTweak self() {
        return this;
    }

    @Override
    String format(TweakValue value) {
        return TweakFormat.Float(value.x) + " " + TweakFormat.Float(value.y) + " " + TweakFormat.Float(value.z)
                + " " + TweakFormat.Float(value.w);
    }

    @Override
    TweakValue parse(String text) {
        if (text.startsWith("#"))
            return parseHex(text);
        float[] values = TweakFormat.ParseFloats(text, 3, 4, "r g b [a] or #rrggbb[aa]");
        return TweakValue.OfFloats(values[0], values[1], values[2], values.length == 4 ? values[3] : 1);
    }

    private static TweakValue parseHex(String text) {
        String digits = text.substring(1);
        if ((digits.length() != 6 && digits.length() != 8) || !digits.matches("[0-9a-fA-F]+"))
            throw new IllegalArgumentException("Expected #rrggbb or #rrggbbaa, got ->" + text + "<-");
        float[] channels = {0, 0, 0, 1};
        for (int i = 0; i < digits.length() / 2; ++i)
            channels[i] = Integer.parseInt(digits.substring(2 * i, 2 * i + 2), 16) / 255f;
        return TweakValue.OfFloats(channels[0], channels[1], channels[2], channels[3]);
    }
}
