package io.github.mightycode.mightylib.resources.svg;

/**
 * Which points are inside a shape whose path crosses itself or has holes ({@code fill-rule}, {@code clip-rule}).
 */
public enum ESVGFillRule {
    /** Inside when the path winds around the point a number of times other than zero (the default). */
    NON_ZERO,
    /** Inside when a ray from the point crosses the path an odd number of times. */
    EVEN_ODD
}
