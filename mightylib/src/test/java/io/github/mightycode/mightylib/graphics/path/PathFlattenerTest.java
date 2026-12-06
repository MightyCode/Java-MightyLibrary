package io.github.mightycode.mightylib.graphics.path;

import io.github.mightycode.mightylib.Allocations;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PathFlattenerTest {
    private final PathFlattener flattener = new PathFlattener();

    private static VectorPath cubic(float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3) {
        return new VectorPath.Builder().moveTo(x0, y0).cubicTo(x1, y1, x2, y2, x3, y3).build();
    }

    // Greatest distance from a point of the single curve of the path to its polyline, the curve sampled finely
    private static double maxDeviation(VectorPath path, Polylines polylines) {
        double[] p = new double[8];
        int degree = path.command(1) == VectorPath.QUAD_TO ? 2 : 3;
        for (int i = 0; i < path.coordinateCount(); i++)
            p[i] = path.coordinate(i);
        double worst = 0;
        int samples = 4000;
        for (int k = 0; k <= samples; k++) {
            double t = (double) k / samples;
            double mt = 1 - t;
            double x, y;
            if (degree == 2) {
                x = mt * mt * p[0] + 2 * mt * t * p[2] + t * t * p[4];
                y = mt * mt * p[1] + 2 * mt * t * p[3] + t * t * p[5];
            } else {
                x = mt * mt * mt * p[0] + 3 * mt * mt * t * p[2] + 3 * mt * t * t * p[4] + t * t * t * p[6];
                y = mt * mt * mt * p[1] + 3 * mt * mt * t * p[3] + 3 * mt * t * t * p[5] + t * t * t * p[7];
            }
            worst = Math.max(worst, distanceToPolyline(x, y, polylines));
        }
        return worst;
    }

    private static double distanceToPolyline(double x, double y, Polylines polylines) {
        double best = Double.MAX_VALUE;
        for (int i = 0; i + 1 < polylines.pointCount(); i++) {
            double ax = polylines.x(i), ay = polylines.y(i);
            double bx = polylines.x(i + 1), by = polylines.y(i + 1);
            double dx = bx - ax, dy = by - ay;
            double lengthSquared = dx * dx + dy * dy;
            double t = lengthSquared == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / lengthSquared));
            best = Math.min(best, Math.hypot(x - ax - dx * t, y - ay - dy * t));
        }
        return best;
    }

    private void assertWithinTolerance(VectorPath path, float tolerance) {
        Polylines polylines = flattener.flatten(path, tolerance);
        double deviation = maxDeviation(path, polylines);
        assertTrue(deviation <= tolerance * 1.001 + 1e-4,
                "deviation " + deviation + " above " + tolerance + " for " + path);
    }

    @Test
    void curvesStayWithinTheTolerance() {
        for (float tolerance : new float[]{1f, 0.25f, 0.01f}) {
            assertWithinTolerance(new VectorPath.Builder().moveTo(0, 0).quadTo(50, 120, 100, 0).build(), tolerance);
            assertWithinTolerance(cubic(0, 0, 30, 200, 70, -200, 100, 0), tolerance);
            // Loop
            assertWithinTolerance(cubic(0, 0, 150, 100, -50, 100, 100, 0), tolerance);
            // Cusp at t = 0.5
            assertWithinTolerance(cubic(0, 0, 100, 100, 0, 100, 100, 0), tolerance);
        }
    }

    @Test
    void aStraightCubicIsOneSegment() {
        Polylines polylines = flattener.flatten(cubic(0, 0, 10, 5, 20, 10, 30, 15), 0.01f);
        assertEquals(2, polylines.pointCount());
        assertEquals(1, PathFlattener.cubicSegments(0, 0, 10, 5, 20, 10, 30, 15, 0.001f));
    }

    @Test
    void aQuarterOfTheToleranceDoublesTheSegments() {
        VectorPath path = cubic(0, 0, 300, 400, -100, 400, 200, 0);
        int coarse = flattener.flatten(path, 0.1f).pointCount() - 1;
        int fine = flattener.flatten(path, 0.025f).pointCount() - 1;
        double ratio = (double) fine / coarse;
        assertTrue(ratio > 1.8 && ratio < 2.2, coarse + " then " + fine + " segments");
    }

    @Test
    void segmentsAreBounded() {
        assertEquals(PathFlattener.MAX_CURVE_SEGMENTS,
                PathFlattener.cubicSegments(0, 0, 1e6f, 1e6f, -1e6f, 1e6f, 0, 0, 1e-6f));
        assertEquals(1, PathFlattener.quadSegments(0, 0, 0, 0, 0, 0, 1f));
    }

    @Test
    void pointsInsideACurveAreSmooth() {
        VectorPath path = new VectorPath.Builder().moveTo(0, 0).lineTo(10, 0).quadTo(20, 10, 30, 0).lineTo(40, 0)
                .build();
        Polylines polylines = flattener.flatten(path, 0.01f);
        int last = polylines.pointCount() - 1;
        assertFalse(polylines.isSmooth(0));
        assertFalse(polylines.isSmooth(1));
        for (int i = 2; i < last - 1; i++)
            assertTrue(polylines.isSmooth(i), "point " + i);
        assertFalse(polylines.isSmooth(last - 1));
        assertFalse(polylines.isSmooth(last));
    }

    @Test
    void subpathsAreClosedOrOpen() {
        VectorPath path = new VectorPath.Builder()
                .moveTo(0, 0).lineTo(10, 0).lineTo(10, 10).lineTo(0, 0).close()
                .moveTo(20, 0).lineTo(30, 0)
                .build();
        Polylines polylines = flattener.flatten(path, 0.1f);
        assertEquals(2, polylines.subpathCount());
        assertTrue(polylines.isClosed(0));
        // The last point, equal to the first, is the closing segment
        assertEquals(3, polylines.pointCount(0));
        assertEquals(20 + (float) Math.hypot(10, 10), polylines.length(0), 1e-4f);
        assertFalse(polylines.isClosed(1));
        assertEquals(3, polylines.start(1));
        assertEquals(2, polylines.pointCount(1));
        assertEquals(10, polylines.length(1));
    }

    @Test
    void distancesRunAlongEachSubpath() {
        VectorPath path = new VectorPath.Builder()
                .moveTo(0, 0).lineTo(3, 4).lineTo(3, 10)
                .moveTo(100, 0).lineTo(101, 0)
                .build();
        Polylines polylines = flattener.flatten(path, 0.1f);
        assertEquals(0, polylines.distance(0));
        assertEquals(5, polylines.distance(1));
        assertEquals(11, polylines.distance(2));
        assertEquals(0, polylines.distance(3));
        assertEquals(1, polylines.distance(4));
        assertEquals(12, polylines.totalLength());
    }

    @Test
    void repeatedPointsAreDropped() {
        VectorPath path = new VectorPath.Builder().moveTo(0, 0).lineTo(0, 0).lineTo(5, 0).lineTo(5, 0).build();
        assertEquals(2, flattener.flatten(path, 0.1f).pointCount());
    }

    @Test
    void theToleranceMustBePositive() {
        VectorPath path = cubic(0, 0, 1, 1, 2, 1, 3, 0);
        assertThrows(IllegalArgumentException.class, () -> flattener.flatten(path, 0));
        assertThrows(IllegalArgumentException.class, () -> flattener.flatten(path, -1));
        assertThrows(IllegalArgumentException.class, () -> flattener.flatten(path, Float.NaN));
    }

    @Test
    void flatteningAgainAllocatesNothing() {
        VectorPath path = new VectorPath.Builder()
                .moveTo(0, 0).cubicTo(30, 200, 70, -200, 100, 0).quadTo(150, 50, 200, 0).close()
                .moveTo(300, 0).lineTo(400, 10)
                .build();
        flattener.flatten(path, 0.05f);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; i++)
                flattener.flatten(path, 0.05f);
        }, 500);
    }

    @Test
    void polylinesRefuseMisuse() {
        Polylines polylines = new Polylines();
        assertThrows(IllegalStateException.class, () -> polylines.addPoint(0, 0, false));
        assertThrows(IllegalStateException.class, () -> polylines.endSubpath(false));
        polylines.beginSubpath();
        assertThrows(IllegalStateException.class, polylines::beginSubpath);
        polylines.endSubpath(true);
        // A subpath without any point is dropped
        assertEquals(0, polylines.subpathCount());
    }
}
