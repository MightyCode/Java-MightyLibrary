package io.github.mightycode.mightylib.physics.cutout;

import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CutoutSet2DTest {
    @Test
    void severalZones() {
        CutoutSet2D set = new CutoutSet2D(1);
        CutoutZone2D left = new CutoutZone2D(CutoutShapes.rectangle(4, 4)).setPosition(0, 0);
        CutoutZone2D right = new CutoutZone2D(CutoutShapes.rectangle(4, 4)).setPosition(4, 0);
        set.add(left).add(right);
        assertTrue(set.contains(-2, -2));
        assertTrue(set.contains(5, 1));
        assertFalse(set.contains(6, 0));
        assertTrue(set.covers(-2, -2, 8, 4), "two zones side by side cover the box together");
        assertFalse(set.covers(-2, -2, 9, 4));
        assertTrue(set.overlaps(5, 1, 10, 10));

        int[] bounds = new int[4];
        assertTrue(set.bounds(bounds));
        assertArrayEquals(new int[]{-2, -2, 8, 4}, bounds);
    }

    @Test
    void disabledZoneIsLeftOut() {
        CutoutSet2D set = new CutoutSet2D(1);
        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.circle(3));
        set.add(zone);
        assertEquals(1, set.enabledCount());
        zone.setEnabled(false);
        assertEquals(0, set.enabledCount());
        assertFalse(set.contains(0, 0));
        assertFalse(set.bounds(new int[4]));
    }

    @Test
    void oneSetPerZone() {
        CutoutSet2D set = new CutoutSet2D(1);
        CutoutSet2D other = new CutoutSet2D(1);
        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.circle(3));
        set.add(zone).add(zone);
        assertEquals(1, set.zones().size(), "added once");
        assertSame(set, zone.set());
        assertThrows(IllegalArgumentException.class, () -> other.add(zone));
        assertThrows(UnsupportedOperationException.class, () -> set.zones().clear());
        assertFalse(other.remove(zone));
        assertTrue(set.remove(zone));
        assertNull(zone.set());
        other.add(zone);
        assertSame(other, zone.set());
    }

    @Test
    void unitsAreRoundedLikeTheWorld() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        world.setPixelsPerUnit(16);
        CutoutSet2D set = CutoutSet2D.of(world);
        assertEquals(16, set.pixelsPerUnit());
        // A circle of 8 pixels at the pixel (32, 32): the units (2, 2)
        set.add(new CutoutZone2D(CutoutShapes.circle(8)).setPosition(32, 32));
        assertTrue(set.contains(2f, 2f));
        assertTrue(set.contains(1.97f, 2f), "the pixel 31");
        assertFalse(set.contains(1.49f, 2f), "the pixel 23: out");
        assertTrue(set.covers(1.75f, 1.75f, 0.5f, 0.5f), "pixels 28 to 35");
        assertFalse(set.covers(1.5f, 1.5f, 1, 1), "its corners are out");
        assertFalse(set.overlaps(2.47f, 2f, 1, 0.1f), "from the pixel 40: the last pixel of the circle is 39");
        assertTrue(set.overlaps(2.4f, 2f, 1, 0.1f), "from the pixel 38");
        assertThrows(IllegalArgumentException.class, () -> set.overlaps(0, 0, 0.01f, 1));
        assertThrows(IllegalArgumentException.class, () -> set.overlaps(Float.NaN, 0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new CutoutSet2D(0));
    }
}
