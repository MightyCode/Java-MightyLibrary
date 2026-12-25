package io.github.mightycode.mightylib.utils.math;

import java.util.Arrays;

/**
 * An immutable curve of floats made of keys (a time from 0 to 1 and a value), read by linear interpolation between
 * the two keys around a time: the size or the opacity of a particle over its life. Before the first key and after the
 * last one, the curve keeps their value.
 */
public final class FloatCurve {
    private final float[] times;
    private final float[] values;

    private FloatCurve(float[] times, float[] values) {
        this.times = times;
        this.values = values;
    }

    /** The curve that has the same value at every time. */
    public static FloatCurve constant(float value) {
        return of(new float[]{0}, new float[]{value});
    }

    /** The curve that goes in a straight line from {@code from} at time 0 to {@code to} at time 1. */
    public static FloatCurve linear(float from, float to) {
        return of(new float[]{0, 1}, new float[]{from, to});
    }

    /**
     * The curve of the given keys, {@code times[i]} being the time of {@code values[i]}; the arrays are copied.
     *
     * @param times  from 0 to 1, in ascending order (two keys of the same time make a jump)
     * @param values one finite value per time
     * @throws IllegalArgumentException when there is no key, the arrays differ in length, a time is out of 0..1 or
     *                                  below the one before it, or a value is not finite
     */
    public static FloatCurve of(float[] times, float[] values) {
        if (times.length != values.length)
            throw new IllegalArgumentException("A curve needs one value per time: " + times.length + " times, "
                    + values.length + " values");
        CheckTimes(times);
        for (float value : values) {
            if (!Float.isFinite(value))
                throw new IllegalArgumentException("A value of a curve is not finite: " + value);
        }
        return new FloatCurve(times.clone(), values.clone());
    }

    /**
     * Checks the times of the keys of a curve or of a gradient: at least one, each from 0 to 1, in ascending order.
     *
     * @throws IllegalArgumentException when they are not
     */
    public static void CheckTimes(float[] times) {
        if (times.length == 0)
            throw new IllegalArgumentException("A curve needs at least one key");
        for (int i = 0; i < times.length; ++i) {
            // Written so that NaN is refused
            if (!(times[i] >= 0 && times[i] <= 1))
                throw new IllegalArgumentException("The time of key " + i + " is out of 0..1: " + times[i]);
            if (i > 0 && times[i] < times[i - 1])
                throw new IllegalArgumentException("The time of key " + i + " (" + times[i]
                        + ") is below the one before it (" + times[i - 1] + "): keys go in ascending order");
        }
    }

    /**
     * The index of the last key whose time is at or below {@code time}, or -1 when {@code time} is before the first
     * key; allocates nothing.
     *
     * @param times the times of the keys, in ascending order
     */
    public static int KeyBefore(float[] times, float time) {
        int key = -1;
        // A handful of keys: a linear search beats a binary one
        while (key + 1 < times.length && times[key + 1] <= time)
            ++key;
        return key;
    }

    /** The value at {@code time} (clamped to the times of the first and last keys); allocates nothing. */
    public float evaluate(float time) {
        float[] times = this.times;
        if (times.length == 1)
            return values[0];
        int before = KeyBefore(times, time);
        if (before < 0)
            return values[0];
        if (before == times.length - 1)
            return values[before];
        float span = times[before + 1] - times[before];
        float amount = (time - times[before]) / span;
        return values[before] + (values[before + 1] - values[before]) * amount;
    }

    /** Whether the curve has the same value at every time. */
    public boolean isConstant() {
        for (int i = 1; i < values.length; ++i) {
            if (values[i] != values[0])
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

    public float value(int index) {
        return values[index];
    }

    @Override
    public boolean equals(Object other) {
        if (this == other)
            return true;
        if (!(other instanceof FloatCurve))
            return false;
        FloatCurve curve = (FloatCurve) other;
        return Arrays.equals(times, curve.times) && Arrays.equals(values, curve.values);
    }

    @Override
    public int hashCode() {
        return 31 * Arrays.hashCode(times) + Arrays.hashCode(values);
    }

    @Override
    public String toString() {
        StringBuilder text = new StringBuilder("[");
        for (int i = 0; i < times.length; ++i) {
            if (i > 0)
                text.append(", ");
            text.append('[').append(times[i]).append(", ").append(values[i]).append(']');
        }
        return text.append(']').toString();
    }
}
