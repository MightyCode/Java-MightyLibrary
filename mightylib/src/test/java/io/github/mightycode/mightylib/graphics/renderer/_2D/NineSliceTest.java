package io.github.mightycode.mightylib.graphics.renderer._2D;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The parts of a nine-slice, without GL
class NineSliceTest {
    private static final float EPSILON = 1e-6f;

    // left, top, right, bottom, then u left, v top, u right, v bottom of a part
    private static float[] part(NineSlice slice, int part) {
        return new float[]{slice.left(part), slice.top(part), slice.right(part), slice.bottom(part),
                slice.uLeft(part), slice.vTop(part), slice.uRight(part), slice.vBottom(part)};
    }

    @Test
    void aLargeRectangleKeepsItsCornersAndStretchesTheRest() {
        NineSlice slice = new NineSlice().destination(10, 20, 100, 50).margins(4, 6, 8, 2)
                .source(0, 0, 1, 1).sourceMargins(0.25f, 0.25f, 0.25f, 0.25f);

        assertEquals(9, slice.count());
        // Top left corner, center, bottom right corner
        assertArrayEquals(new float[]{10, 20, 14, 26, 0, 0, 0.25f, 0.25f}, part(slice, 0), EPSILON);
        assertArrayEquals(new float[]{14, 26, 102, 68, 0.25f, 0.25f, 0.75f, 0.75f}, part(slice, 4), EPSILON);
        assertArrayEquals(new float[]{102, 68, 110, 70, 0.75f, 0.75f, 1, 1}, part(slice, 8), EPSILON);
    }

    @Test
    void aRectangleSmallerThanTwoMarginsReducesThemInProportion() {
        NineSlice slice = new NineSlice().destination(0, 0, 10, 40).margins(10, 10, 5, 10)
                .sourceMargins(0.3f, 0.3f, 0.2f, 0.3f);

        // Horizontally 15 for 10: the margins at 2/3, no center column; vertically 20 for 40: kept
        assertEquals(6, slice.count());
        assertEquals(20f / 3f, slice.right(0), EPSILON);
        assertEquals(20f / 3f, slice.left(1), EPSILON);
        assertEquals(10, slice.right(1), EPSILON);
        // The texture coordinates are those of the whole corners
        assertEquals(0.3f, slice.uRight(0), EPSILON);
        assertEquals(0.8f, slice.uLeft(1), EPSILON);
        assertEquals(10, slice.bottom(0), EPSILON);
        assertEquals(30, slice.top(4), EPSILON);
    }

    @Test
    void aRegionOfAnAtlasIsSlicedInsideItself() {
        // A region of 16 x 16 pixels at (32, 16) of a texture of 64 x 32, corners of 4 pixels
        NineSlice slice = new NineSlice().destination(0, 0, 64, 64).margins(4, 4, 4, 4)
                .sourcePixels(64, 32, 32, 16, 16, 16, 4, 4, 4, 4);

        assertEquals(9, slice.count());
        assertArrayEquals(new float[]{0, 0, 4, 4, 0.5f, 0.5f, 36f / 64f, 20f / 32f}, part(slice, 0), EPSILON);
        assertArrayEquals(new float[]{60, 60, 64, 64, 44f / 64f, 28f / 32f, 0.75f, 1f}, part(slice, 8), EPSILON);
        assertEquals(0.5f, slice.regionLeft(), EPSILON);
        assertEquals(0.75f, slice.regionRight(), EPSILON);
        assertEquals(0.5f, slice.regionTop(), EPSILON);
        assertEquals(1f, slice.regionBottom(), EPSILON);
    }

    @Test
    void sourceMarginsWiderThanTheRegionAreReducedInProportion() {
        // Corners of 10 pixels on each side of a region of 16: the slice lines meet at its middle, never crossed
        NineSlice slice = new NineSlice().destination(0, 0, 100, 100).margins(10, 10, 10, 10)
                .sourcePixels(16, 16, 0, 0, 16, 16, 10, 10, 6, 6);

        assertEquals(9, slice.count());
        assertEquals(10f / 16f, slice.uRight(0), EPSILON);
        assertEquals(10f / 16f, slice.uLeft(2), EPSILON);
        slice.sourcePixels(16, 16, 0, 0, 16, 16, 10, 10, 10, 10);
        assertEquals(0.5f, slice.uRight(0), EPSILON);
        assertEquals(0.5f, slice.uLeft(2), EPSILON);
        assertEquals(0.5f, slice.vBottom(0), EPSILON);
        for (int part = 0; part < slice.count(); ++part) {
            assertTrue(slice.uLeft(part) <= slice.uRight(part), "part " + part);
            assertTrue(slice.vTop(part) <= slice.vBottom(part), "part " + part);
        }
    }

    @Test
    void withoutMarginsOnePartIsTheWholeRegion() {
        NineSlice slice = new NineSlice().destination(5, 5, 20, 10).source(0.25f, 0f, 0.5f, 1f);

        assertEquals(1, slice.count());
        assertArrayEquals(new float[]{5, 5, 25, 15, 0.25f, 0f, 0.5f, 1f}, part(slice, 0), EPSILON);
    }

    @Test
    void aFlippedRegionSlicesTowardItsCenter() {
        NineSlice slice = new NineSlice().destination(0, 0, 10, 10).margins(2, 0, 0, 0)
                .source(1f, 0f, 0f, 1f).sourceMargins(0.25f, 0, 0, 0);

        assertEquals(2, slice.count());
        assertEquals(1f, slice.uLeft(0), EPSILON);
        assertEquals(0.75f, slice.uRight(0), EPSILON);
        assertEquals(0f, slice.uRight(1), EPSILON);
        assertEquals(0f, slice.regionLeft(), EPSILON);
        assertEquals(1f, slice.regionRight(), EPSILON);
    }

    @Test
    void anEmptyRectangleHasNoPart() {
        NineSlice slice = new NineSlice().destination(0, 0, 0, 10).margins(2, 2, 2, 2);

        assertEquals(0, slice.count());
        assertThrows(IndexOutOfBoundsException.class, () -> slice.left(0));
    }

    @Test
    void aChangeIsSeenAtTheNextRead() {
        NineSlice slice = new NineSlice().destination(0, 0, 10, 10);
        assertEquals(1, slice.count());

        slice.margins(2, 2, 2, 2);
        assertEquals(9, slice.count());
        slice.destination(0, 0, 4, 4);
        assertEquals(4, slice.count());
    }

    @Test
    void aTextureWithoutPixelsIsRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> new NineSlice().sourcePixels(0, 16, 0, 0, 16, 16, 1, 1, 1, 1));
    }
}
