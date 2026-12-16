package io.github.mightycode.mightylib.graphics.path;

/**
 * Which points are inside a path that crosses itself or has holes (the {@code fill-rule} and {@code clip-rule} of
 * SVG).
 */
public enum EFillRule {
    /** Inside when the path winds around the point a number of times other than zero (the default). */
    NON_ZERO,
    /** Inside when a ray from the point crosses the path an odd number of times. */
    EVEN_ODD
}
