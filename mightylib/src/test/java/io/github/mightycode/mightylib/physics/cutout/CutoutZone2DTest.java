package io.github.mightycode.mightylib.physics.cutout;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CutoutZone2DTest {
    @Test
    void containsFollowsThePosition() {
        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.circle(4)).setPosition(100, 50);
        for (int py = 40; py < 60; ++py) {
            for (int px = 90; px < 110; ++px)
                assertEquals(CutoutShapesTest.inCircle(4, px - 100, py - 50), zone.contains(px, py));
        }
        int[] bounds = new int[4];
        zone.bounds(bounds);
        assertArrayEquals(new int[]{96, 46, 8, 8}, bounds);
    }

    @Test
    void overlapsAndCovers() {
        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.circle(4)).setPosition(0, 0);
        assertTrue(zone.overlaps(3, -1, 5, 2), "the right pixels of the middle rows");
        assertFalse(zone.overlaps(4, -1, 5, 2), "just right of it");
        assertFalse(zone.overlaps(3, -4, 1, 1), "a corner out of the circle");
        assertTrue(zone.covers(-2, -2, 4, 4));
        assertFalse(zone.covers(-4, -4, 8, 8), "the corners are out");
        assertTrue(zone.covers(-4, -1, 8, 2), "the middle rows are whole");
        assertFalse(zone.overlaps(0, 0, 0, 3), "an empty box");
    }

    @Test
    void disabledZoneHoldsNothing() {
        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.rectangle(4, 4)).setEnabled(false);
        assertFalse(zone.contains(0, 0));
        assertFalse(zone.overlaps(-2, -2, 4, 4));
        assertFalse(zone.covers(0, 0, 1, 1));
        zone.setEnabled(true);
        assertTrue(zone.contains(0, 0));
        assertTrue(zone.covers(-2, -2, 4, 4));
    }

    @Test
    void shapeChanges() {
        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.circle(1));
        assertFalse(zone.contains(2, 0));
        zone.setShape(CutoutShapes.rectangle(6, 1));
        assertTrue(zone.contains(2, 0));
        assertThrows(NullPointerException.class, () -> zone.setShape(null));
    }
}
