package io.github.mightycode.mightylib.options;

/** A number between two bounds, by steps from the lowest one ({@link Option#range}). */
public final class RangeType implements OptionType<Float> {
    private final float min;
    private final float max;
    private final float step;

    RangeType(float min, float max, float step) {
        if (!Float.isFinite(min) || !Float.isFinite(max) || min >= max)
            throw new IllegalArgumentException("Bounds [" + min + ", " + max + "]: finite numbers, min < max");
        if (!Float.isFinite(step) || step < 0 || step > max - min)
            throw new IllegalArgumentException("Step " + step + ": from 0 (any number) to max - min");
        this.min = min;
        this.max = max;
        this.step = step;
    }

    public float min() { return min; }

    public float max() { return max; }

    /** The distance between two values, 0 when any number is allowed. */
    public float step() { return step; }

    /** A value from 0 to 1 as a percentage ("35 %"), for {@link Option#valueText}. */
    public static String Percent(Float value) { return Math.round(value * 100) + " %"; }

    @Override
    public Class<Float> valueClass() { return Float.class; }

    @Override
    public Object write(Float value) { return value; }

    /** Refused out of the bounds; between two steps, the nearest one. */
    @Override
    public Float read(Object json) {
        if (!(json instanceof Number))
            throw new IllegalArgumentException("a number expected, not " + json);
        float value = ((Number) json).floatValue();
        if (!(value >= min && value <= max))
            throw new IllegalArgumentException(json + " is out of " + bounds());
        return nearest(value);
    }

    @Override
    public Float constrain(Float value, IOptionValues values) {
        return value.isNaN() ? null : nearest(value);
    }

    private float nearest(float value) {
        float nearest = value;
        if (step > 0 && value > min && value < max) {
            // In decimal, so that the steps of 0.05 from 0 give 0.35 and not 0.35000002
            double exactMin = decimal(min);
            double exactStep = decimal(step);
            nearest = (float) (exactMin + Math.rint((decimal(value) - exactMin) / exactStep) * exactStep);
            // The last step may be shorter than the others
            if (max - value < Math.abs(value - nearest))
                nearest = max;
        }
        // + 0: never -0, which is not equal to 0 once boxed
        return Math.min(max, Math.max(min, nearest)) + 0f;
    }

    private static double decimal(float value) {
        return Double.parseDouble(Float.toString(value));
    }

    @Override
    public String allowed(IOptionValues values) { return bounds(); }

    private String bounds() {
        return min + " to " + max + (step > 0 ? ", step " + step : "");
    }
}
