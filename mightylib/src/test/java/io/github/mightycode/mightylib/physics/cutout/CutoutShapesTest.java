package io.github.mightycode.mightylib.physics.cutout;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The pixels of the shapes of the engine: one run per row, equal to the rule written pixel by pixel
class CutoutShapesTest {
    // The rule of the circle, pixel by pixel (relative to the corner of pixels at the center)
    static boolean inCircle(int radius, int px, int py) {
        long dx = 2L * px + 1;
        long dy = 2L * py + 1;
        return dx * dx + dy * dy <= 4L * radius * radius;
    }

    private static int count(ICutoutShape2D shape, int inset) {
        int[] bounds = new int[4];
        int[] span = new int[2];
        shape.bounds(bounds);
        int pixels = 0;
        for (int row = bounds[1]; row < bounds[1] + bounds[3]; ++row) {
            if (shape.rowSpan(row, inset, span))
                pixels += span[1] - span[0] + 1;
        }
        return pixels;
    }

    @Test
    void smallCirclesCountTheirPixels() {
        assertEquals(4, count(CutoutShapes.circle(1), 0));
        assertEquals(12, count(CutoutShapes.circle(2), 0));
        assertEquals(32, count(CutoutShapes.circle(3), 0));
        assertEquals(52, count(CutoutShapes.circle(4), 0));
    }

    @Test
    void circleRunsAreTheRule() {
        int[] span = new int[2];
        for (int radius = 1; radius <= 40; ++radius) {
            ICutoutShape2D circle = CutoutShapes.circle(radius);
            int[] bounds = new int[4];
            circle.bounds(bounds);
            assertArrayEquals(new int[]{-radius, -radius, 2 * radius, 2 * radius}, bounds);
            for (int row = -radius - 2; row <= radius + 2; ++row) {
                boolean any = circle.rowSpan(row, 0, span);
                for (int px = -radius - 2; px <= radius + 2; ++px) {
                    boolean inRun = any && px >= span[0] && px <= span[1];
                    assertEquals(inCircle(radius, px, row), inRun, "radius " + radius + ", pixel " + px + ", " + row);
                }
            }
        }
    }

    @Test
    void circleIsSymmetric() {
        int[] span = new int[2];
        int[] mirror = new int[2];
        ICutoutShape2D circle = CutoutShapes.circle(13);
        for (int row = -13; row < 13; ++row) {
            assertTrue(circle.rowSpan(row, 0, span));
            assertTrue(circle.rowSpan(-row - 1, 0, mirror), "top and bottom");
            assertArrayEquals(span, mirror);
            assertEquals(-span[0] - 1, span[1], "left and right");
        }
    }

    @Test
    void shrunkCircleIsASmallerCircle() {
        int[] span = new int[2];
        int[] smaller = new int[2];
        ICutoutShape2D circle = CutoutShapes.circle(20);
        for (int inset = 0; inset < 20; ++inset) {
            ICutoutShape2D expected = CutoutShapes.circle(20 - inset);
            for (int row = -21; row <= 21; ++row) {
                boolean any = circle.rowSpan(row, inset, span);
                assertEquals(expected.rowSpan(row, 0, smaller), any);
                if (any)
                    assertArrayEquals(smaller, span);
            }
        }
        assertEquals(0, count(circle, 20), "shrunk to nothing");
    }

    @Test
    void rectangleIsCentered() {
        ICutoutShape2D rectangle = CutoutShapes.rectangle(5, 4);
        int[] bounds = new int[4];
        rectangle.bounds(bounds);
        assertArrayEquals(new int[]{-2, -2, 5, 4}, bounds);
        int[] span = new int[2];
        assertFalse(rectangle.rowSpan(-3, 0, span));
        assertTrue(rectangle.rowSpan(-2, 0, span));
        assertArrayEquals(new int[]{-2, 2}, span);
        assertTrue(rectangle.rowSpan(1, 0, span));
        assertFalse(rectangle.rowSpan(2, 0, span));
        assertEquals(20, count(rectangle, 0));
        assertEquals(6, count(rectangle, 1), "3 x 2");
        assertEquals(0, count(rectangle, 2));
    }

    @Test
    void sizesOutOfBoundsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> CutoutShapes.circle(0));
        assertThrows(IllegalArgumentException.class, () -> CutoutShapes.circle(CutoutShapes.MAX_RADIUS + 1));
        assertThrows(IllegalArgumentException.class, () -> CutoutShapes.rectangle(0, 3));
        assertThrows(IllegalArgumentException.class, () -> CutoutShapes.rectangle(3, -1));
        assertEquals(7, CutoutShapes.radiusOf(CutoutShapes.circle(7)));
        assertEquals(0, CutoutShapes.radiusOf(CutoutShapes.rectangle(2, 2)));
    }

    @Test
    void largestCircleWithoutOverflow() {
        ICutoutShape2D circle = CutoutShapes.circle(CutoutShapes.MAX_RADIUS);
        int[] span = new int[2];
        assertTrue(circle.rowSpan(0, 0, span));
        assertArrayEquals(new int[]{-CutoutShapes.MAX_RADIUS, CutoutShapes.MAX_RADIUS - 1}, span);
        assertTrue(circle.rowSpan(-CutoutShapes.MAX_RADIUS, 0, span));
        assertFalse(circle.rowSpan(CutoutShapes.MAX_RADIUS, 0, span));
        assertFalse(circle.rowSpan(Integer.MAX_VALUE, 0, span));
        assertFalse(circle.rowSpan(Integer.MIN_VALUE, 0, span));
        int[] bounds = new int[4];
        circle.bounds(bounds);
        assertEquals(2 * CutoutShapes.MAX_RADIUS, bounds[2]);
    }
}
