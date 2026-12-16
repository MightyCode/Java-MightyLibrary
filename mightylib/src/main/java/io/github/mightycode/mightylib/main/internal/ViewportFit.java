package io.github.mightycode.mightylib.main.internal;

import io.github.mightycode.mightylib.main.EScaleMode;

/**
 * Where the virtual scene of a window is drawn in it: the only computation of the image rectangle, used by the final
 * pass, the mouse and the debug drawings. Pure, without GL. Sizes in framebuffer pixels; the rectangle is kept with
 * its origin at the top left (mouse, screenshots), glY gives the one of OpenGL (bottom left).
 */
public final class ViewportFit {
    private float scale = 1;
    private int x, y, width, height;
    private int windowHeight;
    private boolean integer;

    /**
     * Computes the image of a virtual size in a window. INTEGER: the largest whole factor k with k * virtual size in
     * the window on both axes; none (a smaller window): FIT. Centered, offsets rounded down.
     */
    public ViewportFit compute(int windowWidth, int windowHeight, int virtualWidth, int virtualHeight, EScaleMode mode) {
        this.windowHeight = windowHeight;
        integer = false;

        if (windowWidth <= 0 || windowHeight <= 0 || virtualWidth <= 0 || virtualHeight <= 0) {
            scale = 1;
            set(0, 0, Math.max(0, windowWidth), Math.max(0, windowHeight));
            return this;
        }

        if (mode == EScaleMode.INTEGER) {
            int factor = Math.min(windowWidth / virtualWidth, windowHeight / virtualHeight);
            if (factor >= 1) {
                scale = factor;
                integer = true;
                int w = virtualWidth * factor, h = virtualHeight * factor;
                set((windowWidth - w) / 2, (windowHeight - h) / 2, w, h);
                return this;
            }
        }

        // The window ratio against the virtual one; the other side in whole pixels, rounded down
        if ((long) virtualWidth * windowHeight > (long) windowWidth * virtualHeight) {
            scale = (float) windowWidth / virtualWidth;
            int h = (int) ((long) virtualHeight * windowWidth / virtualWidth);
            set(0, (windowHeight - h) / 2, windowWidth, h);
        } else {
            scale = (float) windowHeight / virtualHeight;
            int w = (int) ((long) virtualWidth * windowHeight / virtualHeight);
            set((windowWidth - w) / 2, 0, w, windowHeight);
        }
        return this;
    }

    private void set(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    /** Window pixels per virtual pixel: whole when the INTEGER mode found a factor. */
    public float scale() { return scale; }

    /** True when the image is scaled by a whole factor (INTEGER mode, not its FIT fallback). */
    public boolean isInteger() { return integer; }

    // Left of the image
    public int x() { return x; }

    // Top of the image, from the top of the window
    public int y() { return y; }

    // Bottom of the image, from the bottom of the window (glViewport)
    public int glY() { return windowHeight - height - y; }

    public int width() { return width; }

    public int height() { return height; }

    /** A position in window pixels (origin at the top left) is on the image. */
    public boolean contains(float windowX, float windowY) {
        return windowX >= x && windowX < x + width && windowY >= y && windowY < y + height;
    }

    /** Window pixels to virtual pixels, unbounded: negative or beyond the virtual size on the borders. */
    public float toVirtualX(float windowX, int virtualWidth) {
        return width == 0 ? 0 : (windowX - x) * virtualWidth / width;
    }

    public float toVirtualY(float windowY, int virtualHeight) {
        return height == 0 ? 0 : (windowY - y) * virtualHeight / height;
    }
}
