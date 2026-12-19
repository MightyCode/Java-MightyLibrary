package io.github.mightycode.mightylib.graphics.path;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PathDetailTest {
    @Test
    void levelIsThePowerOfTwoAboveTheScale() {
        assertEquals(0, PathDetail.level(1f));
        assertEquals(1, PathDetail.level(1.5f));
        assertEquals(1, PathDetail.level(2f));
        assertEquals(2, PathDetail.level(2.01f));
        assertEquals(-1, PathDetail.level(0.5f));
        assertEquals(-1, PathDetail.level(0.3f));
        assertEquals(10, PathDetail.level(1000f));
    }

    @Test
    void levelIsBounded() {
        assertEquals(PathDetail.MIN_LEVEL, PathDetail.level(0f));
        assertEquals(PathDetail.MIN_LEVEL, PathDetail.level(-3f));
        assertEquals(PathDetail.MIN_LEVEL, PathDetail.level(Float.MIN_VALUE));
        assertEquals(PathDetail.MAX_LEVEL, PathDetail.level(Float.POSITIVE_INFINITY));
        assertEquals(PathDetail.MAX_LEVEL, PathDetail.level(1e30f));
        assertThrows(IllegalArgumentException.class, () -> PathDetail.level(Float.NaN));
    }

    @Test
    void toleranceIsAQuarterOfAPixelAtTheLevel() {
        assertEquals(0.25f, PathDetail.tolerance(0));
        assertEquals(0.125f, PathDetail.tolerance(1));
        assertEquals(1f, PathDetail.tolerance(-2));
    }

    @Test
    void toleranceOnScreenStaysBetweenAnEighthAndAQuarterOfAPixel() {
        for (float scale = 0.01f; scale < 5000f; scale *= 1.07f) {
            float onScreen = PathDetail.tolerance(PathDetail.level(scale)) * scale;
            assertTrue(onScreen <= 0.25f && onScreen > 0.125f, "scale " + scale + ": " + onScreen + " pixel");
        }
    }

    @Test
    void zoomingWithinALevelKeepsIt() {
        assertEquals(PathDetail.level(1.1f), PathDetail.level(1.9f));
        assertEquals(PathDetail.level(1.9f) + 1, PathDetail.level(3.8f));
    }

    @Test
    void theMaxLevelKeepsTheToleranceAtTwoGapsOfFloats() {
        // 140: floats 2^-16 apart, a tolerance of 2^-15 at the level 13
        assertEquals(13, PathDetail.maxLevel(140f));
        assertEquals(13, PathDetail.maxLevel(-140f));
        for (float extent : new float[]{1f, 1.5f, 70f, 128f, 1000f, 1e6f}) {
            int level = PathDetail.maxLevel(extent);
            assertTrue(PathDetail.tolerance(level) >= 2f * Math.ulp(extent), "extent " + extent);
            assertTrue(PathDetail.tolerance(level + 1) < 2f * Math.ulp(extent), "extent " + extent);
        }
        // One level less each time the extent doubles past a power of 2
        assertEquals(PathDetail.maxLevel(100f) - 1, PathDetail.maxLevel(200f));
        assertEquals(PathDetail.maxLevel(64f), PathDetail.maxLevel(127.9f));
    }

    @Test
    void theMaxLevelIsBounded() {
        assertEquals(PathDetail.MAX_LEVEL, PathDetail.maxLevel(0f));
        assertEquals(PathDetail.MAX_LEVEL, PathDetail.maxLevel(Float.MIN_VALUE));
        assertEquals(PathDetail.MAX_LEVEL, PathDetail.maxLevel(1e-20f));
        assertEquals(PathDetail.MIN_LEVEL, PathDetail.maxLevel(Float.POSITIVE_INFINITY));
        assertEquals(PathDetail.MIN_LEVEL, PathDetail.maxLevel(Float.NEGATIVE_INFINITY));
        assertEquals(PathDetail.MIN_LEVEL, PathDetail.maxLevel(Float.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> PathDetail.maxLevel(Float.NaN));
    }
}
