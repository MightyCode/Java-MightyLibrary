package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

// The numbers of a repeated image, without GL: the size of a copy, the offset drawn (RepeatedImageGLTest of the kit: its
// picture)
class RepeatedImageRendererTest {
    @Test
    void theSizeOfACopyIsThatOfItsRegion() {
        assertEquals(64, RepeatedImageRenderer.CopyPixels(64, 0, 1));
        assertEquals(16, RepeatedImageRenderer.CopyPixels(64, 0.25f, 0.5f));
        assertEquals(16, RepeatedImageRenderer.CopyPixels(64, 0.5f, 0.25f), "flipped");
        assertEquals(2.5, RepeatedImageRenderer.CopyPixels(10, 0.25f, 0.5f), "a part of a pixel is kept");
        assertEquals(0, RepeatedImageRenderer.CopyPixels(64, 0.5f, 0.5f));
        // Sides that are not exact in binary: whole pixels all the same
        for (int size = 3; size < 2100; size += 7) {
            for (int first = 0; first < size; first += 5)
                assertEquals(3, RepeatedImageRenderer.CopyPixels(size, first / (float) size, (first + 3) / (float) size));
        }
    }

    @ParameterizedTest
    @CsvSource({"0, 0", "5, 5", "16, 0", "21, 5", "-1, 15", "-16, 0", "-33, 15", "160000005, 5"})
    void theOffsetIsBroughtBackInACopy(double offset, double expected) {
        assertEquals(expected, RepeatedImageRenderer.DrawnOffset(offset, 16, 0));
        assertEquals(expected, RepeatedImageRenderer.DrawnOffset(offset, 16, 1));
        assertEquals(expected, RepeatedImageRenderer.DrawnOffset(offset, 16, 5));
    }

    @ParameterizedTest
    @CsvSource({"0.4, 0", "0.6, 1", "-0.4, 0", "-0.6, 15", "15.4, 15", "15.7, 0", "31.2, 15"})
    void roundedToThePixelBeforeTheReturn(double offset, double expected) {
        assertEquals(expected, RepeatedImageRenderer.DrawnOffset(offset, 16, 1));
        double kept = RepeatedImageRenderer.DrawnOffset(offset, 16, 0);
        assertEquals(offset - Math.floor(offset / 16) * 16, kept, 1e-12);
    }

    // A surface 5 times as fine: to a fifth of a pixel of the image
    @ParameterizedTest
    @CsvSource({"0.09, 0", "0.11, 0.2", "0.4, 0.4", "-0.11, 15.8", "15.95, 0", "31.2, 15.2"})
    void roundedToAPartOfThePixelOnAFinerSurface(double offset, double expected) {
        assertEquals(expected, RepeatedImageRenderer.DrawnOffset(offset, 16, 5), 1e-12);
    }

    // Half a pixel by tick: the errors of the sum do not make it hesitate between two pixels
    @Test
    void aHalfPixelAlwaysGoesToTheSameSide() {
        for (int half = -9; half < 9; half += 2) {
            double expected = RepeatedImageRenderer.DrawnOffset(half / 2.0, 16, 1);
            assertEquals(expected, RepeatedImageRenderer.DrawnOffset(half / 2.0 - 1e-9, 16, 1));
            assertEquals(expected, RepeatedImageRenderer.DrawnOffset(half / 2.0 + 1e-9, 16, 1));
        }
    }
}
