package io.github.mightycode.mightylib.tweaks;

/**
 * A tweakable integer, with optional bounds (the value read is kept inside them, the command refuses a value out of
 * them) and a step (for a slider). Declared by {@link Tweaks#intValue}.
 */
public final class IntTweak extends Tweak<IntTweak> {
    private volatile int min = Integer.MIN_VALUE;
    private volatile int max = Integer.MAX_VALUE;
    private volatile int step = 1;

    IntTweak(TweakKey key, int defaultValue) {
        super(key, ETweakType.INT, TweakValue.OfInt(defaultValue));
    }

    /** The value of the engine of the thread, the default without engine, inside the bounds. Allocates nothing. */
    public int get() {
        int value = current().i;
        return value < min ? min : Math.min(value, max);
    }

    public int defaultValue() {
        return defaultValue.i;
    }

    /**
     * Sets the value of the engine of the thread, kept inside the bounds.
     * @throws IllegalStateException without engine on the thread
     */
    public void set(int value) {
        int bounded = value < min ? min : Math.min(value, max);
        if (current().i == bounded)
            return;
        TweakValue slot = writable();
        slot.i = bounded;
        written(slot);
    }

    /**
     * Bounds, both included, the default inside them.
     * @throws IllegalArgumentException when min is above max or the default is outside
     */
    public IntTweak range(int min, int max) {
        if (min > max)
            throw new IllegalArgumentException("The tweak " + id() + " has a minimum " + min + " above its maximum " + max);
        if (defaultValue.i < min || defaultValue.i > max)
            throw new IllegalArgumentException("The default " + defaultValue.i + " of the tweak " + id()
                    + " is outside " + min + ".." + max);
        this.min = min;
        this.max = max;
        boundsChanged();
        return this;
    }

    /** The step of a slider, 1 by default: a hint, the value is not rounded to it. */
    public IntTweak step(int step) {
        if (step <= 0)
            throw new IllegalArgumentException("The step of the tweak " + id() + " must be positive, got " + step);
        this.step = step;
        return this;
    }

    public int min() {
        return min;
    }

    public int max() {
        return max;
    }

    public int step() {
        return step;
    }

    public boolean hasRange() {
        return min != Integer.MIN_VALUE || max != Integer.MAX_VALUE;
    }

    /**
     * Gives a new default to a tweak of a group, from its object (the setter of the object that the game calls): the
     * value read follows it, unless it was tweaked (the tweaked value wins until reset). The place reported in the file
     * of the changes becomes the caller outside of the engine.
     * @throws IllegalStateException for a global tweak, whose default is the one of its declaration
     */
    public IntTweak setDefault(int value) {
        if (value < min || value > max)
            throw new IllegalArgumentException("The default " + value + " of the tweak " + id() + " is outside "
                    + min + ".." + max);
        TweakValue next = nextDefault();
        next.i = value;
        redefineDefault(next);
        return this;
    }

    @Override
    IntTweak self() {
        return this;
    }

    @Override
    String format(TweakValue value) {
        return Integer.toString(value.i);
    }

    @Override
    TweakValue parse(String text) {
        int value = TweakFormat.ParseInt(text);
        if (value < min || value > max)
            throw new IllegalArgumentException("Expected an integer between " + min + " and " + max + ", got ->"
                    + text + "<-");
        return TweakValue.OfInt(value);
    }

    @Override
    String constraintsText() {
        String range = hasRange() ? min + ".." + max : "";
        if (step == 1)
            return range;
        return (range.isEmpty() ? "" : range + " ") + "step " + step;
    }
}
