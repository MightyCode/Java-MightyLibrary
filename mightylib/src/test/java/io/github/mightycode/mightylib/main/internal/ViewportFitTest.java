package io.github.mightycode.mightylib.main.internal;

import io.github.mightycode.mightylib.main.EScaleMode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The image of the virtual scene in its window: FIT, INTEGER, its fallback, centering and the OpenGL rectangle
class ViewportFitTest {
    private static ViewportFit fit(int windowWidth, int windowHeight, int virtualWidth, int virtualHeight, EScaleMode mode) {
        return new ViewportFit().compute(windowWidth, windowHeight, virtualWidth, virtualHeight, mode);
    }

    private static void assertRect(ViewportFit fit, int x, int y, int width, int height) {
        assertEquals(x, fit.x(), "x");
        assertEquals(y, fit.y(), "y");
        assertEquals(width, fit.width(), "width");
        assertEquals(height, fit.height(), "height");
    }

    @Test
    void fitInAWiderWindowLeavesBordersOnTheSides() {
        ViewportFit fit = fit(1000, 270, 480, 270, EScaleMode.FIT);
        assertEquals(1f, fit.scale());
        assertRect(fit, 260, 0, 480, 270);
        assertFalse(fit.isInteger());
    }

    @Test
    void fitInAHigherWindowLeavesBordersAtTheTopAndTheBottom() {
        ViewportFit fit = fit(1000, 600, 480, 270, EScaleMode.FIT);
        assertEquals(1000f / 480, fit.scale(), 1e-6);
        // 270 * 1000 / 480 = 562.5 -> 562, (600 - 562) / 2 = 19
        assertRect(fit, 0, 19, 1000, 562);
        // From the bottom: 600 - 562 - 19
        assertEquals(19, fit.glY());
    }

    @Test
    void integerTakesTheLargestWholeFactor() {
        ViewportFit fit = fit(1000, 600, 480, 270, EScaleMode.INTEGER);
        assertEquals(2f, fit.scale());
        assertTrue(fit.isInteger());
        assertRect(fit, 20, 30, 960, 540);
        assertEquals(30, fit.glY());

        ViewportFit exact = fit(1440, 810, 480, 270, EScaleMode.INTEGER);
        assertEquals(3f, exact.scale());
        assertRect(exact, 0, 0, 1440, 810);
    }

    @Test
    void anOddRestIsCenteredRoundedDownAndTheOpenGLRectangleIsTheSame() {
        // 1001 - 960 = 41 -> 20 on the left; 601 - 540 = 61 -> 30 at the top, 31 at the bottom
        ViewportFit fit = fit(1001, 601, 480, 270, EScaleMode.INTEGER);
        assertRect(fit, 20, 30, 960, 540);
        assertEquals(31, fit.glY());
        assertEquals(601, fit.y() + fit.height() + fit.glY());
    }

    @Test
    void aWindowSmallerThanTheVirtualSizeFallsBackToFit() {
        ViewportFit fit = fit(400, 300, 480, 270, EScaleMode.INTEGER);
        assertFalse(fit.isInteger());
        assertEquals(400f / 480, fit.scale(), 1e-6);
        assertRect(fit, 0, 37, 400, 225);
    }

    @Test
    void aWindowOfTheVirtualSizeHasNoBorderInBothModes() {
        for (EScaleMode mode : EScaleMode.values()) {
            ViewportFit fit = fit(480, 270, 480, 270, mode);
            assertEquals(1f, fit.scale(), mode.name());
            assertRect(fit, 0, 0, 480, 270);
        }
    }

    @Test
    void theSizesAreFramebufferPixels() {
        // A HiDPI window of 1000 x 600 points has a framebuffer of 2000 x 1200: the factor follows the framebuffer
        ViewportFit fit = fit(2000, 1200, 480, 270, EScaleMode.INTEGER);
        assertEquals(4f, fit.scale());
        assertRect(fit, 40, 60, 1920, 1080);
    }

    @Test
    void windowPixelsToVirtualOnesAreUnboundedOnTheBorders() {
        ViewportFit fit = fit(1000, 600, 480, 270, EScaleMode.INTEGER);
        assertEquals(0f, fit.toVirtualX(20, 480));
        assertEquals(0f, fit.toVirtualY(30, 270));
        assertEquals(100.5f, fit.toVirtualX(20 + 201, 480));
        assertEquals(480f, fit.toVirtualX(980, 480));
        assertEquals(-5f, fit.toVirtualX(10, 480));
        assertEquals(-15f, fit.toVirtualY(0, 270));
        assertTrue(fit.contains(20, 30));
        assertTrue(fit.contains(979.5f, 569.5f));
        assertFalse(fit.contains(19.5f, 100));
        assertFalse(fit.contains(980, 100));
        assertFalse(fit.contains(100, 570));
    }

    @Test
    void anEmptyWindowKeepsAnEmptyImage() {
        ViewportFit fit = fit(0, 0, 480, 270, EScaleMode.INTEGER);
        assertRect(fit, 0, 0, 0, 0);
        assertEquals(0f, fit.toVirtualX(10, 480));
    }
}
