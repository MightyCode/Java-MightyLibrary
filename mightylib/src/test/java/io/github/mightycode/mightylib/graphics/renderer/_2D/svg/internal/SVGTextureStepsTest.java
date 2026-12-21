package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SVGTextureStepsTest {

    @Test
    void stepsAreTheCeilingOfPowersOfTheSquareRootOfTwo() {
        int[] expected = {1, 2, 2, 3, 4, 6, 8, 12, 16, 23, 32, 46, 64, 91, 128, 182, 256, 363, 512, 725, 1024};
        for (int k = 0; k < expected.length; ++k)
            assertEquals(expected[k], SVGTextureSteps.Size(k), "step " + k);
        for (int k = 0; k <= SVGTextureSteps.MAX_STEP; ++k) {
            assertEquals(Math.ceil(Math.pow(2.0, k / 2.0) - 1e-9), SVGTextureSteps.Size(k), 0.0, "step " + k);
            if (k > 0)
                assertTrue(SVGTextureSteps.Size(k) >= SVGTextureSteps.Size(k - 1));
        }
        assertThrows(IllegalArgumentException.class, () -> SVGTextureSteps.Size(-1));
        assertThrows(IllegalArgumentException.class, () -> SVGTextureSteps.Size(SVGTextureSteps.MAX_STEP + 1));
    }

    @Test
    void smallestStepThatCoversTheSize() {
        assertEquals(0, SVGTextureSteps.StepFor(0f));
        assertEquals(0, SVGTextureSteps.StepFor(Float.NaN));
        assertEquals(0, SVGTextureSteps.StepFor(1f));
        assertEquals(1, SVGTextureSteps.StepFor(1.5f));
        assertEquals(8, SVGTextureSteps.StepFor(16f));
        assertEquals(9, SVGTextureSteps.StepFor(16.01f));
        assertEquals(SVGTextureSteps.MAX_STEP, SVGTextureSteps.StepFor(Float.POSITIVE_INFINITY));
        // Never enlarged, shrunk at most by sqrt(2) (beyond the first steps, where the sizes are rounded)
        for (float wanted = 4f; wanted < 5000f; wanted *= 1.07f) {
            int size = SVGTextureSteps.Size(SVGTextureSteps.StepFor(wanted));
            assertTrue(size >= wanted && size <= wanted * Math.sqrt(2.0) + 1f, wanted + " -> " + size);
        }
    }

    @Test
    void upAtOnceDownOnlyTwoStepsBelow() {
        // Step 10 = 32 pixels: kept in ]16, 32]
        assertEquals(10, SVGTextureSteps.Next(-1, 30f));
        assertEquals(10, SVGTextureSteps.Next(10, 32f));
        assertEquals(10, SVGTextureSteps.Next(10, 23f));
        assertEquals(10, SVGTextureSteps.Next(10, 16.5f));
        // Up as soon as over
        assertEquals(11, SVGTextureSteps.Next(10, 32.5f));
        assertEquals(14, SVGTextureSteps.Next(10, 100f));
        // Down at or below the step two below, to the smallest step that covers
        assertEquals(8, SVGTextureSteps.Next(10, 16f));
        assertEquals(6, SVGTextureSteps.Next(10, 7f));
        // Shrunk at most by 2 while kept
        for (float wanted = 1f; wanted < 3000f; wanted *= 1.03f) {
            int step = SVGTextureSteps.StepFor(wanted * 2.5f);
            for (float zoom = wanted * 2.5f; zoom > wanted; zoom /= 1.01f)
                step = SVGTextureSteps.Next(step, zoom);
            step = SVGTextureSteps.Next(step, wanted);
            int size = SVGTextureSteps.Size(step);
            assertTrue(size >= wanted && (wanted < 4f || size <= 2f * wanted + 1f), wanted + " -> " + size);
        }
    }

    @Test
    void axesAreSeparate() {
        SVGTextureSteps steps = new SVGTextureSteps(4096);
        assertEquals(0, steps.width());
        assertTrue(steps.update(30f, 100f));
        assertEquals(32, steps.width());
        assertEquals(128, steps.height());
        // Small zooms: nothing changes
        assertFalse(steps.update(25f, 70f));
        assertFalse(steps.update(31f, 120f));
        // Up on one axis only
        assertTrue(steps.update(40f, 120f));
        assertEquals(46, steps.width());
        assertEquals(128, steps.height());
    }

    @Test
    void fixedSizeReplacesTheSteps() {
        SVGTextureSteps steps = new SVGTextureSteps(4096);
        steps.update(30f, 30f);
        steps.setFixedSize(100, 50);
        assertTrue(steps.isFixed());
        assertEquals(100, steps.width());
        assertEquals(50, steps.height());
        assertFalse(steps.update(500f, 500f));
        assertEquals(100, steps.width());
        steps.clearFixedSize();
        assertFalse(steps.isFixed());
        assertEquals(SVGTextureSteps.Size(SVGTextureSteps.StepFor(500f)), steps.width());
        assertThrows(IllegalArgumentException.class, () -> steps.setFixedSize(0, 10));
    }

    // Whatever the largest texture of the GPU, a size that follows the screen stops at 4096; a fixed one does not
    @Test
    void theStepsAreBoundedBeforeTheLargestTexture() {
        SVGTextureSteps steps = new SVGTextureSteps(32_768);
        assertFalse(steps.isBounded());
        steps.update(4096f, 100f);
        assertEquals(4096, steps.width());
        assertFalse(steps.isBounded());
        steps.update(4097f, 100f);
        assertEquals(4096, steps.width());
        assertTrue(steps.isBounded());
        // Back under the bound: an image again, whatever the step the hysteresis keeps
        steps.update(3500f, 100f);
        assertFalse(steps.isBounded());
        assertEquals(4096, steps.width());
        steps.update(5000f, 100f);
        steps.setFixedSize(8000, 100);
        assertEquals(8000, steps.width());
        assertFalse(steps.isBounded());
    }

    @Test
    void boundedByTheLargestTexture() {
        SVGTextureSteps steps = new SVGTextureSteps(1000);
        steps.update(5000f, 10f);
        assertEquals(1000, steps.width());
        assertEquals(12, steps.height());
        steps.setFixedSize(3000, 3000);
        assertEquals(1000, steps.width());
        assertEquals(1000, steps.height());
        assertThrows(IllegalArgumentException.class, () -> new SVGTextureSteps(0));
    }
}
