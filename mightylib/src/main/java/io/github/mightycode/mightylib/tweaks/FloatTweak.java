package io.github.mightycode.mightylib.tweaks;

/**
 * A tweakable decimal (finite), with optional bounds (the value read is kept inside them, the command refuses a value
 * out of them) and a step (for a slider). Declared by {@link Tweaks#floatValue}.
 */
public final class FloatTweak extends Tweak<FloatTweak> {
    private volatile float min = Float.NEGATIVE_INFINITY;
    private volatile float max = Float.POSITIVE_INFINITY;
    private volatile float step;

    FloatTweak(TweakKey key, float defaultValue) {
        super(key, ETweakType.FLOAT, TweakValue.OfFloats(TweakFormat.CheckFinite(defaultValue, key.id), 0, 0, 0));
    }

    /** The value of the engine of the thread, the default without engine, inside the bounds. Allocates nothing. */
    public float get() {
        float value = current().x;
        return value < min ? min : Math.min(value, max);
    }

    public float defaultValue() {
        return defaultValue.x;
    }

    /**
     * Sets the value of the engine of the thread, kept inside the bounds.
     * @throws IllegalArgumentException for NaN or an infinity
     * @throws IllegalStateException without engine on the thread
     */
    public void set(float value) {
        float finite = TweakFormat.CheckFinite(value, id());
        float bounded = finite < min ? min : Math.min(finite, max);
        if (Float.floatToIntBits(current().x) == Float.floatToIntBits(bounded))
            return;
        TweakValue slot = writable();
        slot.x = bounded;
        written(slot);
    }

    /**
     * Bounds, both included, the default inside them.
     * @throws IllegalArgumentException when min is above max, a bound is not finite or the default is outside
     */
    public FloatTweak range(float min, float max) {
        if (!Float.isFinite(min) || !Float.isFinite(max) || min > max)
            throw new IllegalArgumentException("The tweak " + id() + " takes finite bounds, min below max: got "
                    + min + ".." + max);
        if (defaultValue.x < min || defaultValue.x > max)
            throw new IllegalArgumentException("The default " + TweakFormat.Float(defaultValue.x) + " of the tweak "
                    + id() + " is outside " + TweakFormat.Float(min) + ".." + TweakFormat.Float(max));
        this.min = min;
        this.max = max;
        boundsChanged();
        return this;
    }

    /** The step of a slider, none (0) by default: a hint, the value is not rounded to it. */
    public FloatTweak step(float step) {
        if (!(step > 0) || !Float.isFinite(step))
            throw new IllegalArgumentException("The step of the tweak " + id() + " must be positive, got " + step);
        this.step = step;
        return this;
    }

    /** The minimum, {@link Float#NEGATIVE_INFINITY} without bounds. */
    public float min() {
        return min;
    }

    /** The maximum, {@link Float#POSITIVE_INFINITY} without bounds. */
    public float max() {
        return max;
    }

    /** The step of a slider, 0 when none. */
    public float step() {
        return step;
    }

    public boolean hasRange() {
        return Float.isFinite(min);
    }

    /**
     * Gives a new default to a tweak of a group, from its object (the setter of the object that the game calls): the
     * value read follows it, unless it was tweaked (the tweaked value wins until reset). The place reported in the file
     * of the changes becomes the caller outside of the engine.
     * @throws IllegalStateException for a global tweak, whose default is the one of its declaration
     */
    public FloatTweak setDefault(float value) {
        TweakFormat.CheckFinite(value, id());
        if (value < min || value > max)
            throw new IllegalArgumentException("The default " + TweakFormat.Float(value) + " of the tweak " + id()
                    + " is outside " + TweakFormat.Float(min) + ".." + TweakFormat.Float(max));
        TweakValue next = nextDefault();
        next.x = value;
        redefineDefault(next);
        return this;
    }

    @Override
    FloatTweak self() {
        return this;
    }

    @Override
    String format(TweakValue value) {
        return TweakFormat.Float(value.x);
    }

    @Override
    TweakValue parse(String text) {
        float value = TweakFormat.ParseFloat(text);
        if (value < min || value > max)
            throw new IllegalArgumentException("Expected a number between " + TweakFormat.Float(min) + " and "
                    + TweakFormat.Float(max) + ", got ->" + text + "<-");
        return TweakValue.OfFloats(value, 0, 0, 0);
    }

    @Override
    String constraintsText() {
        String range = hasRange() ? TweakFormat.Float(min) + ".." + TweakFormat.Float(max) : "";
        if (step == 0)
            return range;
        return (range.isEmpty() ? "" : range + " ") + "step " + TweakFormat.Float(step);
    }
}
