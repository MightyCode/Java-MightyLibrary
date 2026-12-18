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
    DISPLAY(1, false),
    /** {@code stroke-width}, in user units of the target. */
    STROKE_WIDTH(1, true),
    /**
     * {@code stroke-dasharray}: a list of dash and gap lengths in user units of the target, of any even length by
     * value ({@link SVGAnimation#valueLength(int)}; 0 for none), an odd list written twice.
     */
    STROKE_DASHARRAY(0, true),
    /**
     * The path of a shape, {@code d} of a {@code <path>} or {@code points} of a {@code <polyline>} or
     * {@code <polygon>}: one path by value ({@link SVGAnimation#pathValue(int)}), no float.
     */
    PATH(0, false),
    /** {@code cx} of a circle, an ellipse or a radial gradient, in user units (or fractions of the box). */
    CX(1, false),
    /** {@code cy}, as {@link #CX}. */
    CY(1, false),
    /** {@code r} of a circle or a radial gradient. */
    R(1, false),
    /** {@code rx} of a rectangle or an ellipse; NaN for auto. */
    RX(1, false),
    /** {@code ry}, as {@link #RX}. */
    RY(1, false),
    /** {@code x} of a rectangle. */
    X(1, false),
    /** {@code y} of a rectangle. */
    Y(1, false),
    /** {@code width} of a rectangle. */
    WIDTH(1, false),
    /** {@code height} of a rectangle. */
    HEIGHT(1, false),
    /** {@code x1} of a line or a linear gradient. */
    X1(1, false),
    /** {@code y1}, as {@link #X1}. */
    Y1(1, false),
    /** {@code x2}, as {@link #X1}. */
    X2(1, false),
    /** {@code y2}, as {@link #X1}. */
    Y2(1, false),
    /** {@code fx} of a radial gradient. */
    FX(1, false),
    /** {@code fy} of a radial gradient. */
    FY(1, false),
    /** {@code gradientTransform}, by {@code <animateTransform>}: 3 floats by value, as {@link #TRANSFORM}. */
    GRADIENT_TRANSFORM(3, false),
    /** {@code stop-color} of a gradient stop: 4 floats by value, as {@link #FILL} (never none). */
    STOP_COLOR(4, false),
    /** {@code stop-opacity} of a gradient stop, from 0 to 1. */
    STOP_OPACITY(1, false),
    /** {@code offset} of a gradient stop, from 0 to 1. */
    STOP_OFFSET(1, false);

    private final int stride;
    private final boolean inherited;

    ESVGAnimatedAttribute(int stride, boolean inherited) {
        this.stride = stride;
        this.inherited = inherited;
    }

    /** Number of floats of each value; 0 when it depends on the value (a list of dashes) or has none (a path). */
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

    /**
     * True for a length of a basic shape or of a gradient ({@code cx} to {@code fy}); {@link #geometryIndex()} is
     * then its place among them.
     */
    public boolean geometry() {
        return ordinal() >= CX.ordinal() && ordinal() <= FY.ordinal();
    }

    /** Place of a {@link #geometry()} attribute in their order ({@code cx} is 0), -1 for the others. */
    public int geometryIndex() {
        return geometry() ? ordinal() - CX.ordinal() : -1;
    }

    /** True for the attributes of a gradient stop ({@code stop-color}, {@code stop-opacity}, {@code offset}). */
    public boolean ofStop() {
        return this == STOP_COLOR || this == STOP_OPACITY || this == STOP_OFFSET;
    }
}
