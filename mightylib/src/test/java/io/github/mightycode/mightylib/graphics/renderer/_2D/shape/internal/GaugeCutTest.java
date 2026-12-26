package io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EGaugeFill;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import static io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.GaugeCut.FILLED;
import static io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.GaugeCut.REST;
import static org.junit.jupiter.api.Assertions.*;

// The two parts of a gauge, without GL: their points, their areas, the rounding of the value (GaugeGLTest of the kit:
// their picture)
class GaugeCutTest {
    private static GaugeCut cut(EGaugeFill fill, float value) {
        GaugeCut cut = new GaugeCut();
        cut.cut(fill, value);
        return cut;
    }

    // Each triangle of the fan, checked to turn as the quads of the engine (never flat, never the other way)
    private static double area(GaugeCut cut, int part) {
        double area = 0;
        for (int i = 2; i < cut.count(part); ++i) {
            double x1 = cut.x(part, i - 1) - cut.x(part, 0), y1 = cut.y(part, i - 1) - cut.y(part, 0);
            double x2 = cut.x(part, i) - cut.x(part, 0), y2 = cut.y(part, i) - cut.y(part, 0);
            double triangle = (x2 * y1 - x1 * y2) / 2;
            assertTrue(triangle > 0, "triangle " + (i - 2) + " of the part " + part + ": " + triangle);
            area += triangle;
        }
        return area;
    }

    // In one of the triangles of the fan: a radial part of more than half a turn is not convex
    private static boolean contains(GaugeCut cut, int part, double x, double y) {
        for (int i = 2; i < cut.count(part); ++i) {
            if (isInside(cut, part, 0, i - 1, x, y) && isInside(cut, part, i - 1, i, x, y)
                    && isInside(cut, part, i, 0, x, y))
                return true;
        }
        return false;
    }

    // On the inner side of the side that goes from a point of the part to another
    private static boolean isInside(GaugeCut cut, int part, int from, int to, double x, double y) {
        double sideX = cut.x(part, to) - cut.x(part, from), sideY = cut.y(part, to) - cut.y(part, from);
        return (x - cut.x(part, from)) * sideY - (y - cut.y(part, from)) * sideX >= 0;
    }

    private static boolean hasPoint(GaugeCut cut, int part, float x, float y) {
        for (int i = 0; i < cut.count(part); ++i) {
            if (cut.x(part, i) == x && cut.y(part, i) == y)
                return true;
        }
        return false;
    }

    @ParameterizedTest
    @EnumSource(EGaugeFill.class)
    void emptyAndFullAreOneWholeRectangle(EGaugeFill fill) {
        GaugeCut empty = cut(fill, 0), full = cut(fill, 1);
        assertEquals(0, empty.count(FILLED));
        assertEquals(1, area(empty, REST));
        assertEquals(1, area(full, FILLED));
        assertEquals(0, full.count(REST));
    }

    // The two parts cover the rectangle and share exactly the points of the cut
    @ParameterizedTest
    @EnumSource(EGaugeFill.class)
    void thePartsMakeTheRectangle(EGaugeFill fill) {
        for (int i = 1; i < 1000; ++i) {
            float value = i / 1000f;
            GaugeCut cut = cut(fill, value);
            double filled = area(cut, FILLED), rest = area(cut, REST);
            assertEquals(1, filled + rest, 1e-6, "at " + value);
            if (!GaugeCut.IsRadial(fill))
                assertEquals(value, filled, 1e-6);

            int shared = 0;
            for (int point = 0; point < cut.count(FILLED); ++point) {
                if (hasPoint(cut, REST, cut.x(FILLED, point), cut.y(FILLED, point)))
                    ++shared;
            }
            // Around: the center, the middle of the top side and the cut
            assertEquals(GaugeCut.IsRadial(fill) ? 3 : 2, shared, "points shared at " + value);
        }
    }

    @ParameterizedTest
    @CsvSource({"LEFT_TO_RIGHT, 0.1, 0.5", "RIGHT_TO_LEFT, 0.9, 0.5", "TOP_TO_BOTTOM, 0.5, 0.1",
            "BOTTOM_TO_TOP, 0.5, 0.9", "CLOCKWISE, 0.6, 0.1", "COUNTER_CLOCKWISE, 0.4, 0.1"})
    void theFilledPartStartsAtItsSide(EGaugeFill fill, double x, double y) {
        // The values are such that the point is in the filled part, and its reflection by the center is not
        GaugeCut cut = cut(fill, 0.25f);
        assertTrue(contains(cut, FILLED, x, y));
        assertFalse(contains(cut, REST, x, y));
        assertTrue(contains(cut, REST, 1 - x, 1 - y));
        assertFalse(contains(cut, FILLED, 1 - x, 1 - y));
    }

    // Where the needle is on the sides, clockwise; the other way it is its reflection
    @ParameterizedTest
    @CsvSource({"0.125, 1, 0, 3", "0.25, 1, 0.5, 4", "0.375, 1, 1, 4", "0.5, 0.5, 1, 5", "0.625, 0, 1, 5",
            "0.75, 0, 0.5, 6", "0.875, 0, 0, 6"})
    void theNeedleIsAtTheCornersAtTheEighths(float value, float x, float y, int filledPoints) {
        GaugeCut clockwise = cut(EGaugeFill.CLOCKWISE, value);
        assertTrue(hasPoint(clockwise, FILLED, x, y));
        assertTrue(hasPoint(clockwise, REST, x, y));
        assertEquals(filledPoints, clockwise.count(FILLED));
        assertEquals(value, area(clockwise, FILLED), 1e-6, "an eighth of a turn is an eighth of a square");

        GaugeCut other = cut(EGaugeFill.COUNTER_CLOCKWISE, value);
        assertTrue(hasPoint(other, FILLED, 1 - x, y));
        assertTrue(hasPoint(other, REST, 1 - x, y));
        assertEquals(filledPoints, other.count(FILLED));
        assertEquals(value, area(other, FILLED), 1e-6);
    }

    @Test
    void anotherValueOrFillCutsAgain() {
        GaugeCut cut = cut(EGaugeFill.LEFT_TO_RIGHT, 0.25f);
        cut.cut(EGaugeFill.LEFT_TO_RIGHT, 0.5f);
        assertEquals(0.5, area(cut, FILLED));
        cut.cut(EGaugeFill.TOP_TO_BOTTOM, 0.5f);
        assertTrue(contains(cut, FILLED, 0.9, 0.1));
    }

    // ---- Rounding ----

    @ParameterizedTest
    @CsvSource({"0, 10, 0", "1, 10, 1", "0.001, 10, 0.1", "0.999, 10, 0.9", "0.54, 10, 0.5", "0.55, 10, 0.6",
            "0.5, 3, 0.6666667", "0.001, 2, 0.5", "0.999, 2, 0.5",
            // Less than two pixels: a pixel in each part is not possible
            "0.3, 1, 0.3", "0.3, 1.9, 0.3", "0.3, 0, 0.3",
            // Not a whole number of pixels: the last one is larger
            "0.999, 2.5, 0.4", "0.001, 2.5, 0.4"})
    void roundedToThePixelAndNeverFullNorEmptyBetween(float value, double pixels, float expected) {
        assertEquals(expected, GaugeCut.Snapped(value, pixels), 1e-6f);
    }

    // ---- Texture ----

    @Test
    void theTextureCoordinatesAreInTheRegion() {
        GaugeCut cut = cut(EGaugeFill.LEFT_TO_RIGHT, 0.25f);
        cut.build(FILLED, new Vector2f(-1, -0.5f), new Vector4f(0.5f, 0.75f, 0.25f, 0.5f));
        assertArrayEquals(new float[]{-1, -0.5f, -1, 0.5f, -0.75f, 0.5f, -0.75f, -0.5f, -0.75f, -0.5f, -0.75f, -0.5f,
                -0.75f, -0.5f}, cut.wantedPositions(), "the points missing repeat the last one");
        assertArrayEquals(new float[]{0.5f, 0.25f, 0.5f, 0.5f, 0.5625f, 0.5f, 0.5625f, 0.25f, 0.5625f, 0.25f, 0.5625f,
                0.25f, 0.5625f, 0.25f}, cut.wantedTextures());
    }

    @Test
    void aFlippedRegionShowsItsOtherSideFirst() {
        GaugeCut cut = cut(EGaugeFill.LEFT_TO_RIGHT, 0.25f);
        cut.build(FILLED, new Vector2f(), new Vector4f(0.75f, 0.5f, 0.1f, 0.7f));
        assertEquals(0.75f, cut.wantedTextures()[0]);
        assertEquals(0.6875f, cut.wantedTextures()[4]);
        cut.build(REST, new Vector2f(), new Vector4f(0.75f, 0.5f, 0.1f, 0.7f));
        assertEquals(0.5f, cut.wantedTextures()[4], "exactly the side of the region");
        assertEquals(0.7f, cut.wantedTextures()[5], "exactly the side of the region");
        // Left, right, top, bottom in order for the limits of the reading
        for (int point = 0; point < GaugeCut.MAX_POINTS; ++point) {
            assertEquals(0.5f, cut.wantedRegions()[4 * point]);
            assertEquals(0.75f, cut.wantedRegions()[4 * point + 1]);
        }
    }
}
