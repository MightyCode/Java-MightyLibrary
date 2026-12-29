package io.github.mightycode.mightylib.replay;

/**
 * The hash of a state, to compare two runs tick by tick: the same values in the same order give the same hash. Every
 * bit of a number counts, a float that differs by its last digit included.
 */
public final class StateHash {
    private static final long BASIS = 0xCBF29CE484222325L;
    private static final long STEP = 0x9E3779B97F4A7C15L;

    private long state = BASIS;

    public StateHash add(long value) {
        long mixed = (state ^ value) * STEP;
        state = mixed ^ (mixed >>> 32);
        return this;
    }

    public StateHash add(int value) { return add((long) value); }

    public StateHash add(boolean value) { return add(value ? 1L : 0L); }

    public StateHash add(float value) { return add((long) Float.floatToIntBits(value)); }

    public StateHash add(double value) { return add(Double.doubleToLongBits(value)); }

    /** A null text is a value too. */
    public StateHash add(String value) {
        if (value == null)
            return add(-1L);
        add((long) value.length());
        for (int i = 0; i < value.length(); ++i)
            add((long) value.charAt(i));
        return this;
    }

    /** By its name: its place among the others may change without changing the game. A null value is one too. */
    public StateHash add(Enum<?> value) { return add(value == null ? null : value.name()); }

    /** The hash of what was added so far. */
    public int value() { return (int) (state ^ (state >>> 32)); }
}
