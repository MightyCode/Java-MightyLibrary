package io.github.mightycode.mightylib.test;

import java.nio.ByteBuffer;

/**
 * A drawing captured offscreen by SceneRunner.captureDrawing: its colors and its alpha (defined in a framebuffer,
 * unlike in a window), rows from the top, and the background it was drawn on. Immutable.
 */
public final class CapturedDrawing {
    /** The background of SceneRunner.captureDrawing(Runnable), opaque: 0xRRGGBB. */
    public static final int DEFAULT_BACKGROUND = 0x334D66;

    // A channel within this difference of the background is the background (rounding of the clear color)
    private static final int BACKGROUND_DIFFERENCE = 2;

    private final CapturedImage image;
    private final CapturedImage alpha;
    private final int background;

    private CapturedDrawing(CapturedImage image, CapturedImage alpha, int background) {
        this.image = image;
        this.alpha = alpha;
        this.background = background;
    }

    // Pixels read by glReadPixels (RGBA, rows from the bottom)
    static CapturedDrawing ofGLPixels(int width, int height, ByteBuffer pixels, int background) {
        return new CapturedDrawing(CapturedImage.ofGLPixels(width, height, pixels),
                CapturedImage.alphaOfGLPixels(width, height, pixels), background & 0xFFFFFF);
    }

    public int width() {
        return image.width();
    }

    public int height() {
        return image.height();
    }

    /** The colors (0xRRGGBB), rows from the top. */
    public CapturedImage image() {
        return image;
    }

    /** The alpha as a grey image: a draw that writes a wrong alpha shows here. */
    public CapturedImage alpha() {
        return alpha;
    }

    /** The background the drawing was done on (0xRRGGBB, opaque). */
    public int background() {
        return background;
    }

    /** The pixels whose color is not the background's (a channel differs by more than 2). */
    public int drawnPixels() {
        int drawn = 0;
        for (int y = 0; y < image.height(); ++y) {
            for (int x = 0; x < image.width(); ++x) {
                int rgb = image.rgb(x, y);
                for (int shift = 0; shift <= 16; shift += 8) {
                    if (Math.abs(((rgb >> shift) & 0xFF) - ((background >> shift) & 0xFF)) > BACKGROUND_DIFFERENCE) {
                        ++drawn;
                        break;
                    }
                }
            }
        }
        return drawn;
    }

    /**
     * The colors and the alpha of this drawing within the tolerance of the expected ones.
     * @return the comparison of the colors (ImageComparison.describe for a report)
     * @throws AssertionError if the colors or the alpha differ beyond the tolerance (ImageComparison.assertMatches)
     */
    public ImageComparison assertMatches(CapturedDrawing expected, ImageTolerance tolerance, String what) {
        ImageComparison colors = ImageComparison.compare(expected.image, image, tolerance);
        colors.assertMatches(what);
        ImageComparison.compare(expected.alpha, alpha, tolerance).assertMatches(what + ", alpha");
        return colors;
    }

    @Override
    public String toString() {
        return "CapturedDrawing " + width() + "x" + height() + " on #" + String.format("%06X", background);
    }
}
