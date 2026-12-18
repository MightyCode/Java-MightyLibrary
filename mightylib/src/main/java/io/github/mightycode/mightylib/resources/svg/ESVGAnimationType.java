package io.github.mightycode.mightylib.resources.svg;

/** The element an animation of an SVG file comes from. */
public enum ESVGAnimationType {
    /** {@code <animate>}: a property or attribute interpolated between values. */
    ANIMATE,
    /** {@code <set>}: a value held while the animation is active, without interpolation. */
    SET,
    /** {@code <animateTransform>}: one transformation (translate, scale, rotate, skewX or skewY) of the target. */
    TRANSFORM,
    /** {@code <animateMotion>}: the target moved along a path, applied after its own transformation. */
    MOTION
}
