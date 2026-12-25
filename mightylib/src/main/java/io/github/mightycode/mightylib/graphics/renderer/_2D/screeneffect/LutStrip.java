package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.resources.ResourceException;

import java.awt.image.BufferedImage;

/**
 * The layout of a color lookup table (LUT) in a 2D texture: N slices of N x N pixels side by side, N read from the
 * height (256 x 16, 1024 x 32...). In a slice, red grows to the right and green downwards; blue grows from one slice
 * to the next. The table maps sRGB encoded colors to sRGB encoded colors: it is made by grading, in an image editor,
 * a capture of the game together with the neutral strip, and declared with "colorSpace": "linear" and
 * "qualityType": "linear" in textures.json (its values are data, never decoded).
 */
public final class LutStrip {
    /** The size of the neutral strip of the engine (EngineResources.NEUTRAL_LUT): 256 x 16 pixels. */
    public static final int NEUTRAL_SIZE = 16;

    private LutStrip() {}

    /**
     * The size N of the table held by an image of this size in pixels.
     * @throws ResourceException when the image is not N slices of N x N pixels, or holds less than 2 slices
     */
    public static int SizeOf(int width, int height) {
        if (height < 2 || width != height * height)
            throw new ResourceException("a color lookup table is a strip of N slices of N x N pixels (256 x 16, "
                    + "1024 x 32...), not an image of " + width + " x " + height);
        return height;
    }

    /**
     * The neutral table of this size (2 to 64), which changes no color: the strip to grade in an image editor.
     * A new image of size * size by size pixels.
     */
    public static BufferedImage Neutral(int size) {
        if (size < 2 || size > 64)
            throw new IllegalArgumentException("The size of a color lookup table is 2 to 64: " + size);

        BufferedImage image = new BufferedImage(size * size, size, BufferedImage.TYPE_INT_ARGB);
        float last = size - 1f;
        for (int blue = 0; blue < size; ++blue) {
            for (int green = 0; green < size; ++green) {
                for (int red = 0; red < size; ++red) {
                    int argb = 0xFF000000 | (Math.round(red / last * 255f) << 16)
                            | (Math.round(green / last * 255f) << 8) | Math.round(blue / last * 255f);
                    image.setRGB(blue * size + red, green, argb);
                }
            }
        }
        return image;
    }
}
