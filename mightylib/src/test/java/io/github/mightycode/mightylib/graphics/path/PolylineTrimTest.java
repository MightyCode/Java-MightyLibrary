package io.github.mightycode.mightylib.graphics.path;

import io.github.mightycode.mightylib.Allocations;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Trim of polylines to a part of their length, checked point by point with their distances
class PolylineTrimTest {
    private static final float EPSILON = 1e-4f;

    private final PolylineTrim trim = new PolylineTrim();

    private static void subpath(Polylines polylines, boolean closed, float... coordinates) {
        polylines.beginSubpath();
        for (int i = 0; i < coordinates.length; i += 2)
            polylines.addPoint(coordinates[i], coordinates[i + 1], false);
        polylines.endSubpath(closed);
    }

    private static Polylines line(boolean closed, float... coordinates) {
        Polylines polylines = new Polylines();
        subpath(polylines, closed, coordinates);
        return polylines;
    }

    // The subpath is open and made of these points (x, y, distance)
    private static void assertPiece(Polylines pieces, int subpath, float... points) {
        assertFalse(pieces.isClosed(subpath), "piece " + subpath + " is open");
        assertEquals(points.length / 3, pieces.pointCount(subpath), "points of piece " + subpath + ": " + pieces);
        int start = pieces.start(subpath);
        for (int i = 0; i < points.length / 3; i++) {
            assertEquals(points[i * 3], pieces.x(start + i), EPSILON, "x of point " + i + " of piece " + subpath);
            assertEquals(points[i * 3 + 1], pieces.y(start + i), EPSILON, "y of point " + i + " of piece " + subpath);
            assertEquals(points[i * 3 + 2], pieces.distance(start + i), EPSILON,
                    "distance of point " + i + " of piece " + subpath);
        }
    }

    @Test
    void halfOfALine() {
        Polylines pieces = trim.trim(line(false, 0, 0, 100, 0), 0, 0.5f, 0);
        assertEquals(1, pieces.subpathCount());
        assertPiece(pieces, 0, 0, 0, 0, 50, 0, 50);
    }

    @Test
    void middleOfAPolylineKeepsItsCornersAndDistances() {
        // 0,0 → 100,0 → 100,100: length 200, part [50, 150]
        Polylines pieces = trim.trim(line(false, 0, 0, 100, 0, 100, 100), 0.25f, 0.75f, 0);
        assertEquals(1, pieces.subpathCount());
        assertPiece(pieces, 0, 50, 0, 50, 100, 0, 100, 100, 50, 150);
    }

    @Test
    void wholeKeepsEverything() {
        Polylines square = line(true, 0, 0, 10, 0, 10, 10, 0, 10);
        Polylines pieces = trim.trim(square, 0, 1, 0.3f);
        assertEquals(1, pieces.subpathCount());
        assertTrue(pieces.isClosed(0));
        assertEquals(4, pieces.pointCount(0));
        assertEquals(40, pieces.length(0), EPSILON);
    }

    @Test
    void startEqualToEndKeepsNothing() {
        assertEquals(0, trim.trim(line(false, 0, 0, 100, 0), 0.4f, 0.4f, 0).subpathCount());
        assertEquals(0, trim.trim(line(false, 0, 0, 100, 0), 2, 3, 0).subpathCount());
    }

    @Test
    void startAfterEndIsSwapped() {
        assertPiece(trim.trim(line(false, 0, 0, 100, 0), 0.75f, 0.25f, 0), 0, 25, 0, 25, 75, 0, 75);
    }

    @Test
    void fractionsOutsideOfTheRangeAreClamped() {
        assertPiece(trim.trim(line(false, 0, 0, 100, 0), -1, 0.5f, 0), 0, 0, 0, 0, 50, 0, 50);
        assertPiece(trim.trim(line(false, 0, 0, 100, 0), 0.5f, 7, 0), 0, 50, 0, 50, 100, 0, 100);
    }

    @Test
    void offsetIsTakenModuloOne() {
        assertPiece(trim.trim(line(false, 0, 0, 100, 0), 0, 0.25f, 1.5f), 0, 50, 0, 50, 75, 0, 75);
        assertPiece(trim.trim(line(false, 0, 0, 100, 0), 0, 0.25f, -0.25f), 0, 75, 0, 75, 100, 0, 100);
    }

    @Test
    void openLineWrapsIntoTwoPiecesInItsOrder() {
        // [0.8, 1.2]: [0, 20] then [80, 100]
        Polylines pieces = trim.trim(line(false, 0, 0, 100, 0), 0, 0.4f, 0.8f);
        assertEquals(2, pieces.subpathCount());
        assertPiece(pieces, 0, 0, 0, 0, 20, 0, 20);
        assertPiece(pieces, 1, 80, 0, 80, 100, 0, 100);
    }

    @Test
    void closedSubpathCutThroughItsStartIsOnePieceWithAJoin() {
        // Square of side 10 (length 40) from 0,0; part [30, 50]: from 0,10 through 0,0 to 10,0
        Polylines pieces = trim.trim(line(true, 0, 0, 10, 0, 10, 10, 0, 10), 0, 0.5f, 0.75f);
        assertEquals(1, pieces.subpathCount());
        assertPiece(pieces, 0, 0, 10, 30, 0, 0, 40, 10, 0, 50);
        assertFalse(pieces.isSmooth(pieces.start(0) + 1), "the start point is a corner");
    }

    @Test
    void circleCutThroughZero() {
        Polylines circle = new Polylines();
        circle.beginSubpath();
        for (int i = 0; i < 64; i++) {
            double angle = 2 * Math.PI * i / 64;
            circle.addPoint((float) (10 * Math.cos(angle)), (float) (10 * Math.sin(angle)), true);
        }
        circle.endSubpath(true);
        float length = circle.length(0);
        Polylines pieces = trim.trim(circle, 0, 0.2f, 0.9f);
        assertEquals(1, pieces.subpathCount());
        int first = pieces.start(0), last = first + pieces.pointCount(0) - 1;
        assertEquals(0.9f * length, pieces.distance(first), 1e-3f);
        assertEquals(1.1f * length, pieces.distance(last), 1e-3f);
        assertEquals(0.2f * length, pieces.length(0), 1e-3f);
        // Every point on the circle, through 10,0
        boolean throughStart = false;
        for (int i = first; i <= last; i++) {
            assertEquals(10, Math.hypot(pieces.x(i), pieces.y(i)), 0.05);
            throughStart |= pieces.x(i) == 10 && pieces.y(i) == 0;
        }
        assertTrue(throughStart);
    }

    @Test
    void severalSubpathsAreCountedEndToEnd() {
        // Two lines of 100 then a closed square of 40: length 240
        Polylines polylines = new Polylines();
        subpath(polylines, false, 0, 0, 100, 0);
        subpath(polylines, false, 0, 10, 100, 10);
        subpath(polylines, true, 0, 20, 10, 20, 10, 30, 0, 30);
        // [60, 240]: the end of the first line, the second one, the square whole and still closed
        Polylines pieces = trim.trim(polylines, 0.25f, 1, 0);
        assertEquals(3, pieces.subpathCount());
        assertPiece(pieces, 0, 60, 0, 60, 100, 0, 100);
        assertPiece(pieces, 1, 0, 10, 0, 100, 10, 100);
        assertTrue(pieces.isClosed(2));
        // [220, 280]: the end of the square, then wrapped to the start of the first line (two pieces: not a lone
        // closed subpath)
        pieces = trim.trim(polylines, 0, 0.25f, 220 / 240f);
        assertEquals(2, pieces.subpathCount());
        assertPiece(pieces, 0, 0, 0, 0, 40, 0, 40);
        assertPiece(pieces, 1, 10, 30, 20, 0, 30, 30, 0, 20, 40);
    }

    @Test
    void partOfASequence() {
        // The line is the second half of a sequence: [0.25, 0.75] of the sequence = its first half
        Polylines out = new Polylines();
        trim.trim(line(false, 0, 0, 100, 0), 0.25f, 0.75f, 0, 0.5f, 1, out);
        assertPiece(out, 0, 0, 0, 0, 50, 0, 50);
        // Outside of the part: nothing
        trim.trim(line(false, 0, 0, 100, 0), 0, 0.4f, 0, 0.5f, 1, out);
        assertEquals(0, out.subpathCount());
        // A part of the sequence wrapped past its end: [0.9, 1.3] = [0, 0.3] then [0.9, 1] of the sequence; the line
        // is [0, 0.5]: its [0, 60]
        trim.trim(line(false, 0, 0, 100, 0), 0, 0.4f, 0.9f, 0, 0.5f, out);
        assertEquals(1, out.subpathCount());
        assertPiece(out, 0, 0, 0, 0, 60, 0, 60);
        // A lone closed subpath that is not the whole sequence is not welded
        trim.trim(line(true, 0, 0, 10, 0, 10, 10, 0, 10), 0, 0.5f, 0.75f, 0, 0.99f, out);
        assertEquals(2, out.subpathCount());
    }

    @Test
    void invalidArguments() {
        Polylines line = line(false, 0, 0, 10, 0);
        assertThrows(IllegalArgumentException.class, () -> trim.trim(null, 0, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> trim.trim(line, Float.NaN, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> trim.trim(line, 0, 1, Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> trim.trim(line, 0, 1, 0, line));
        assertThrows(IllegalArgumentException.class, () -> trim.trim(line, 0, 1, 0, 0.5f, 0.2f, new Polylines()));
        assertThrows(IllegalArgumentException.class, () -> trim.trim(line, 0, 1, 0, -0.1f, 1, new Polylines()));
    }

    @Test
    void trimAllocatesNothingOnceGrown() {
        Polylines polylines = new Polylines();
        subpath(polylines, false, 0, 0, 100, 0, 100, 100, 0, 100);
        subpath(polylines, true, 0, 200, 50, 200, 50, 250);
        trim.trim(polylines, 0, 0.6f, 0);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; i++)
                trim.trim(polylines, 0.1f, 0.7f, i * 0.01f);
        }, 500);
    }
}
