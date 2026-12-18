package io.github.mightycode.mightylib.resources.svg;

/** How an animation of an SVG file goes from one value to the next ({@code calcMode}). */
public enum ESVGCalcMode {
    /** Each value held for its interval, no interpolation. */
    DISCRETE,
    /** Linear interpolation, each interval taking the same time unless {@code keyTimes} says otherwise. */
    LINEAR,
    /** Linear interpolation at a constant speed: each interval takes a time in proportion to its distance. */
    PACED,
    /** Each interval eased by the cubic Bézier curve of its {@code keySplines}. */
    SPLINE
}
