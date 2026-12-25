package io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal;

import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

// The copies of a repeated image that a view shows, and their vertices when they are cut to a rectangle
class ImageCopiesTest {
    private static int[] copies(double min, double max, double size, boolean repeated) {
        int[] out = {7, 7, 7, 7};
        ImageCopies.Copies(min, max, size, repeated, out, 1);
        assertEquals(7, out[0], "only its place written");
        assertEquals(7, out[3], "only its place written");
        return new int[]{out[1], out[2]};
    }

    // A view of any size at any place: covered, and no copy out of it (32: smaller than the view, 1000: larger)
    @ParameterizedTest
    @ValueSource(doubles = {1, 32, 480, 1000})
    void coveredWithoutACopyOutOfTheView(double size) {
        for (double viewSize = 48; viewSize < 5000; viewSize *= 1.7) {
            for (double min = -3001.5; min < 3000; min += 101.25) {
                double max = min + viewSize;
                int[] copies = copies(min, max, size, true);
                assertTrue(copies[0] * size <= min, "covered on the left at " + min);
                assertTrue((copies[1] + 1) * size >= max, "covered on the right at " + min);
                assertTrue((copies[0] + 1) * size > min, "the first one seen at " + min);
                assertTrue(copies[1] * size < max, "the last one seen at " + min);
            }
        }
    }

    @ParameterizedTest
    @CsvSource({"0, 100, 0, 1", "-50, 0, -1, -1", "-1, 101, -1, 2", "50, 51, 1, 1", "49, 50, 0, 0"})
    void aCopyThatOnlyTouchesTheViewIsNotDrawn(double min, double max, int first, int last) {
        assertArrayEquals(new int[]{first, last}, copies(min, max, 50, true));
    }

    @Test
    void anImageNotRepeated() {
        assertArrayEquals(new int[]{0, 0}, copies(-500, 500, 50, false));
        assertArrayEquals(new int[]{0, 0}, copies(10, 20, 50, false));
        assertArrayEquals(new int[]{0, -1}, copies(50, 100, 50, false), "it only touches the view");
        assertArrayEquals(new int[]{0, -1}, copies(-100, 0, 50, false));
    }

    // ---- Cut to a rectangle ----

    // Copies of 10 x 10 in a rectangle of 25 x 10 from (0, 0), the copy 0 moved by the offset
    private static ImageCopies zone(double offsetX, double offsetY) {
        ImageCopies copies = new ImageCopies();
        copies.setSize(10, 10);
        copies.setCut(0, 0, 25, 10);
        assertTrue(copies.find(null, null, new Matrix4f(), offsetX, offsetY, true, true));
        assertTrue(copies.build());
        return copies;
    }

    // x and u of the left and right sides of a copy, then y and v of its top and bottom
    private static float[] sides(ImageCopies copies, int copy) {
        float[] positions = copies.positions(), textures = copies.textures();
        int leftTop = 8 * copy, rightBottom = 8 * copy + 4;
        return new float[]{positions[leftTop], positions[rightBottom], textures[leftTop], textures[rightBottom],
                positions[leftTop + 1], positions[rightBottom + 1], textures[leftTop + 1], textures[rightBottom + 1]};
    }

    private static void assertSides(ImageCopies copies, int copy, double... expected) {
        float[] sides = sides(copies, copy);
        for (int i = 0; i < expected.length; ++i)
            assertEquals(expected[i], sides[i], 1e-5, "copy " + copy + ", value " + i);
    }

    @Test
    void withoutOffsetTheLastCopyIsCut() {
        ImageCopies copies = zone(0, 0);
        assertEquals(3, copies.count());
        assertSides(copies, 0, 0, 10, 0, 1, 0, 10, 0, 1);
        assertSides(copies, 1, 10, 20, 0, 1, 0, 10, 0, 1);
        assertSides(copies, 2, 20, 25, 0, 0.5, 0, 10, 0, 1);
    }

    @Test
    void anOffsetCutsBothBorders() {
        ImageCopies copies = zone(4, 0);
        assertEquals(4, copies.count());
        assertSides(copies, 0, 0, 4, 0.6, 1);
        assertSides(copies, 1, 4, 14, 0, 1);
        assertSides(copies, 3, 24, 25, 0, 0.1);

        // Two rows, each cut: the top one shows the bottom of the image
        copies = zone(0, 3);
        assertEquals(6, copies.count());
        assertSides(copies, 0, 0, 10, 0, 1, 0, 3, 0.7, 1);
        assertSides(copies, 3, 0, 10, 0, 1, 3, 10, 0, 0.7);
    }

    // Moved by whole copies, forward or back: the same picture
    @ParameterizedTest
    @CsvSource({"-6, -7", "14, 13", "-1006, 993", "104, -87"})
    void anOffsetBelowZeroOrOverTheSize(double offsetX, double offsetY) {
        ImageCopies expected = zone(4, 3), copies = zone(offsetX, offsetY);
        assertArrayEquals(expected.positions(), copies.positions(), 1e-4f);
        assertArrayEquals(expected.textures(), copies.textures(), 1e-4f);
    }

    // The rectangle covered without hole nor overlap, the image continuous from a copy to the next one
    @Test
    void theCopiesCoverTheRectangleAtAnyOffset() {
        for (int step = -57; step < 57; ++step) {
            double offset = step * 0.37;
            ImageCopies copies = zone(offset, 0);
            float end = 0;
            for (int copy = 0; copy < copies.count(); ++copy) {
                float[] sides = sides(copies, copy);
                assertEquals(end, sides[0], "the common side of two copies at " + offset);
                end = sides[1];
                double shown = (sides[0] - offset) / 10;
                assertEquals(shown - Math.floor(shown + 1e-5), sides[2], 1e-4, "read where it is at " + offset);
                assertEquals((sides[1] - sides[0]) / 10, sides[3] - sides[2], 1e-4, "never stretched at " + offset);
            }
            assertEquals(25, end);
        }
    }

    // The part of an atlas, here its second quarter: cut inside it, and read inside all of it
    @Test
    void aRegionOfATexture() {
        ImageCopies copies = new ImageCopies();
        copies.setSize(10, 10);
        copies.setRegion(0.25f, 0.5f, 0, 1);
        copies.setCut(0, 0, 25, 10);
        assertTrue(copies.find(null, null, new Matrix4f(), 4, 0, true, true));
        assertTrue(copies.build());
        assertSides(copies, 0, 0, 4, 0.4, 0.5);
        assertSides(copies, 1, 4, 14, 0.25, 0.5);
        assertSides(copies, 3, 24, 25, 0.25, 0.275);
        for (int vertex = 0; vertex < copies.count() * 4; ++vertex) {
            assertEquals(0.25f, copies.regions()[4 * vertex]);
            assertEquals(0.5f, copies.regions()[4 * vertex + 1]);
            assertEquals(0f, copies.regions()[4 * vertex + 2]);
            assertEquals(1f, copies.regions()[4 * vertex + 3]);
        }

        // Flipped: its sides swapped, the same limits
        copies.setRegion(0.5f, 0.25f, 0, 1);
        assertTrue(copies.build());
        assertSides(copies, 0, 0, 4, 0.35, 0.25);
        assertEquals(0.25f, copies.regions()[0]);
        assertEquals(0.5f, copies.regions()[1]);
    }

    @Test
    void theVerticesAreComputedOnlyWhenTheyChange() {
        ImageCopies copies = zone(4, 0);
        assertFalse(copies.build());
        assertTrue(copies.find(null, null, new Matrix4f(), 5, 0, true, true));
        assertTrue(copies.build());
    }

    // A rectangle much larger than the view: only the copies in the view, none when it is out of it
    @Test
    void theCopiesOutOfTheViewAreNotFound() {
        ShaderValue projection = new ShaderValue("projection", Matrix4f.class,
                new Matrix4f().setOrtho(0, 40, 20, 0, -10, 10));
        ShaderValue view = new ShaderValue("view", Matrix4f.class, new Matrix4f().translate(-1000, 0, 0));
        ImageCopies copies = new ImageCopies();
        copies.setSize(10, 10);
        copies.setCut(0, 0, 100000, 100000);
        assertTrue(copies.find(projection, view, new Matrix4f(), 5, 0, true, true));
        assertEquals(5 * 2, copies.count());
        assertEquals(99, copies.firstColumn());

        assertFalse(copies.find(projection, view, new Matrix4f().translate(2000, 0, 0), 0, 0, true, true));
        assertEquals(0, copies.count());
    }

    @Test
    void theCountIsLimited() {
        ImageCopies copies = new ImageCopies();
        copies.setSize(1, 1);
        copies.setCut(0, 0, 1000, 1000);
        assertTrue(copies.find(null, null, new Matrix4f(), 0, 0, true, true));
        assertEquals(1000000, copies.count());
        assertTrue(copies.limit());
        assertTrue(copies.count() <= ImageCopies.MAX_COPIES && copies.count() > ImageCopies.MAX_COPIES - 1000);
        assertFalse(copies.limit());
    }
}
