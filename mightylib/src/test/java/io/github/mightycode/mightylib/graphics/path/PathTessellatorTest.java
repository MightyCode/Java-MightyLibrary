package io.github.mightycode.mightylib.graphics.path;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

import static io.github.mightycode.mightylib.graphics.path.FillChecks.assertConsistent;
import static io.github.mightycode.mightylib.graphics.path.FillChecks.covers;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Written cases of the fill, then properties checked on random paths of a fixed seed against the winding numbers of
// their polylines sampled on a grid
class PathTessellatorTest {
    private static final double AREA_EPSILON = 1e-3;

    private final PathTessellator tessellator = new PathTessellator();

    // Exactly on a half, a hair above and below it, and anywhere, up to the largest grid: the products pass a long
    @Test
    void aCrossingIsRoundedHalfUpExactly() {
        assertEquals(3, PathTessellator.roundCrossing(2, 1, 1, 2), "2.5");
        assertEquals(3, PathTessellator.roundCrossing(3, 1, -1, 2), "2.5, from above");

        Random random = new Random(7);
        for (int test = 0; test < 200_000; test++) {
            long base = random.nextInt(1 << 25), end = random.nextInt(1 << 25);
            long denominator = 2 + (long) (random.nextDouble() * (1L << (1 + random.nextInt(50))));
            long numerator = 1 + (long) (random.nextDouble() * (denominator - 1));
            long delta = end - base;
            if (test % 2 == 0 && delta != 0) {
                // The numerator that puts the crossing nearest to a half
                double half = Math.floor(random.nextDouble() * Math.abs(delta)) + 0.5;
                numerator = Math.round(half / Math.abs(delta) * denominator);
                numerator = Math.max(1, Math.min(denominator - 1, numerator));
            }
            BigInteger exact = BigInteger.valueOf(base).multiply(BigInteger.valueOf(denominator))
                    .add(BigInteger.valueOf(numerator).multiply(BigInteger.valueOf(delta)));
            BigInteger rounded = exact.shiftLeft(1).add(BigInteger.valueOf(denominator))
                    .divide(BigInteger.valueOf(denominator).shiftLeft(1));
            assertEquals(rounded.intValueExact(), PathTessellator.roundCrossing(base, numerator, delta, denominator),
                    base + " + " + numerator + " * " + delta + " / " + denominator);
        }
    }

    // Polylines of closed subpaths, each given as x, y pairs
    private static Polylines polylines(float[]... subpaths) {
        Polylines polylines = new Polylines();
        for (float[] subpath : subpaths) {
            polylines.beginSubpath();
            for (int i = 0; i < subpath.length; i += 2)
                polylines.addPoint(subpath[i], subpath[i + 1], false);
            polylines.endSubpath(true);
        }
        return polylines;
    }

    // Square from (x, y), counter-clockwise with y up unless reversed
    private static float[] square(float x, float y, float size, boolean reversed) {
        return reversed
                ? new float[]{x, y, x, y + size, x + size, y + size, x + size, y}
                : new float[]{x, y, x + size, y, x + size, y + size, x, y + size};
    }

    private FillGeometry fill(Polylines polylines, EFillRule rule) {
        FillGeometry geometry = tessellator.fill(polylines, rule);
        assertConsistent(polylines, rule, 0, geometry);
        return geometry;
    }

    // ---- Written cases ----

    @Test
    void aSquareIsTwoTriangles() {
        FillGeometry geometry = fill(polylines(square(0, 0, 10, false)), EFillRule.NON_ZERO);
        assertEquals(6, geometry.indexCount());
        assertEquals(100, geometry.area(), AREA_EPSILON);
        assertEquals(1, geometry.outline().subpathCount());
        // Either way round, the same area
        assertEquals(100, fill(polylines(square(0, 0, 10, true)), EFillRule.EVEN_ODD).area(), AREA_EPSILON);
    }

    @Test
    void anLShape() {
        float[] l = {0, 0, 6, 0, 6, 2, 2, 2, 2, 8, 0, 8};
        FillGeometry geometry = fill(polylines(l), EFillRule.NON_ZERO);
        assertEquals(12 + 12, geometry.area(), AREA_EPSILON);
        assertEquals(4 * 3, geometry.indexCount());
    }

    @Test
    void polygonsOfEitherWindingKeepTheirArea() {
        // The cases of the former ear clipping of Polygon: a triangle, a hexagon, an L walked clockwise
        float[] triangle = {0, 0, 1, 0, 0, 1};
        FillGeometry geometry = fill(polylines(triangle), EFillRule.NON_ZERO);
        assertEquals(3, geometry.indexCount());
        assertEquals(0.5, geometry.area(), AREA_EPSILON);
        float[] hexagon = {2, 0, 1, 1.5f, -1, 1.5f, -2, 0, -1, -1.5f, 1, -1.5f};
        geometry = fill(polylines(hexagon), EFillRule.NON_ZERO);
        assertEquals(4 * 3, geometry.indexCount());
        assertEquals(9, geometry.area(), AREA_EPSILON);
        float[] clockwise = {0, 2, 1, 2, 1, 1, 2, 1, 2, 0, 0, 0};
        geometry = fill(polylines(clockwise), EFillRule.EVEN_ODD);
        assertEquals(4 * 3, geometry.indexCount());
        assertEquals(3, geometry.area(), AREA_EPSILON);
    }

    @Test
    void ringsUnderBothRules() {
        // Inner square the other way round: a hole under both rules
        Polylines opposite = polylines(square(0, 0, 10, false), square(2, 2, 6, true));
        assertEquals(64, fill(opposite, EFillRule.NON_ZERO).area(), AREA_EPSILON);
        assertEquals(64, fill(opposite, EFillRule.EVEN_ODD).area(), AREA_EPSILON);
        assertEquals(2, tessellator.fill(opposite, EFillRule.NON_ZERO).outline().subpathCount());
        // Same way round: filled under non-zero (winding 2), a hole under even-odd
        Polylines same = polylines(square(0, 0, 10, false), square(2, 2, 6, false));
        assertEquals(100, fill(same, EFillRule.NON_ZERO).area(), AREA_EPSILON);
        assertEquals(1, tessellator.fill(same, EFillRule.NON_ZERO).outline().subpathCount());
        assertEquals(64, fill(same, EFillRule.EVEN_ODD).area(), AREA_EPSILON);
    }

    @Test
    void aHoleInAHole() {
        Polylines nested = polylines(square(0, 0, 10, false), square(1, 1, 8, true), square(3, 3, 4, false));
        assertEquals(100 - 64 + 16, fill(nested, EFillRule.NON_ZERO).area(), AREA_EPSILON);
        assertEquals(100 - 64 + 16, fill(nested, EFillRule.EVEN_ODD).area(), AREA_EPSILON);
        assertEquals(3, tessellator.fill(nested, EFillRule.EVEN_ODD).outline().subpathCount());
    }

    @Test
    void manySeparateSubpathsInsideAndBesideAnother() {
        // A square of 240 holding 12 x 12 squares of 10, every other one the other way round, and 10 squares beside it
        float[][] subpaths = new float[1 + 144 + 10][];
        subpaths[0] = square(0, 0, 240, false);
        for (int i = 0; i < 144; i++)
            subpaths[1 + i] = square(5 + 20 * (i % 12), 5 + 20 * (i / 12), 10, i % 2 == 1);
        for (int i = 0; i < 10; i++)
            subpaths[145 + i] = square(260, 5 + 20 * i, 10, i % 2 == 1);
        Polylines many = polylines(subpaths);
        // Under non-zero, the squares the other way round are holes, the others are filled twice (the positions are
        // floats: an error relative to the area)
        assertEquals(240 * 240 - 72 * 100 + 1000, fill(many, EFillRule.NON_ZERO).area(), 1e-5 * 240 * 240);
        assertEquals(240 * 240 - 144 * 100 + 1000, fill(many, EFillRule.EVEN_ODD).area(), 1e-5 * 240 * 240);
    }

    private static float[] star(float radius) {
        float[] star = new float[10];
        for (int i = 0; i < 5; i++) {
            double angle = Math.PI / 2 + i * 4 * Math.PI / 5;
            star[i * 2] = (float) (radius * Math.cos(angle));
            star[i * 2 + 1] = (float) (radius * Math.sin(angle));
        }
        return star;
    }

    @Test
    void aFivePointedStarIsFullUnderNonZeroAndHollowUnderEvenOdd() {
        Polylines star = polylines(star(10));
        FillGeometry full = fill(star, EFillRule.NON_ZERO);
        double fullArea = full.area();
        assertTrue(covers(full, 0, 0));
        // The outline of the full star: one ring of 10 points
        assertEquals(1, full.outline().subpathCount());
        assertEquals(10, full.outline().pointCount(0));
        // (the geometry of the tessellator is filled again)
        FillGeometry hollow = fill(star, EFillRule.EVEN_ODD);
        assertFalse(covers(hollow, 0, 0));
        // The center pentagon of a star of radius 10: inner radius r = R cos(72) / cos(36)
        double inner = 10 * Math.cos(Math.toRadians(72)) / Math.cos(Math.toRadians(36));
        double pentagon = 2.5 * inner * inner * Math.sin(Math.toRadians(72));
        assertEquals(fullArea - pentagon, hollow.area(), 1e-3);
        assertEquals(5, hollow.outline().subpathCount());
    }

    @Test
    void overlappingSubpaths() {
        Polylines same = polylines(square(0, 0, 10, false), square(5, 5, 10, false));
        assertEquals(200 - 25, fill(same, EFillRule.NON_ZERO).area(), AREA_EPSILON);
        assertEquals(200 - 50, fill(same, EFillRule.EVEN_ODD).area(), AREA_EPSILON);
        // Opposite ways round: the overlap has a winding of 0
        Polylines opposite = polylines(square(0, 0, 10, false), square(5, 5, 10, true));
        assertEquals(200 - 50, fill(opposite, EFillRule.NON_ZERO).area(), AREA_EPSILON);
    }

    @Test
    void collinearEdgesAndSharedSides() {
        // Two squares side by side: one rectangle
        Polylines sideBySide = polylines(square(0, 0, 10, false), square(10, 0, 10, false));
        FillGeometry geometry = fill(sideBySide, EFillRule.NON_ZERO);
        assertEquals(200, geometry.area(), AREA_EPSILON);
        assertEquals(1, geometry.outline().subpathCount());
        // Opposite ways round: the shared side cancels out, still one rectangle
        assertEquals(200, fill(polylines(square(0, 0, 10, false), square(10, 0, 10, true)), EFillRule.NON_ZERO)
                .area(), AREA_EPSILON);
        // A side half shared, and points along the sides
        float[] dotted = {0, 0, 5, 0, 10, 0, 10, 5, 10, 10, 0, 10};
        assertEquals(100 + 25, fill(polylines(dotted, square(10, 5, 5, false)), EFillRule.NON_ZERO).area(),
                AREA_EPSILON);
    }

    @Test
    void repeatedPointsAndDegenerateContours() {
        float[] repeated = {0, 0, 0, 0, 10, 0, 10, 0, 10, 10, 0, 10, 0, 0};
        assertEquals(100, fill(polylines(repeated), EFillRule.NON_ZERO).area(), AREA_EPSILON);
        // All on a line: nothing
        assertTrue(fill(polylines(new float[]{0, 0, 5, 5, 10, 10}), EFillRule.NON_ZERO).isEmpty());
        // A contour going back on itself
        assertTrue(fill(polylines(new float[]{0, 0, 10, 0, 5, 0}), EFillRule.EVEN_ODD).isEmpty());
        // Fewer than 3 points or nothing
        assertTrue(fill(polylines(new float[]{0, 0, 10, 0}), EFillRule.NON_ZERO).isEmpty());
        assertTrue(fill(new Polylines(), EFillRule.NON_ZERO).isEmpty());
    }

    // The spike from (40, 60) to (60, 20) and back cancels out: (60, 20) is on no edge of the graph, but on the line
    // of the lowest left vertex (0, 20), from which the winding around the other subpath is counted
    @Test
    void aSpikeBackOnItselfBesideAnotherSubpath() {
        float[] spike = {40, 40, 60, 100, 40, 60, 60, 20, 40, 60, 0, 20};
        for (float[] other : new float[][]{square(200, 200, 10, false), square(-50, -50, 10, false)}) {
            Polylines polylines = polylines(spike, other);
            for (EFillRule rule : EFillRule.values()) {
                FillGeometry geometry = tessellator.fill(polylines, rule);
                // Points off the grid of the exact fill (a millionth of the diagonal): a few thousandths off
                assertEquals(700, geometry.area(), 1e-2, rule.name());
                assertConsistent(polylines, rule, 0, geometry);
            }
        }
    }

    @Test
    void aBowtieIsTwoTriangles() {
        FillGeometry geometry = fill(polylines(new float[]{0, 0, 10, 10, 10, 0, 0, 10}), EFillRule.NON_ZERO);
        assertEquals(50, geometry.area(), AREA_EPSILON);
        assertEquals(2, geometry.outline().subpathCount());
    }

    @Test
    void squaresTouchingAtACorner() {
        Polylines corner = polylines(square(0, 0, 10, false), square(10, 10, 10, false));
        FillGeometry geometry = fill(corner, EFillRule.NON_ZERO);
        assertEquals(200, geometry.area(), AREA_EPSILON);
        assertEquals(2, geometry.outline().subpathCount());
        // A hole touching its outer edge at a corner
        Polylines touching = polylines(square(0, 0, 10, false), square(0, 0, 4, true));
        assertEquals(84, fill(touching, EFillRule.NON_ZERO).area(), AREA_EPSILON);
    }

    @Test
    void curvesKeepTheirSmoothPointsOnTheOutline() {
        VectorPath circle = new VectorPath.Builder().moveTo(10, 0)
                .arcTo(10, 10, 0, false, true, -10, 0).arcTo(10, 10, 0, false, true, 10, 0).close().build();
        Polylines polylines = new PathFlattener().flatten(circle, 0.01f);
        FillGeometry geometry = tessellator.fill(polylines, EFillRule.NON_ZERO, 0.01f, "circle");
        assertConsistent(polylines, EFillRule.NON_ZERO, 0.01f, geometry);
        // Short of the circle by less than the tolerance along its perimeter
        assertEquals(Math.PI * 100, geometry.area(), 2 * Math.PI * 10 * 0.01);
        Polylines outline = geometry.outline();
        int smooth = 0;
        for (int i = 0; i < outline.pointCount(); i++) {
            if (outline.isSmooth(i))
                smooth++;
        }
        // Every point but the ends of the four cubic curves of the two half circles
        assertEquals(outline.pointCount() - 4, smooth);
    }

    // ---- Properties on random paths ----

    @Test
    void randomPathsAreFilledAsTheirWindingSays() {
        Random random = new Random(20261206L);
        for (int test = 0; test < 300; test++) {
            Polylines polylines = randomPolylines(random, test % 3 == 0);
            for (EFillRule rule : EFillRule.values()) {
                FillGeometry geometry = tessellator.fill(polylines, rule);
                try {
                    assertConsistent(polylines, rule, 0, geometry);
                } catch (AssertionError error) {
                    throw new AssertionError("Case " + test + " under " + rule + ": " + describe(polylines), error);
                }
            }
        }
    }

    // Collinear points on multiples of 20, given exactly: on a grid that does not hold them (a millionth of the
    // diagonal, 1.41e-4), they were rounded off their lines and each cut near an edge made new points near others,
    // from 49 edges to about 500 000 in four passes. The grid of a power of ten keeps them on their lines
    @Test
    void manyCollinearPointsGivenExactlyAreFilledQuickly() {
        Polylines polylines = new Polylines();
        float[][] subpaths = {
                {20, 40, 40, 60, 100, 40, 80, 80, 40, 40, 80, 60, 20, 80, 40, 60, 80, 60},
                {40, 80, 0, 100, 100, 40, 0, 100, 40, 60, 20, 40, 40, 60, 40, 100, 80, 40},
                {0, 80, 100, 80, 0, 20}, {40, 60, 80, 100, 100, 100},
                {20, 80, 40, 100, 60, 100, 0, 100, 40, 40, 0, 20, 60, 20, 80, 60},
                {40, 20, 0, 40, 80, 20, 60, 40, 40, 40}, {40, 0, 60, 80, 0, 60, 20, 80},
                {20, 0, 20, 100, 40, 80, 40, 20, 20, 20, 20, 80, 100, 100, 80, 100}};
        for (float[] subpath : subpaths) {
            polylines.beginSubpath();
            for (int i = 0; i < subpath.length; i += 2)
                polylines.addPoint(subpath[i], subpath[i + 1], false);
            polylines.endSubpath(true);
        }
        FillGeometry geometry = assertTimeoutPreemptively(Duration.ofSeconds(5),
                () -> tessellator.fill(polylines, EFillRule.EVEN_ODD));
        assertConsistent(polylines, EFillRule.EVEN_ODD, 0, geometry);
    }

    @Test
    void theSamePathGivesTheSameGeometry() {
        Random random = new Random(7L);
        for (int test = 0; test < 30; test++) {
            Polylines polylines = randomPolylines(random, test % 2 == 0);
            FillGeometry first = new FillGeometry();
            FillGeometry second = new FillGeometry();
            new PathTessellator().fill(polylines, EFillRule.NON_ZERO, 0, null, first);
            tessellator.fill(polylines, EFillRule.EVEN_ODD, 0, null, second);
            tessellator.fill(polylines, EFillRule.NON_ZERO, 0, null, second);
            assertArrayEquals(first.positions(), second.positions());
            assertArrayEquals(first.indices(), second.indices());
        }
    }

    // A few subpaths of random points; on a coarse grid of integers, many collinear, shared and repeated points
    private static Polylines randomPolylines(Random random, boolean coarse) {
        Polylines polylines = new Polylines();
        int subpaths = 1 + random.nextInt(3);
        for (int s = 0; s < subpaths; s++) {
            polylines.beginSubpath();
            int points = 3 + random.nextInt(10);
            for (int i = 0; i < points; i++) {
                float x = coarse ? random.nextInt(6) * 20 : random.nextFloat() * 100;
                float y = coarse ? random.nextInt(6) * 20 : random.nextFloat() * 100;
                polylines.addPoint(x, y, false);
            }
            polylines.endSubpath(true);
        }
        return polylines;
    }

    private static String describe(Polylines polylines) {
        StringBuilder builder = new StringBuilder();
        for (int s = 0; s < polylines.subpathCount(); s++) {
            builder.append(s == 0 ? "" : " | ");
            for (int i = polylines.start(s); i < polylines.start(s) + polylines.pointCount(s); i++)
                builder.append(polylines.x(i)).append(',').append(polylines.y(i)).append(' ');
        }
        return builder.toString();
    }

    // ---- Bound ----

    // 710 rows across 710 columns: 504 100 crossings, more than a million edges once cut
    @Test
    void tooManyCrossingsAreNotFilledWithAWarning() {
        assertHatchingIsNotFilled(710, 10);
    }

    // 8000 rows across 8000 columns: 64 million crossings; the search of the cuts stops at the bound instead of
    // keeping them all (128 million cuts, more than a gigabyte, over 5 s before the search was bounded)
    @Test
    void theSearchOfTheCutsStopsAtTheBound() {
        assertHatchingIsNotFilled(8000, 5);
    }

    // 450 rows across 450 columns: 202 500 crossings, 405 000 cuts. Each pair of edges shares three cells: its cuts
    // counted in each went beyond the bound
    @Test
    void aCutFoundInSeveralCellsCountsOnce() {
        int refusals = tessellator.refusalCount();
        FillGeometry geometry = tessellator.fill(hatching(450), EFillRule.EVEN_ODD, 0, "the hatching test path");
        assertEquals(refusals, tessellator.refusalCount(), tessellator.lastRefusal());
        assertFalse(geometry.isEmpty());
    }

    // 1501 diameters of a circle: each pair cuts both at the center, 2.2 million cuts found but one for each edge
    @Test
    void aPointSharedByManyEdgesCutsEachOnce() {
        assertDiametersAreFilled(1501);
    }

    // Diameters of a circle joined along its rim, every second sector on each side: disjoint triangles from the center
    private void assertDiametersAreFilled(int diameters) {
        // Whole coordinates, opposite in pairs: every diameter goes exactly through the center
        int[] x = new int[diameters + 1], y = new int[diameters + 1];
        for (int i = 0; i <= diameters; i++) {
            double angle = Math.PI * i / diameters;
            x[i] = (int) Math.round(100_000 * Math.cos(angle));
            y[i] = (int) Math.round(100_000 * Math.sin(angle));
        }
        Polylines star = new Polylines();
        star.beginSubpath();
        double area = 0;
        for (int i = 0; i < diameters; i++) {
            int side = i % 2 == 0 ? 1 : -1;
            star.addPoint(side * x[i], side * y[i], false);
            star.addPoint(-side * x[i], -side * y[i], false);
            area += ((double) x[i] * y[i + 1] - (double) y[i] * x[i + 1]) / 2;
        }
        star.endSubpath(true);

        int refusals = tessellator.refusalCount();
        FillGeometry geometry = tessellator.fill(star, EFillRule.NON_ZERO, 0, "the diameters test path");
        assertEquals(refusals, tessellator.refusalCount(), tessellator.lastRefusal());
        assertEquals(area, geometry.area(), area * 1e-6);
    }

    // 90 000 edges in one cell of the grid, that a far point makes wide, all across it on both axes: billions of
    // pairs, refused before any test
    @Test
    void tooManyEdgesInOnePlaceAreNotFilledWithAWarning() {
        Random random = new Random(3);
        Polylines crowd = new Polylines();
        crowd.beginSubpath();
        for (int i = 0; i < 90_000; i++) {
            float side = i % 2 == 0 ? 0 : 3;
            crowd.addPoint(side + random.nextFloat() * 0.5f, side + random.nextFloat() * 0.5f, false);
        }
        crowd.addPoint(1000, 1000, false);
        crowd.endSubpath(true);
        assertNotFilled(crowd, 5, "pairs of edges");
    }

    // 60 000 edges in one cell of the grid, each a row of a zigzag: only the ones side by side are tested, along the
    // axis where they do not overlap (three billion pairs otherwise)
    @Test
    void aCrowdedCellTestsTheEdgesThatOverlapOnly() {
        for (boolean rows : new boolean[]{true, false}) {
            Polylines crowd = new Polylines();
            crowd.beginSubpath();
            for (int i = 0; i < 60_000; i++) {
                float across = i % 2 == 0 ? 0 : 3, along = i * 3.5f / 60_000;
                crowd.addPoint(rows ? across : along, rows ? along : across, false);
            }
            crowd.addPoint(1000, 1000, false);
            crowd.endSubpath(true);
            FillGeometry out = new FillGeometry();
            // Only stops a fill that would not end (all the pairs tested: refused): two seconds, more on a busy machine
            boolean filled = assertTimeoutPreemptively(Duration.ofSeconds(60),
                    () -> tessellator.fill(crowd, EFillRule.NON_ZERO, 0, "the zigzag test path", out));
            assertTrue(filled, tessellator.lastRefusal());
            assertFalse(out.isEmpty());
        }
    }

    // Random lines in a corner of a wide path: the cells swept give the same area as the lines filled alone, in cells
    // too small to be swept
    @Test
    void aCrowdedCellIsFilledAsSpreadOnes() {
        Random random = new Random(11);
        for (int test = 0; test < 20; test++) {
            float[] coordinates = new float[2 * 120];
            for (int i = 0; i < coordinates.length; i++)
                coordinates[i] = random.nextInt(1000);
            double alone = tessellator.fill(polylines(coordinates), EFillRule.EVEN_ODD, 1f, "alone").area();
            float[] far = {90_000, 90_000, 90_010, 90_000, 90_010, 90_010, 90_000, 90_010};
            double crowded = tessellator.fill(polylines(coordinates, far), EFillRule.EVEN_ODD, 1f, "crowded").area();
            assertEquals(alone + 100, crowded, 1e-3 * alone, "test " + test);
        }
    }

    private void assertHatchingIsNotFilled(int lines, int seconds) {
        assertNotFilled(hatching(lines), seconds, "edges once cut");
    }

    // Rows across columns, each a zigzag
    private static Polylines hatching(int lines) {
        Polylines hatching = new Polylines();
        hatching.beginSubpath();
        for (int i = 0; i < lines; i++) {
            hatching.addPoint(i % 2 == 0 ? 0 : lines, i, false);
            hatching.addPoint(i % 2 == 0 ? lines : 0, i, false);
        }
        hatching.endSubpath(true);
        hatching.beginSubpath();
        for (int i = 0; i < lines; i++) {
            hatching.addPoint(i + 0.5f, i % 2 == 0 ? -1 : lines, false);
            hatching.addPoint(i + 0.5f, i % 2 == 0 ? lines : -1, false);
        }
        hatching.endSubpath(true);
        return hatching;
    }

    // One WARNING that names the path and says why, within the time
    private void assertNotFilled(Polylines path, int seconds, String reason) {
        List<LogEntry> entries = new CopyOnWriteArrayList<>();
        ILogListener listener = entries::add;
        Logger.AddListener(listener);
        FillGeometry[] geometry = new FillGeometry[1];
        try {
            OutputCapture.errorsOf(() -> geometry[0] = assertTimeoutPreemptively(Duration.ofSeconds(seconds),
                    () -> tessellator.fill(path, EFillRule.EVEN_ODD, 0, "the hatching test path")));
        } finally {
            Logger.RemoveListener(listener);
        }
        assertTrue(geometry[0].isEmpty());
        assertEquals(1, entries.stream().filter(entry -> entry.level().isProblem()
                && Logger.CATEGORY_GL.equals(entry.category())
                && entry.message().contains("the hatching test path")
                && entry.message().contains(reason)).count());
    }

    // A zigzag of 100 000 rows across the whole path: each row passes through every column of the 448 × 448 grid of
    // the edges, 134 million entries (more than half a gigabyte) before the grid was bounded; its closing edge along
    // x = 0 overlaps the vertical steps, but the bound of the grid comes before any cut
    @Test
    void longEdgesAcrossTheGridAreNotFilledWithAWarning() {
        int rows = PathTessellator.MAX_POINTS / 2;
        Polylines zigzag = new Polylines();
        zigzag.beginSubpath();
        for (int i = 0; i < rows; i++) {
            zigzag.addPoint(i % 2 == 0 ? 0 : rows, i, false);
            zigzag.addPoint(i % 2 == 0 ? rows : 0, i, false);
        }
        zigzag.endSubpath(true);
        assertEquals(PathTessellator.MAX_POINTS, zigzag.pointCount());

        List<LogEntry> entries = new CopyOnWriteArrayList<>();
        ILogListener listener = entries::add;
        Logger.AddListener(listener);
        FillGeometry[] geometry = new FillGeometry[1];
        try {
            OutputCapture.errorsOf(() -> geometry[0] = assertTimeoutPreemptively(Duration.ofSeconds(5),
                    () -> tessellator.fill(zigzag, EFillRule.EVEN_ODD, 0, "the zigzag test path")));
        } finally {
            Logger.RemoveListener(listener);
        }
        assertTrue(geometry[0].isEmpty());
        assertEquals(1, entries.stream().filter(entry -> entry.level().isProblem()
                && Logger.CATEGORY_GL.equals(entry.category())
                && entry.message().contains("the zigzag test path")
                && entry.message().contains("cells of its grid")).count());
    }

    @Test
    void tooManyPointsAreNotFilledWithAWarning() {
        Polylines huge = new Polylines();
        huge.beginSubpath();
        for (int i = 0; i <= PathTessellator.MAX_POINTS; i++) {
            double angle = 2 * Math.PI * i / (PathTessellator.MAX_POINTS + 1);
            huge.addPoint((float) Math.cos(angle) * 1000, (float) Math.sin(angle) * 1000, false);
        }
        huge.endSubpath(true);
        assertEquals(PathTessellator.MAX_POINTS + 1, huge.pointCount());

        List<LogEntry> entries = new CopyOnWriteArrayList<>();
        ILogListener listener = entries::add;
        Logger.AddListener(listener);
        FillGeometry[] geometry = new FillGeometry[1];
        try {
            OutputCapture.errorsOf(() -> geometry[0] = tessellator.fill(huge, EFillRule.NON_ZERO, 0.1f,
                    "the huge test path"));
        } finally {
            Logger.RemoveListener(listener);
        }
        assertTrue(geometry[0].isEmpty());
        assertEquals(1, entries.stream().filter(entry -> entry.level().isProblem()
                && Logger.CATEGORY_GL.equals(entry.category())
                && entry.message().contains("the huge test path")).count());
        // At the bound, filled
        Polylines bound = new Polylines();
        bound.beginSubpath();
        for (int i = 0; i < PathTessellator.MAX_POINTS; i++)
            bound.addPoint(huge.x(i), huge.y(i), false);
        bound.endSubpath(true);
        assertFalse(tessellator.fill(bound, EFillRule.NON_ZERO, 0.1f, "bound").isEmpty());
    }

    // A caller that reports the refusal itself: told by the result and the count, no WARNING
    @Test
    void aRefusalIsToldToTheCaller() {
        Polylines huge = new Polylines();
        huge.beginSubpath();
        for (int i = 0; i <= PathTessellator.MAX_POINTS; i++) {
            double angle = 2 * Math.PI * i / (PathTessellator.MAX_POINTS + 1);
            huge.addPoint((float) Math.cos(angle) * 1000, (float) Math.sin(angle) * 1000, false);
        }
        huge.endSubpath(true);
        FillGeometry out = new FillGeometry();
        assertNull(tessellator.lastRefusal());
        assertTrue(tessellator.fill(polylines(square(0, 0, 10, false)), EFillRule.NON_ZERO, 0.1f, "small", out));
        assertEquals(0, tessellator.refusalCount());

        List<LogEntry> entries = new CopyOnWriteArrayList<>();
        ILogListener listener = entries::add;
        Logger.AddListener(listener);
        tessellator.setWarnRefusals(false);
        boolean filled;
        try {
            filled = tessellator.fill(huge, EFillRule.NON_ZERO, 0.1f, "the huge test path", out);
        } finally {
            tessellator.setWarnRefusals(true);
            Logger.RemoveListener(listener);
        }
        assertFalse(filled);
        assertTrue(out.isEmpty());
        assertEquals(1, tessellator.refusalCount());
        assertTrue(tessellator.lastRefusal().contains("the huge test path"));
        assertEquals(0, entries.stream().filter(entry -> entry.level().isProblem()).count());
        // A fill that encloses nothing is not a refusal
        Polylines open = new Polylines();
        open.beginSubpath();
        open.addPoint(0, 0, false);
        open.addPoint(10, 0, false);
        open.endSubpath(false);
        assertTrue(tessellator.fillClipped(open, EFillRule.NON_ZERO, Collections.emptyList(), 0.1f, "open", out));
        assertEquals(1, tessellator.refusalCount());
    }

    // A path a few units of the grid wide (a coarse level, far from the camera): its points rounded side by side cut
    // only the edges through their pixel, no zigzag that cuts itself again at each pass up to the bound of the edges
    @Test
    void aPathAFewUnitsOfTheGridWideIsFilledWithoutCascade() {
        Polylines polylines = polylines(new float[]{6.24f, 22.34f, 13.14f, 14.6f, 25.26f, 10.73f, 21.63f, 38.06f,
                53.36f, 51.83f, 24.85f, 32.96f, 43.7f, 22.33f, 31.18f, 3.4f});
        FillGeometry out = new FillGeometry();
        assertTrue(tessellator.fill(polylines, EFillRule.NON_ZERO, 256, "coarse", out));
        assertEquals(0, tessellator.refusalCount());

        Random random = new Random(7);
        tessellator.setWarnRefusals(false);
        for (int test = 0; test < 2000; test++) {
            Polylines randomPolylines = new Polylines();
            randomPolylines.beginSubpath();
            int count = 3 + random.nextInt(8);
            for (int i = 0; i < count; i++)
                randomPolylines.addPoint(random.nextFloat() * 64, random.nextFloat() * 64, false);
            randomPolylines.endSubpath(true);
            float tolerance = (float) Math.pow(2, random.nextInt(14));
            tessellator.fill(randomPolylines, EFillRule.NON_ZERO, tolerance, "coarse", out);
            assertEquals(0, tessellator.refusalCount(), "test " + test + " at the tolerance " + tolerance);
        }
    }

    // A square with a hole and a star that crosses itself: the arrays of the tessellator and of the geometry grown by
    // the first fill, the next ones allocate nothing
    @Test
    void fillingAllocatesNothingOnceGrown() {
        Polylines holed = polylines(square(0, 0, 10, false), square(3, 3, 4, true));
        Polylines star = polylines(new float[]{0, 0, 10, 4, 0, 8, 8, -2, 5, 10});
        FillGeometry out = new FillGeometry();
        tessellator.fill(holed, EFillRule.EVEN_ODD, 0.1f, "test", out);
        tessellator.fill(star, EFillRule.NON_ZERO, 0.1f, "test", out);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; i++)
                tessellator.fill((i & 1) == 0 ? holed : star, EFillRule.NON_ZERO, 0.1f, "test", out);
        }, 200);
    }

    // The radix sort of the keys: the order of Arrays.sort, negative keys and shared bytes included
    @Test
    void theKeysAreSortedAsArraysSort() {
        Random random = new Random(7);
        long[] buffer = new long[5000];
        int[] counts = new int[256];
        for (int count : new int[] {0, 1, 2, 1024, 5000}) {
            for (int kind = 0; kind < 3; kind++) {
                long[] keys = new long[count];
                for (int i = 0; i < count; i++) {
                    long value = random.nextLong();
                    // Every byte, small grid coordinates (high bytes shared), runs already sorted
                    keys[i] = kind == 0 ? value : kind == 1 ? ((long) random.nextInt(300) << 33) | random.nextInt(300)
                            : (i % 64 == 0 ? value : i - (count / 2));
                }
                long[] expected = keys.clone();
                Arrays.sort(expected);
                PathTessellator.RadixSort(keys, count, buffer, counts);
                assertArrayEquals(expected, keys, count + " keys, kind " + kind);
            }
        }
    }

    // A polygon of 6 000 points: its keys are sorted without the buffers Arrays.sort allocates past 4 096 keys (JDK 14
    // and later) when it finds sorted runs
    @Test
    void aLargeFillAllocatesNothingOnceGrown() {
        int points = 6000;
        float[] ring = new float[points * 2];
        for (int i = 0; i < points; i++) {
            double angle = 2 * Math.PI * i / points;
            double radius = 100 + 10 * Math.sin(angle * 40);
            ring[i * 2] = (float) (radius * Math.cos(angle));
            ring[i * 2 + 1] = (float) (radius * Math.sin(angle));
        }
        Polylines polygon = polylines(ring);
        FillGeometry out = new FillGeometry();
        tessellator.fill(polygon, EFillRule.NON_ZERO, 0.01f, "test", out);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; i++)
                tessellator.fill(polygon, EFillRule.NON_ZERO, 0.01f, "test", out);
        }, 20);
    }
}
