package io.github.mightycode.mightylib.graphics.path;

/**
 * Levels of detail of a flattened path: the scale on screen (pixels per unit of the path) rounded up to a power of 2,
 * so that a continuous zoom flattens the path again only when the scale crosses a power of 2, and the tolerance of
 * each level, a quarter of a pixel at the scale of the level. A path flattened for its level stays within a quarter
 * of a pixel of its curves on screen.
 */
public final class PathDetail {
    /** Greatest distance on screen, in pixels, between a curve and its flattened polyline. */
    public static final float PIXEL_TOLERANCE = 0.25f;
    /** Lowest level: a scale of 2^-60 or less. */
    public static final int MIN_LEVEL = -60;
    /** Highest level: a scale of 2^60. */
    public static final int MAX_LEVEL = 60;

    private PathDetail() {}

    /**
     * The level of a scale: the smallest integer L such that 2^L is at least the scale, within
     * [{@link #MIN_LEVEL}, {@link #MAX_LEVEL}]; {@link #MIN_LEVEL} for a scale of 0 or less.
     *
     * @param scale pixels on screen per unit of the path
     * @throws IllegalArgumentException for NaN
     */
    public static int level(float scale) {
        if (Float.isNaN(scale))
            throw new IllegalArgumentException("The scale of a path can't be NaN");
        if (scale <= 0)
            return MIN_LEVEL;
        if (Float.isInfinite(scale))
            return MAX_LEVEL;
        int exponent = Math.getExponent(scale);
        int level = scale == Math.scalb(1f, exponent) ? exponent : exponent + 1;
        return Math.max(MIN_LEVEL, Math.min(MAX_LEVEL, level));
    }

    /**
     * The tolerance of a level in units of the path: {@link #PIXEL_TOLERANCE} divided by 2^level, a quarter of a
     * pixel or less at every scale of the level.
     */
    public static float tolerance(int level) {
        int clamped = Math.max(MIN_LEVEL, Math.min(MAX_LEVEL, level));
        return Math.scalb(PIXEL_TOLERANCE, -clamped);
    }
}
