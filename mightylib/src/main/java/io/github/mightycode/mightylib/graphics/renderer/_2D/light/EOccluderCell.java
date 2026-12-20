package io.github.mightycode.mightylib.graphics.renderer._2D.light;

/**
 * Kind of a cell of an {@link IOccluderGrid2D}: whether it stops the light of the lights with shadows.
 */
public enum EOccluderCell {
    /** Lets the light through. */
    CLEAR,
    /** Stops the light on the whole cell. */
    OPAQUE,
    /** Stops the light only on its boxes ({@link IOccluderGrid2D#boxCount}); clear around them. */
    BOXES
}
