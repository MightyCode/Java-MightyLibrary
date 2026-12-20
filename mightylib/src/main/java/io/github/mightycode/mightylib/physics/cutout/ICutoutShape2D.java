package io.github.mightycode.mightylib.physics.cutout;

/**
 * The shape of a {@link CutoutZone2D}, in whole physics pixels relative to the position of the zone: one run of
 * pixels per row (a shape convex along each row), which is all the collisions, the shadows and the drawing read.
 * Implemented by {@link CutoutShapes}, or by the game. Called many times per step: no allocation.
 */
public interface ICutoutShape2D {
    /**
     * Writes the box of the shape into {@code out}: left, top, width, height, in pixels relative to the position of
     * the zone (width and height more than 0).
     */
    void bounds(int[] out);

    /**
     * Writes the run of pixels of a row of the shape, shrunk by {@code inset} pixels from its edge, into
     * {@code out}: first and last pixel (both included), relative to the position of the zone.
     * @param row   row of pixels relative to the position of the zone
     * @param inset pixels removed from the edge of the shape (0 or more): 0 for the whole shape
     * @return false (out unchanged) when the row has no pixel
     */
    boolean rowSpan(int row, int inset, int[] out);
}
