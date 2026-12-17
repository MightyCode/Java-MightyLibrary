package io.github.mightycode.mightylib.graphics.path;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Dashes under the rules of SVG, checked point by point with their distances
class PathDasherTest {
    private static final float EPSILON = 1e-4f;

    private final PathDasher dasher = new PathDasher();

    private static Polylines line(boolean closed, float... coordinates) {
        Polylines polylines = new Polylines();
        polylines.beginSubpath();
        for (int i = 0; i < coordinates.length; i += 2)
            polylines.addPoint(coordinates[i], coordinates[i + 1], false);
        polylines.endSubpath(closed);
        return polylines;
    }

    // The subpath is open and made of these points (x, y, distance)
    private static void assertDash(Polylines dashes, int subpath, float... points) {
        assertFalse(dashes.isClosed(subpath), "dash " + subpath + " is open");
        assertEquals(points.length / 3, dashes.pointCount(subpath), "points of dash " + subpath + ": " + dashes);
        int start = dashes.start(subpath);
        for (int i = 0; i < points.length / 3; i++) {
            assertEquals(points[i * 3], dashes.x(start + i), EPSILON, "x of point " + i + " of dash " + subpath);
            assertEquals(points[i * 3 + 1], dashes.y(start + i), EPSILON, "y of point " + i + " of dash " + subpath);
            assertEquals(points[i * 3 + 2], dashes.distance(start + i), EPSILON,
                    "distance of point " + i + " of dash " + subpath);
        }
    }

    // Each dash along the x axis from y = 0, given by its start and end
    private static void assertSegments(Polylines dashes, float... ends) {
        assertEquals(ends.length / 2, dashes.subpathCount(), dashes.toString());
        for (int i = 0; i < ends.length / 2; i++)
            assertDash(dashes, i, ends[i * 2], 0, ends[i * 2], ends[i * 2 + 1], 0, ends[i * 2 + 1]);
    }

    @Test
    void aPieceOfALineKeepsThePatternOfTheLine() {
        // The part [12, 40] of a line of 40, dashed 10 5: the dashes of the whole line from 12 on
        Polylines piece = new PolylineTrim().trim(line(false, 0, 0, 40, 0), 0.3f, 1, 0);
        assertSegments(dasher.dash(piece, new float[]{10, 5}, 0), 15, 25, 30, 40);
        // With an offset of 3: the whole line gives 0-7, 12-22, 27-37
        assertSegments(dasher.dash(piece, new float[]{10, 5}, 3), 12, 22, 27, 37);
    }

    @Test
    void simplePattern() {
        assertSegments(dasher.dash(line(false, 0, 0, 40, 0), new float[]{10, 5}, 0), 0, 10, 15, 25, 30, 40);
    }

    @Test
    void oddCountIsRepeated() {
        // 10 5 3 → 10 5 3 10 5 3: dash 10, gap 5, dash 3, gap 10, dash 5, gap 3
        assertSegments(dasher.dash(line(false, 0, 0, 40, 0), new float[]{10, 5, 3}, 0),
                0, 10, 15, 18, 28, 33, 36, 40);
        assertSegments(dasher.dash(line(false, 0, 0, 40, 0), new float[]{10}, 0), 0, 10, 20, 30);
    }

    @Test
    void positiveOffsetShiftsThePattern() {
        assertSegments(dasher.dash(line(false, 0, 0, 40, 0), new float[]{10, 5}, 3), 0, 7, 12, 22, 27, 37);
    }

    @Test
    void negativeOffsetIsBroughtBackIntoThePattern() {
        // -3 = 12 into the pattern of 15: 3 of gap left
        assertSegments(dasher.dash(line(false, 0, 0, 40, 0), new float[]{10, 5}, -3), 3, 13, 18, 28, 33, 40);
    }

    @Test
    void offsetLongerThanThePattern() {
        assertSegments(dasher.dash(line(false, 0, 0, 40, 0), new float[]{10, 5}, 18), 0, 7, 12, 22, 27, 37);
        assertSegments(dasher.dash(line(false, 0, 0, 40, 0), new float[]{10, 5}, -33), 3, 13, 18, 28, 33, 40);
    }

    @Test
    void invalidPatternsDrawTheLineSolid() {
        Polylines line = line(false, 0, 0, 40, 0, 40, 10);
        for (float[] dashes : new float[][]{null, {}, {0, 0}, {0}, {10, -5}, {Float.NaN, 5}, {Float.POSITIVE_INFINITY}}) {
            Polylines solid = dasher.dash(line, dashes, 0);
            assertEquals(1, solid.subpathCount());
            assertDash(solid, 0, 0, 0, 0, 40, 0, 40, 40, 10, 50);
        }
        Polylines square = line(true, 0, 0, 10, 0, 10, 10, 0, 10);
        Polylines solid = dasher.dash(square, new float[]{0, 0}, 0);
        assertEquals(1, solid.subpathCount());
        assertTrue(solid.isClosed(0));
        assertEquals(4, solid.pointCount(0));
    }

    @Test
    void dashesOfLengthZeroAreNotDrawn() {
        assertEquals(0, dasher.dash(line(false, 0, 0, 40, 0), new float[]{0, 5}, 0).subpathCount());
        // Only the dashes of length 0 are dropped
        assertSegments(dasher.dash(line(false, 0, 0, 40, 0), new float[]{0, 5, 10, 5}, 0), 5, 15, 25, 35);
    }

    @Test
    void aDashKeepsTheCornersItPasses() {
        Polylines corner = line(false, 0, 0, 10, 0, 10, 10);
        Polylines dashes = dasher.dash(corner, new float[]{15, 2}, 0);
        assertEquals(2, dashes.subpathCount());
        assertDash(dashes, 0, 0, 0, 0, 10, 0, 10, 10, 5, 15);
        assertDash(dashes, 1, 10, 7, 17, 10, 10, 20);
    }

    @Test
    void lastDashWeldedToTheFirstOnAClosedSubpath() {
        Polylines square = line(true, 0, 0, 10, 0, 10, 10, 0, 10);
        // Dashes at 0..12, 18..30 and 36..48 (past the end of 40): the last one goes on around the start to 12
        Polylines dashes = dasher.dash(square, new float[]{12, 6}, 0);
        assertEquals(2, dashes.subpathCount(), dashes.toString());
        assertDash(dashes, 0, 10, 8, 18, 10, 10, 20, 0, 10, 30);
        assertDash(dashes, 1, 0, 4, 36, 0, 0, 40, 10, 0, 50, 10, 2, 52);
        // Dashes at 0..15 and 25..40: the last one reaches the start, welded too
        dashes = dasher.dash(square, new float[]{15, 10}, 0);
        assertEquals(1, dashes.subpathCount(), dashes.toString());
        assertDash(dashes, 0, 5, 10, 25, 0, 10, 30, 0, 0, 40, 10, 0, 50, 10, 5, 55);
        // Dashes at 0..15 only: the first one alone
        dashes = dasher.dash(square, new float[]{15, 25}, 0);
        assertEquals(1, dashes.subpathCount(), dashes.toString());
        assertDash(dashes, 0, 0, 0, 0, 10, 0, 10, 10, 5, 15);
        // The pattern off at the start: nothing welded
        dashes = dasher.dash(square, new float[]{10, 10}, 10);
        assertEquals(2, dashes.subpathCount(), dashes.toString());
        assertDash(dashes, 0, 10, 0, 10, 10, 10, 20);
        assertDash(dashes, 1, 0, 10, 30, 0, 0, 40);
    }

    @Test
    void theFirstDashOfAClosedSubpathGoesOnAlongItsClosingSegment() {
        Polylines square = line(true, 0, 0, 10, 0, 10, 10, 0, 10);
        // Dash at 0..35, past the last point (30) along the closing segment
        Polylines dashes = dasher.dash(square, new float[]{35, 10}, 0);
        assertEquals(1, dashes.subpathCount(), dashes.toString());
        assertDash(dashes, 0, 0, 0, 0, 10, 0, 10, 10, 10, 20, 0, 10, 30, 0, 5, 35);
        // Dashes at 0..32 and 36..40: the last one welded to the first, around the square to its closing segment
        dashes = dasher.dash(square, new float[]{32, 4}, 0);
        assertEquals(1, dashes.subpathCount(), dashes.toString());
        assertDash(dashes, 0, 0, 4, 36, 0, 0, 40, 10, 0, 50, 10, 10, 60, 0, 10, 70, 0, 8, 72);
    }

    @Test
    void aClosedSubpathInsideASingleDashStaysClosed() {
        Polylines square = line(true, 0, 0, 10, 0, 10, 10, 0, 10);
        Polylines dashes = dasher.dash(square, new float[]{40, 5}, 0);
        assertEquals(1, dashes.subpathCount());
        assertTrue(dashes.isClosed(0));
        assertEquals(4, dashes.pointCount(0));
    }

    @Test
    void thePatternStartsAgainAtEachSubpath() {
        Polylines two = new Polylines();
        two.beginSubpath();
        two.addPoint(0, 0, false);
        two.addPoint(12, 0, false);
        two.endSubpath(false);
        two.beginSubpath();
        two.addPoint(0, 5, false);
        two.addPoint(12, 5, false);
        two.endSubpath(false);
        Polylines dashes = dasher.dash(two, new float[]{5, 5}, 0);
        assertEquals(4, dashes.subpathCount(), dashes.toString());
        assertDash(dashes, 2, 0, 5, 0, 5, 5, 5);
        assertDash(dashes, 3, 10, 5, 10, 12, 5, 12);
    }

    @Test
    void distancesOfTheLineAreKept() {
        Polylines line = new Polylines();
        // Starting at 105, three patterns into the line: the pattern starts with it
        line.beginSubpath(105);
        line.addPoint(0, 0, false);
        line.addPoint(0, 20, true);
        line.addPoint(0, 40, false);
        line.endSubpath(false);
        Polylines dashes = dasher.dash(line, new float[]{30, 5}, 0);
        assertEquals(2, dashes.subpathCount());
        // The smooth point inside a dash stays smooth
        assertDash(dashes, 0, 0, 0, 105, 0, 20, 125, 0, 30, 135);
        assertTrue(dashes.isSmooth(dashes.start(0) + 1));
        assertDash(dashes, 1, 0, 35, 140, 0, 40, 145);
    }

    @Test
    void tooManyDashesDrawTheLineSolidWithAWarning() {
        Polylines line = line(false, 0, 0, 1000, 0);
        List<LogEntry> entries = new CopyOnWriteArrayList<>();
        ILogListener listener = entries::add;
        Logger.AddListener(listener);
        Polylines out = new Polylines();
        try {
            OutputCapture.errorsOf(() -> dasher.dash(line, new float[]{0.001f, 0.001f}, 0, "the dense line", out));
        } finally {
            Logger.RemoveListener(listener);
        }
        assertEquals(1, out.subpathCount());
        assertEquals(2, out.pointCount());
        assertEquals(1, entries.stream().filter(entry -> entry.level().isProblem()
                && entry.message().contains("the dense line")).count());
        // Under the bound: dashed
        assertEquals(5000, dasher.dash(line, new float[]{0.1f, 0.1f}, 0).subpathCount(), 1);
    }

    @Test
    void wrongArgumentsAreRefused() {
        Polylines line = line(false, 0, 0, 10, 0);
        assertThrows(IllegalArgumentException.class, () -> dasher.dash(null, new float[]{1, 1}, 0));
        assertThrows(IllegalArgumentException.class, () -> dasher.dash(line, new float[]{1, 1}, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> dasher.dash(line, new float[]{1, 1}, 0, null, line));
        assertThrows(IllegalArgumentException.class, () -> dasher.dash(line, new float[]{1, 1}, 0, null, null));
    }

    @Test
    void dashingAllocatesNothingOnceGrown() {
        Polylines line = line(false, 0, 0, 100, 0, 100, 100, 0, 100);
        float[] pattern = {7, 3};
        dasher.dash(line, pattern, 0);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; i++)
                dasher.dash(line, pattern, i * 0.5f);
        }, 500);
    }
}
