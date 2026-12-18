package io.github.mightycode.mightylib.resources.svg;

/**
 * The attribute or property an animation of an SVG file changes, among those supported, with the number of floats
 * of each of its values ({@link SVGAnimation#value(int, int)}).
 */
public enum ESVGAnimatedAttribute {
    /** {@code transform}, by {@code <animateTransform>}: 3 floats by value (see {@link ESVGTransformType}). */
    TRANSFORM(3, false),
    /** The motion of {@code <animateMotion>}: 2 floats by value, a point (x, y) in user units of the target. */
    MOTION(2, false),
    /** {@code opacity}, from 0 to 1. */
    OPACITY(1, false),
    /** {@code fill-opacity}, from 0 to 1. */
    FILL_OPACITY(1, true),
    /** {@code stroke-opacity}, from 0 to 1. */
    STROKE_OPACITY(1, true),
    /** {@code fill}: 4 floats by value, red, green, blue and alpha from 0 to 1 (sRGB, straight); NaN for none. */
    FILL(4, true),
    /** {@code stroke}: as {@link #FILL}. */
    STROKE(4, true),
    /** {@code stroke-dashoffset}, in user units of the target. */
    STROKE_DASHOFFSET(1, true),
    /** {@code visibility}: 1 for visible, 0 for hidden (or collapse); never interpolated. */
    VISIBILITY(1, true),
    /** {@code display}: 1 for drawn, 0 for none; never interpolated. */
    DISPLAY(1, false);

    private final int stride;
    private final boolean inherited;

    ESVGAnimatedAttribute(int stride, boolean inherited) {
        this.stride = stride;
        this.inherited = inherited;
    }

    /** Number of floats of each value. */
    public int stride() {
        return stride;
    }

    /**
     * True for an inherited property: animated on a group, it changes the descendants that inherit it, not those
     * that declare it ({@link SVGStyle#declares(ESVGAnimatedAttribute)}).
     */
    public boolean inherited() {
        return inherited;
    }

    /** True for the attributes whose values are never interpolated (visibility, display). */
    public boolean discreteOnly() {
        return this == VISIBILITY || this == DISPLAY;
    }
}
