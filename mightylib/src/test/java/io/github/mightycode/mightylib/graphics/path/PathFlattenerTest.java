package io.github.mightycode.mightylib.graphics.path;

import io.github.mightycode.mightylib.Allocations;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
    void aSubpathDrawnWithoutLengthIsADotToTheRight() {
        // Closed at once, a line and a curve back on their point
        Polylines dots = flattener.flatten(new VectorPath.Builder().moveTo(1, 2).close().moveTo(3, 4).lineTo(3, 4)
                .moveTo(5, 6).cubicTo(5, 6, 5, 6, 5, 6).lineTo(5, 6).close().build(), 0.1f);
        assertEquals(3, dots.subpathCount());
        for (int s = 0; s < 3; s++) {
            assertTrue(dots.isDot(s) && !dots.isClosed(s), "dot " + s);
            assertEquals(1, dots.directionX(s));
            assertEquals(0, dots.directionY(s));
            assertEquals(1 + 2 * s, dots.x(dots.start(s)));
        }
        // Neither a move alone nor a line with a length
        Polylines others = new Polylines();
        flattener.flatten(new byte[]{VectorPath.MOVE_TO, VectorPath.MOVE_TO, VectorPath.LINE_TO, VectorPath.CLOSE,
                VectorPath.MOVE_TO}, 5, new float[]{1, 1, 2, 2, 3, 2, 9, 9}, 0.1f, others);
        assertEquals(3, others.subpathCount());
        for (int s = 0; s < 3; s++)
            assertTrue(!others.isDot(s), "no dot " + s);
        assertTrue(others.isClosed(1));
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

    // ---- Crop to view ----

    // A circle of radius 50 around the origin, from (50, 0), four cubics of a quarter
    private static VectorPath circle() {
        return new VectorPath.Builder().moveTo(50, 0).arcTo(50, 50, 0, false, true, -50, 0)
                .arcTo(50, 50, 0, false, true, 50, 0).close().build();
    }

    // The points of the polylines inside the crop, as "x,y" strings
    private static java.util.List<String> pointsIn(Polylines polylines, PathCrop crop) {
        java.util.List<String> points = new java.util.ArrayList<>();
        for (int i = 0; i < polylines.pointCount(); i++) {
            if (!crop.excludes(polylines.x(i), polylines.y(i), polylines.x(i), polylines.y(i)))
                points.add(polylines.x(i) + "," + polylines.y(i));
        }
        return points;
    }

    @Test
    void aCropKeepsThePointsItSeesAndChordsTheRest() {
        PathCrop crop = new PathCrop(40, -10, 60, 10);
        Polylines whole = new Polylines(), cropped = new Polylines();
        flattener.flatten(circle(), 0.01f, whole);
        flattener.flatten(circle(), 0.01f, crop, cropped);
        assertEquals(pointsIn(whole, crop), pointsIn(cropped, crop));
        assertFalse(pointsIn(cropped, crop).isEmpty());
        // The two quarters on the left (x <= 0) are their chords: one point each
        assertTrue(cropped.pointCount() < whole.pointCount() / 2 + 3,
                cropped.pointCount() + " of " + whole.pointCount());
        // Nothing out of the crop is farther than the control points of the curves
        for (int i = 0; i < cropped.pointCount(); i++)
            assertTrue(Math.abs(cropped.x(i)) <= 50.001f && Math.abs(cropped.y(i)) <= 50.001f);
        // Without a crop, the same points
        Polylines none = new Polylines();
        flattener.flatten(circle(), 0.01f, null, none);
        assertEquals(pointsIn(whole, new PathCrop(-1e9f, -1e9f, 1e9f, 1e9f)),
                pointsIn(none, new PathCrop(-1e9f, -1e9f, 1e9f, 1e9f)));
    }

    // A curve replaced by its chord counts its true length along the subpath
    @Test
    void aChordKeepsTheTrueLengthOfItsCurve() {
        VectorPath path = new VectorPath.Builder().moveTo(-100, 0).cubicTo(-100, 80, -30, 80, -20, 0)
                .cubicTo(-10, -80, 60, 10, 50, 40).build();
        Polylines cropped = new Polylines(), fine = new Polylines();
        flattener.flatten(path, 0.01f, new PathCrop(30, 20, 60, 50), cropped);
        // The first curve, out of the crop: one segment, at the true length of the curve
        assertEquals(-20f, cropped.x(1));
        double first = CurveLength.Cubic(-100, 0, -100, 80, -30, 80, -20, 0);
        assertEquals(first, cropped.distance(1), 1e-6 * first);
        // The true length is the limit of fine polylines
        flattener.flatten(cubic(-100, 0, -100, 80, -30, 80, -20, 0), 1e-4f, fine);
        assertEquals(fine.length(0), first, 1e-5 * first);
        // Straight and parabolic curves: their exact lengths
        assertEquals(3.0, CurveLength.Cubic(0, 0, 1, 0, 2, 0, 3, 0), 1e-12);
        assertEquals(0.0, CurveLength.Cubic(5, 5, 5, 5, 5, 5, 5, 5));
        // y = x^2 from 0 to 1 (P0 (0, 0), P1 (0.5, 0), P2 (1, 1)): (2 sqrt 5 + asinh 2) / 4
        double parabola = (2 * Math.sqrt(5) + Math.log(2 + Math.sqrt(5))) / 4;
        assertEquals(parabola, CurveLength.Quad(0, 0, 0.5, 0, 1, 1), 1e-12);
        // A cusp: (0, 0) (1, 1) (0, 1) (1, 0), measured as fine polylines
        flattener.flatten(cubic(0, 0, 1, 1, 0, 1, 1, 0), 1e-6f, fine);
        assertEquals(fine.length(0), CurveLength.Cubic(0, 0, 1, 1, 0, 1, 1, 0), 1e-5);
        // A closed subpath whose last curve is a chord back to its start: its length holds it
        VectorPath loop = new VectorPath.Builder().moveTo(0, 0).lineTo(10, 0)
                .cubicTo(10, -50, 0, -50, 0, 0).close().build();
        flattener.flatten(loop, 0.01f, new PathCrop(2, 1, 8, 3), cropped);
        assertEquals(10 + CurveLength.Cubic(10, 0, 10, -50, 0, -50, 0, 0), cropped.length(0), 1e-4);
    }

    // A curve seen, cut differently by two crops, ends at its true length in both: the dashes after it do not move
    // with the region
    @Test
    void aCurveSeenEndsAtItsTrueLengthWhateverTheCrop() {
        VectorPath path = new VectorPath.Builder().moveTo(0, 0).cubicTo(0, 600, 1000, 600, 1000, 0)
                .lineTo(1000, -100).build();
        double curve = CurveLength.Cubic(0, 0, 0, 600, 1000, 600, 1000, 0);
        // Around its top (500, 450), around its point at t = 1/4 (156.25, 337.5)
        PathCrop[] crops = {new PathCrop(490, 440, 510, 460), new PathCrop(140, 320, 180, 360)};
        int[] points = new int[crops.length];
        for (int i = 0; i < crops.length; ++i) {
            Polylines cropped = new Polylines();
            flattener.flatten(path, 0.01f, crops[i], cropped);
            points[i] = cropped.pointCount();
            int end = -1;
            for (int point = 0; point < cropped.pointCount(); ++point) {
                if (cropped.x(point) == 1000f && cropped.y(point) == 0f)
                    end = point;
            }
            assertTrue(end > 0);
            assertEquals(curve, cropped.distance(end), 1e-6 * curve, "crop " + i);
            assertEquals(curve + 100, cropped.distance(cropped.pointCount() - 1), 1e-6 * curve, "crop " + i);
        }
        // Not the same cuts
        assertNotEquals(points[0], points[1]);
    }

    // The winding inside the crop is the same with or without it (the chords stay out of it)
    @Test
    void aCropKeepsTheWindingInsideIt() {
        java.util.Random random = new java.util.Random(7);
        for (int round = 0; round < 20; round++) {
            VectorPath.Builder builder = new VectorPath.Builder().moveTo(random.nextFloat() * 100,
                    random.nextFloat() * 100);
            for (int c = 0; c < 6; c++)
                builder.cubicTo(random.nextFloat() * 100, random.nextFloat() * 100, random.nextFloat() * 100,
                        random.nextFloat() * 100, random.nextFloat() * 100, random.nextFloat() * 100);
            VectorPath path = builder.close().build();
            float x = random.nextFloat() * 80, y = random.nextFloat() * 80;
            PathCrop crop = new PathCrop(x, y, x + 20, y + 20);
            Polylines whole = new Polylines(), cropped = new Polylines();
            flattener.flatten(path, 0.05f, whole);
            flattener.flatten(path, 0.05f, crop, cropped);
            for (int i = 0; i <= 20; i++) {
                for (int j = 0; j <= 20; j++) {
                    double px = x + i + 0.013, py = y + j + 0.017;
                    assertEquals(FillChecks.winding(whole, px, py), FillChecks.winding(cropped, px, py),
                            "round " + round + " at " + px + ", " + py);
                }
            }
        }
    }

    // A curve across a deep zoom: beyond the bound of the segments without a crop, within the tolerance in the crop
    @Test
    void aCurveAcrossTheCropStaysWithinTheToleranceThere() {
        // Its apex at the origin (t = 1/2, a radius of curvature of 333); 12 248 segments at this tolerance. The crop
        // around the middle of a segment cut at the bound without a crop (t = 1/2 + 1/8192): 9e-5 from the curve
        double[] p = {-1000, -1500, -1000 / 3.0, 500, 1000 / 3.0, 500, 1000, -1500};
        VectorPath path = cubic((float) p[0], (float) p[1], (float) p[2], (float) p[3], (float) p[4], (float) p[5],
                (float) p[6], (float) p[7]);
        float tolerance = 1e-5f;
        double t0 = 0.5 + 0.5 / PathFlattener.MAX_CURVE_SEGMENTS;
        float cx = (float) point(p, t0, 0), cy = (float) point(p, t0, 1);
        PathCrop crop = new PathCrop(cx - 0.01f, cy - 0.01f, cx + 0.01f, cy + 0.01f);
        Polylines whole = new Polylines(), cropped = new Polylines();
        flattener.flatten(path, tolerance, whole);
        flattener.flatten(path, tolerance, crop, cropped);
        double wholeWorst = 0, croppedWorst = 0;
        for (int k = -2000; k <= 2000; k++) {
            double t = t0 + k * 3e-9;
            double px = point(p, t, 0), py = point(p, t, 1);
            if (crop.excludes(px, py, px, py))
                continue;
            wholeWorst = Math.max(wholeWorst, distanceToPolyline(px, py, whole));
            croppedWorst = Math.max(croppedWorst, distanceToPolyline(px, py, cropped));
        }
        assertTrue(wholeWorst > tolerance, "without a crop " + wholeWorst);
        assertTrue(croppedWorst <= tolerance * 1.01, "with a crop " + croppedWorst);
        // Few points out of the crop: the halves there are chords
        assertTrue(cropped.pointCount() < 4 * PathFlattener.MAX_CURVE_SEGMENTS, cropped.toString());
        // The same length along it (chords at their true lengths)
        assertEquals(CurveLength.Cubic(p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7]), cropped.length(0), 1e-3);
    }

    // A coordinate (0: x, 1: y) of the cubic of these 8 values at t
    private static double point(double[] p, double t, int axis) {
        double mt = 1 - t;
        return mt * mt * mt * p[axis] + 3 * mt * mt * t * p[2 + axis] + 3 * mt * t * t * p[4 + axis]
                + t * t * t * p[6 + axis];
    }

    // A crop over the whole curve at a tolerance far too fine: halved MAX_CROP_SPLITS times at most
    @Test
    void theHalvingsOfACurveAreBounded() {
        VectorPath path = cubic(0, 0, 0, 100, 100, 100, 100, 0);
        Polylines cropped = new Polylines();
        flattener.flatten(path, 1e-12f, new PathCrop(-10, -10, 110, 110), cropped);
        assertTrue(cropped.pointCount() > PathFlattener.MAX_CURVE_SEGMENTS);
        assertTrue(cropped.pointCount() <= (PathFlattener.MAX_CROP_SPLITS + 1) * PathFlattener.MAX_CURVE_SEGMENTS + 1,
                cropped.toString());
        // Inside the curve every point is smooth, its end is not
        for (int i = 1; i < cropped.pointCount() - 1; i++)
            assertTrue(cropped.isSmooth(i), "point " + i);
        assertFalse(cropped.isSmooth(cropped.pointCount() - 1));
    }

    // The dashes of a circle seen in part: the same with or without the crop, within the tolerance
    @Test
    void dashesInTheCropAreThoseOfTheWholePath() {
        PathCrop crop = new PathCrop(40, -30, 60, 30);
        float tolerance = 0.01f;
        Polylines whole = new Polylines(), cropped = new Polylines();
        flattener.flatten(circle(), tolerance, whole);
        flattener.flatten(circle(), tolerance, crop, cropped);
        PathDasher dasher = new PathDasher();
        float[] pattern = {3, 2};
        Polylines wholeDashes = new Polylines(), croppedDashes = new Polylines();
        dasher.dash(whole, pattern, 0.5f, "whole", wholeDashes);
        dasher.dash(cropped, pattern, 0.5f, "cropped", croppedDashes);
        java.util.List<float[]> expected = dashStartsIn(wholeDashes, crop), actual = dashStartsIn(croppedDashes, crop);
        assertEquals(expected.size(), actual.size());
        assertTrue(expected.size() > 10);
        // Past the two chords, the polylines of the whole circle are a little shorter than its curves
        for (int d = 0; d < expected.size(); d++) {
            assertEquals(expected.get(d)[0], actual.get(d)[0], 2 * tolerance, "dash " + d);
            assertEquals(expected.get(d)[1], actual.get(d)[1], 2 * tolerance, "dash " + d);
        }
    }

    // The first point of each dash inside the crop
    private static java.util.List<float[]> dashStartsIn(Polylines dashes, PathCrop crop) {
        java.util.List<float[]> starts = new java.util.ArrayList<>();
        for (int s = 0; s < dashes.subpathCount(); s++) {
            int first = dashes.start(s);
            float x = dashes.x(first), y = dashes.y(first);
            if (!crop.excludes(x, y, x, y))
                starts.add(new float[]{x, y});
        }
        starts.sort((a, b) -> a[1] != b[1] ? Float.compare(a[1], b[1]) : Float.compare(a[0], b[0]));
        return starts;
    }
}
