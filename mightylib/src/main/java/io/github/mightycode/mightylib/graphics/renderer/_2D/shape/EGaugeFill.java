package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

/**
 * Where the filled part of a {@link GaugeRenderer} starts, and where it goes when its value grows.
 */
public enum EGaugeFill {
    LEFT_TO_RIGHT,
    RIGHT_TO_LEFT,
    BOTTOM_TO_TOP,
    TOP_TO_BOTTOM,
    /** Around the center, from the middle of the top side: an eighth goes to the corner whatever the size. */
    CLOCKWISE,
    /** As CLOCKWISE, the other way round. */
    COUNTER_CLOCKWISE
}
