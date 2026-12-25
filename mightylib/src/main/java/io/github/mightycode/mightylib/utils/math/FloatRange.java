package io.github.mightycode.mightylib.utils.math;

import java.util.Random;

/**
 * An immutable range of floats, from a least to a greatest value (both included), from which a value is drawn at
 * random: the lifetime of a particle, a speed, a size. A range of one value always gives that value.
 */
public final class FloatRange {
    private final float min;
    private final float max;

    private FloatRange(float min, float max) {
        if (!Float.isFinite(min) || !Float.isFinite(max))
            throw new IllegalArgumentException("A range needs finite bounds: " + min + ", " + max);
        if (min > max)
            throw new IllegalArgumentException("The least value of a range is above its greatest: " + min + " > "
                    + max);
        this.min = min;
        this.max = max;
    }

    /**
     * The range of a single value.
     *
     * @throws IllegalArgumentException when the value is not finite
     */
    public static FloatRange of(float value) {
        return new FloatRange(value, value);
    }

    /**
     * The range from {@code min} to {@code max}.
     *
     * @throws IllegalArgumentException when a bound is not finite or {@code min} is above {@code max}
     */
    public static FloatRange of(float min, float max) {
        return new FloatRange(min, max);
    }

    public float min() {
        return min;
    }

    public float max() {
        return max;
    }

    /** Whether the range holds a single value: {@link #pick(Random)} then draws nothing from the generator. */
    public boolean isFixed() {
        return min == max;
    }

    /** A value of the range drawn from {@code random}; allocates nothing. */
    public float pick(Random random) {
        if (min == max)
            return min;
        return min + (max - min) * random.nextFloat();
    }

    /**
     * The value at {@code amount} of the way from the least (0) to the greatest (1) value; {@code amount} is clamped
     * to 0..1.
     */
    public float lerp(float amount) {
        if (amount <= 0)
            return min;
        if (amount >= 1)
            return max;
        return min + (max - min) * amount;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other)
            return true;
        if (!(other instanceof FloatRange))
            return false;
        FloatRange range = (FloatRange) other;
        return Float.compare(min, range.min) == 0 && Float.compare(max, range.max) == 0;
    }

    @Override
    public int hashCode() {
        return 31 * Float.hashCode(min) + Float.hashCode(max);
    }

    @Override
    public String toString() {
        return min == max ? Float.toString(min) : "[" + min + ", " + max + "]";
    }
}
