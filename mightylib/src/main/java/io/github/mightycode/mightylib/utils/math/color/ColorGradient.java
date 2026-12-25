package io.github.mightycode.mightylib.utils.math.color;

import io.github.mightycode.mightylib.utils.math.FloatCurve;
import org.joml.Vector4f;

import java.util.Arrays;

/**
 * An immutable gradient of colors made of keys (a time from 0 to 1 and a color), read by linear interpolation of each
 * component between the two keys around a time, in sRGB with an alpha that is not premultiplied (as a tint): the
 * color of a particle over its life. Before the first key and after the last one, the gradient keeps their color.
 */
public final class ColorGradient {
    private static final int COMPONENTS = 4;

    private final float[] times;
    // Red, green, blue, alpha of each key
    private final float[] colors;

    private ColorGradient(float[] times, float[] colors) {
        this.times = times;
        this.colors = colors;
    }

    /** The gradient that has the same color at every time; the color is copied. */
    public static ColorGradient constant(Vector4f color) {
        return of(new float[]{0}, new Vector4f[]{color});
    }

    /** The gradient that goes from {@code from} at time 0 to {@code to} at time 1; the colors are copied. */
    public static ColorGradient linear(Vector4f from, Vector4f to) {
        return of(new float[]{0, 1}, new Vector4f[]{from, to});
    }

    /**
     * The gradient of the given keys, {@code times[i]} being the time of {@code colors[i]}; the arrays and the colors
     * are copied.
     *
     * @param times  from 0 to 1, in ascending order (two keys of the same time make a jump)
     * @param colors one color per time (red, green, blue, alpha, each finite; usually from 0 to 1)
     * @throws IllegalArgumentException when there is no key, the arrays differ in length, a time is out of 0..1 or
     *                                  below the one before it, or a component is not finite
     */
    public static ColorGradient of(float[] times, Vector4f[] colors) {
        if (times.length != colors.length)
            throw new IllegalArgumentException("A gradient needs one color per time: " + times.length + " times, "
                    + colors.length + " colors");
        FloatCurve.CheckTimes(times);
        float[] components = new float[colors.length * COMPONENTS];
        for (int i = 0; i < colors.length; ++i) {
            Vector4f color = colors[i];
            if (!color.isFinite())
                throw new IllegalArgumentException("The color of key " + i + " is not finite: " + color);
            components[i * COMPONENTS] = color.x;
            components[i * COMPONENTS + 1] = color.y;
            components[i * COMPONENTS + 2] = color.z;
            components[i * COMPONENTS + 3] = color.w;
        }
        return new ColorGradient(times.clone(), components);
    }

    /**
     * Writes the color at {@code time} (clamped to the times of the first and last keys) into {@code target} and
     * returns it; allocates nothing.
     */
    public Vector4f evaluate(float time, Vector4f target) {
        int before = FloatCurve.KeyBefore(times, time);
        int from = Math.max(before, 0) * COMPONENTS;
        if (before < 0 || before == times.length - 1)
            return target.set(colors[from], colors[from + 1], colors[from + 2], colors[from + 3]);
        float amount = (time - times[before]) / (times[before + 1] - times[before]);
        int to = from + COMPONENTS;
        return target.set(
                colors[from] + (colors[to] - colors[from]) * amount,
                colors[from + 1] + (colors[to + 1] - colors[from + 1]) * amount,
                colors[from + 2] + (colors[to + 2] - colors[from + 2]) * amount,
                colors[from + 3] + (colors[to + 3] - colors[from + 3]) * amount);
    }

    /**
     * Writes the red, green, blue and alpha at {@code time} into {@code target[offset]} to
     * {@code target[offset + 3]}, as {@link #evaluate(float, Vector4f)}; allocates nothing.
     */
    public void evaluate(float time, float[] target, int offset) {
        int before = FloatCurve.KeyBefore(times, time);
        int from = Math.max(before, 0) * COMPONENTS;
        if (before < 0 || before == times.length - 1) {
            System.arraycopy(colors, from, target, offset, COMPONENTS);
            return;
        }
        float amount = (time - times[before]) / (times[before + 1] - times[before]);
        for (int i = 0; i < COMPONENTS; ++i)
            target[offset + i] = colors[from + i] + (colors[from + COMPONENTS + i] - colors[from + i]) * amount;
    }

    /** Whether the gradient has the same color at every time. */
    public boolean isConstant() {
        for (int i = COMPONENTS; i < colors.length; ++i) {
            if (colors[i] != colors[i % COMPONENTS])
                return false;
        }
        return true;
    }

    public int keyCount() {
        return times.length;
    }

    /** The time of key {@code index}, from 0 to 1. */
    public float time(int index) {
        return times[index];
    }

    /** A copy of the color of key {@code index}. */
    public Color4f color(int index) {
        int from = index * COMPONENTS;
        return new Color4f(colors[from], colors[from + 1], colors[from + 2], colors[from + 3]);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other)
            return true;
        if (!(other instanceof ColorGradient))
            return false;
        ColorGradient gradient = (ColorGradient) other;
        return Arrays.equals(times, gradient.times) && Arrays.equals(colors, gradient.colors);
    }

    @Override
    public int hashCode() {
        return 31 * Arrays.hashCode(times) + Arrays.hashCode(colors);
    }

    @Override
    public String toString() {
        StringBuilder text = new StringBuilder("[");
        for (int i = 0; i < times.length; ++i) {
            if (i > 0)
                text.append(", ");
            text.append('[').append(times[i]).append(", ").append(color(i).toHex()).append(']');
        }
        return text.append(']').toString();
    }
}
