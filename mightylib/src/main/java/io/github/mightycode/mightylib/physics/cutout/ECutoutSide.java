package io.github.mightycode.mightylib.physics.cutout;

/**
 * The side of the cutout zones where the matter of a layer is kept, the same for its collisions, its shadows and its
 * drawing.
 */
public enum ECutoutSide {
    /** The matter stays outside the zones: the zones dig holes into it (a hollow wall). */
    OUTSIDE,
    /** The matter exists only inside the zones (a bridge that a zone makes appear). */
    INSIDE
}
