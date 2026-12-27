package io.github.mightycode.mightylib.options;

/** A whole number between two bounds, included ({@link Option#integer}). */
public final class IntegerType implements OptionType<Integer> {
    private final int min;
    private final int max;

    IntegerType(int min, int max) {
        if (min >= max)
            throw new IllegalArgumentException("Bounds [" + min + ", " + max + "]: min < max");
        this.min = min;
        this.max = max;
    }

    public int min() { return min; }

    public int max() { return max; }

    @Override
    public Class<Integer> valueClass() { return Integer.class; }

    @Override
    public Object write(Integer value) { return value; }

    @Override
    public Integer read(Object json) {
        if (!(json instanceof Number) || ((Number) json).doubleValue() != Math.rint(((Number) json).doubleValue()))
            throw new IllegalArgumentException("a whole number expected, not " + json);
        double value = ((Number) json).doubleValue();
        if (!(value >= min && value <= max))
            throw new IllegalArgumentException(json + " is out of " + bounds());
        return (int) value;
    }

    @Override
    public Integer constrain(Integer value, IOptionValues values) { return Math.min(max, Math.max(min, value)); }

    @Override
    public String allowed(IOptionValues values) { return bounds(); }

    private String bounds() { return min + " to " + max; }
}
