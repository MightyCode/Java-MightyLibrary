package io.github.mightycode.mightylib.physics.cutout.internal;

/**
 * The units of the game turned into the pixels of the zones, the same for a set and for a zone carried by an entity:
 * a point by the pixel under it, a box like {@code ArcadeWorld2D.fits}.
 */
public final class CutoutPixels {
    private CutoutPixels() {
    }

    /**
     * The pixel under a coordinate, rounded down.
     * @throws IllegalArgumentException out of the {@code int} pixels (not finite included)
     */
    public static int FloorPixel(float units, float pixelsPerUnit) {
        double pixel = Math.floor((double) (units * pixelsPerUnit));
        if (!(pixel >= Integer.MIN_VALUE && pixel <= Integer.MAX_VALUE))
            throw new IllegalArgumentException("Point out of the pixels: " + units + " units");
        return (int) pixel;
    }

    /**
     * Writes into {@code out} the box in pixels (left, top, width, height) of a box in units: position and size
     * rounded each, at least one pixel, as the arcade world does.
     * @throws IllegalArgumentException if the position is not finite, a side is below one pixel or the box goes out
     *                                  of the pixels of a body (an {@code int})
     */
    public static void RoundBox(float x, float y, float width, float height, float pixelsPerUnit, int[] out) {
        // Multiplied in float as the world does: the same pixels for the same units
        float pixelX = x * pixelsPerUnit;
        float pixelY = y * pixelsPerUnit;
        float pixelWidth = width * pixelsPerUnit;
        float pixelHeight = height * pixelsPerUnit;
        if (!Float.isFinite(pixelX) || !Float.isFinite(pixelY))
            throw new IllegalArgumentException("Position not finite: " + x + ", " + y);
        if (!(pixelWidth >= 0.5f) || !(pixelHeight >= 0.5f) || Float.isInfinite(pixelWidth)
                || Float.isInfinite(pixelHeight))
            throw new IllegalArgumentException("A box is at least one pixel wide and high, got " + width + " x "
                    + height + " units (" + pixelsPerUnit + " pixels per unit)");

        long left = Math.round((double) pixelX);
        long top = Math.round((double) pixelY);
        long right = left + Math.round((double) pixelWidth);
        long bottom = top + Math.round((double) pixelHeight);
        if (left < Integer.MIN_VALUE || top < Integer.MIN_VALUE || right > Integer.MAX_VALUE
                || bottom > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Box out of the pixels of a body: " + x + ", " + y + ", " + width
                    + " x " + height + " units (" + pixelsPerUnit + " pixels per unit)");
        out[0] = (int) left;
        out[1] = (int) top;
        out[2] = (int) (right - left);
        out[3] = (int) (bottom - top);
    }
}
