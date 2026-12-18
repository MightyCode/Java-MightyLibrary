package io.github.mightycode.mightylib.resources.svg;

/** How an {@code <animateMotion>} turns its target ({@code rotate}). */
public enum ESVGMotionRotate {
    /** A fixed angle ({@link SVGAnimation#motionAngle()}, 0 by default). */
    ANGLE,
    /** Along the direction of the path. */
    AUTO,
    /** Along the direction of the path, turned by 180 degrees. */
    AUTO_REVERSE
}
