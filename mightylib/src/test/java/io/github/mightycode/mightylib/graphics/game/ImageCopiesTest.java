package io.github.mightycode.mightylib.graphics.game;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

// The copies of a repeated image that a view shows, along one axis
class ImageCopiesTest {
    private static int[] copies(double min, double max, double size, boolean repeated) {
        int[] out = {7, 7, 7, 7};
        ImageLayerRenderer.Copies(min, max, size, repeated, out, 1);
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
}
