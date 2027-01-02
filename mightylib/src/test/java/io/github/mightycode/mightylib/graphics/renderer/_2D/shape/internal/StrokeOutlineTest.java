package io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.graphics.path.EFillRule;
import io.github.mightycode.mightylib.graphics.path.FillChecks;
import io.github.mightycode.mightylib.graphics.path.FillGeometry;
import io.github.mightycode.mightylib.graphics.path.PathRegion;
import io.github.mightycode.mightylib.graphics.path.PathTessellator;
import io.github.mightycode.mightylib.graphics.path.Polylines;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeCap;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeJoin;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.Stroker;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The stroke turned into a fill: areas of segments, joins, caps and dashes, crossings covered once, the same fill
// whatever the direction, then random lines with round joins and caps against the distance to the line
class StrokeOutlineTest {
    private static final float TOLERANCE = 0.01f;
    private static final double AREA_EPSILON = 0.02;
    // A fan of the stroke: steps of pi / 16, as Stroker
    private static final double STEP_AREA = 0.5 * Math.sin(Math.PI / 16);

    private final StrokeOutline outline = new StrokeOutline();
    private final PathStrokes strokes = new PathStrokes();
    private final PathTessellator tessellator = new PathTessellator();
    private final FillGeometry fill = new FillGeometry();

    // Polylines of subpaths given as x, y pairs, all open or all closed
    private static Polylines lines(boolean closed, float[]... subpaths) {
        Polylines lines = new Polylines();
        for (float[] subpath : subpaths) {
            lines.beginSubpath();
            for (int i = 0; i < subpath.length; i += 2)
                lines.addPoint(subpath[i], subpath[i + 1], false);
            lines.endSubpath(closed);
        }
        return lines;
    }

    // The area of the fill of the stroke, checked against the winding of its outline
    private double area(Polylines lines, EStrokeJoin join, EStrokeCap cap, float halfWidth) {
        strokes.fillStroke(lines, null, 0f, join, cap, cap, Stroker.DEFAULT_MITER_LIMIT, halfWidth,
                Collections.emptyList(), TOLERANCE, "test", tessellator, fill);
        Polylines edges = outline.outline(lines, join, cap, cap, Stroker.DEFAULT_MITER_LIMIT, halfWidth);
        FillChecks.assertConsistent(edges, EFillRule.NON_ZERO, TOLERANCE, fill);
        return fill.area();
    }

    @Test
    void aStraightSegmentIsItsRectangleAndItsCaps() {
        Polylines segment = lines(false, new float[]{0, 0, 10, 0});
        assertEquals(20, area(segment, EStrokeJoin.MITER, EStrokeCap.BUTT, 1), AREA_EPSILON);
        assertEquals(24, area(segment, EStrokeJoin.MITER, EStrokeCap.SQUARE, 1), AREA_EPSILON);
        // Two half disks of 16 steps
        assertEquals(20 + 2 * 16 * STEP_AREA, area(segment, EStrokeJoin.MITER, EStrokeCap.ROUND, 1), AREA_EPSILON);
        assertEquals(60, area(segment, EStrokeJoin.MITER, EStrokeCap.BUTT, 3), AREA_EPSILON);
        // Nothing for a single point or no width
        assertEquals(0, outline.outline(lines(false, new float[]{1, 1, 1, 1}), EStrokeJoin.MITER, EStrokeCap.ROUND,
                EStrokeCap.ROUND, 4, 1).subpathCount());
        assertEquals(0, outline.outline(segment, EStrokeJoin.MITER, EStrokeCap.ROUND, EStrokeCap.ROUND, 4, 0)
                .subpathCount());
    }

    @Test
    void aDotIsItsTwoCaps() {
        Polylines dots = new Polylines();
        dots.addDot(0, 0, 1, 0, 0);
        dots.addDot(10, 0, 3, 4, 10);
        assertEquals(0, area(dots, EStrokeJoin.MITER, EStrokeCap.BUTT, 1), 0);
        assertEquals(2 * 4, area(dots, EStrokeJoin.MITER, EStrokeCap.SQUARE, 1), AREA_EPSILON);
        assertEquals(2 * 2 * 16 * STEP_AREA, area(dots, EStrokeJoin.MITER, EStrokeCap.ROUND, 1), AREA_EPSILON);
        // The square turned along the direction of its dot (3, 4): its corner at (0.6 - 0.8, 0.8 + 0.6)
        Polylines edges = outline.outline(dots, EStrokeJoin.MITER, EStrokeCap.SQUARE, EStrokeCap.SQUARE, 4, 1);
        boolean corner = false;
        for (int i = edges.start(1); i < edges.start(1) + edges.pointCount(1); i++)
            corner |= Math.hypot(edges.x(i) - 9.8, edges.y(i) - 1.4) < 1e-4;
        assertTrue(corner, "the corner of the turned square");
    }

    private double insetArea(Polylines lines, EStrokeCap start, EStrokeCap end, float inset) {
        Polylines edges = outline.outline(lines, EStrokeJoin.MITER, start, end, Stroker.DEFAULT_MITER_LIMIT, 1, inset);
        tessellator.fill(edges, EFillRule.NON_ZERO, TOLERANCE, "test", fill);
        return fill.area();
    }

    @Test
    void onlyTheFlatEndsGoIn() {
        Polylines segment = lines(false, new float[]{0, 0, 10, 0});
        assertEquals(2 * 9, insetArea(segment, EStrokeCap.BUTT, EStrokeCap.BUTT, 0.5f), AREA_EPSILON);
        assertEquals(2 * 9.5 + 2, insetArea(segment, EStrokeCap.BUTT, EStrokeCap.SQUARE, 0.5f), AREA_EPSILON);
        assertEquals(2 * 12, insetArea(segment, EStrokeCap.SQUARE, EStrokeCap.SQUARE, 0.5f), AREA_EPSILON);
        // A closed line has no end
        Polylines square = lines(true, new float[]{0, 0, 10, 0, 10, 10, 0, 10});
        assertEquals(12 * 12 - 8 * 8, insetArea(square, EStrokeCap.BUTT, EStrokeCap.BUTT, 0.5f), AREA_EPSILON);
        // Along the line, past the points closer than the inset: [1, 9] left, then around a corner: from (1, 1)
        Polylines steps = lines(false, new float[]{0, 0, 0.25f, 0, 0.75f, 0, 5, 0, 9.5f, 0, 10, 0});
        assertEquals(2 * 8, insetArea(steps, EStrokeCap.BUTT, EStrokeCap.BUTT, 1), AREA_EPSILON);
        Polylines corner = lines(false, new float[]{0, 0, 1, 0, 1, 10});
        assertEquals(2 * (9 + 1), insetArea(corner, EStrokeCap.BUTT, EStrokeCap.SQUARE, 2), AREA_EPSILON);
        assertEquals(2 * 8, insetArea(corner, EStrokeCap.BUTT, EStrokeCap.BUTT, 1.5f), AREA_EPSILON);
        // A line shorter than its two insets keeps a tenth of its length
        assertEquals(2 * 0.1, insetArea(lines(false, new float[]{0, 0, 1, 0}), EStrokeCap.BUTT, EStrokeCap.BUTT, 3),
                1e-3);
        // A dot has no flat end to move
        Polylines dot = new Polylines();
        dot.addDot(0, 0, 1, 0, 0);
        assertEquals(4, insetArea(dot, EStrokeCap.SQUARE, EStrokeCap.SQUARE, 0.5f), AREA_EPSILON);
    }

    // The 3, 4, 5 triangle, whose inscribed circle has a radius of 1, either winding
    @Test
    void aTriangleGoesInByItsEdges() {
        for (float[] triangle : new float[][]{{0, 0, 4, 0, 0, 3}, {0, 0, 0, 3, 4, 0}}) {
            assertSame(triangle, StrokeOutline.InsetTriangle(triangle, 0f));
            float[] inset = StrokeOutline.InsetTriangle(triangle, 0.25f);
            assertEquals(0.25f, inset[0], 1e-5f);
            assertEquals(0.25f, inset[1], 1e-5f);
            assertEquals(0.25f + 3f, Math.max(inset[2], inset[4]), 1e-5f);
            assertEquals(0.25f + 2.25f, Math.max(inset[3], inset[5]), 1e-5f);
            // Half of the circle at most
            assertEquals(0.5f, StrokeOutline.InsetTriangle(triangle, 7f)[0], 1e-5f);
        }
        float[] flat = {0, 0, 1, 1, 2, 2};
        assertSame(flat, StrokeOutline.InsetTriangle(flat, 0.5f));
    }

    @Test
    void theJoinsOfARightAngleBothWays() {
        // [0, 10] x [-1, 1] and [9, 11] x [0, 10] overlap on a unit square: 39, then the outer corner
        for (float[] corner : new float[][]{{0, 0, 10, 0, 10, 10}, {10, 10, 10, 0, 0, 0}}) {
            Polylines lines = lines(false, corner);
            assertEquals(40, area(lines, EStrokeJoin.MITER, EStrokeCap.BUTT, 1), AREA_EPSILON);
            assertEquals(39.5, area(lines, EStrokeJoin.BEVEL, EStrokeCap.BUTT, 1), AREA_EPSILON);
            // A quarter disk of 8 steps
            assertEquals(39 + 8 * STEP_AREA, area(lines, EStrokeJoin.ROUND, EStrokeCap.BUTT, 1), AREA_EPSILON);
        }
        // A sharp turn past the miter limit is beveled: the same as a bevel
        Polylines sharp = lines(false, new float[]{0, 0, 10, 0, 0, 1});
        assertEquals(area(sharp, EStrokeJoin.BEVEL, EStrokeCap.BUTT, 1),
                area(sharp, EStrokeJoin.MITER, EStrokeCap.BUTT, 1), AREA_EPSILON);
    }

    @Test
    void crossingsAreCoveredOnce() {
        // Two diagonals crossing at a right angle: their two strips less the unit square they share
        Polylines cross = lines(false, new float[]{0, 0, 10, 10}, new float[]{10, 0, 0, 10});
        double diagonal = Math.sqrt(200);
        assertEquals(2 * diagonal - 1, area(cross, EStrokeJoin.MITER, EStrokeCap.BUTT, 0.5f), AREA_EPSILON);
        // The same in one line crossing itself
        Polylines one = lines(false, new float[]{0, 0, 10, 10, 10, 0, 0, 10});
        double alone = area(lines(false, new float[]{0, 0, 10, 10, 10, 0}), EStrokeJoin.MITER, EStrokeCap.BUTT, 0.5f)
                + area(lines(false, new float[]{10, 0, 0, 10}), EStrokeJoin.MITER, EStrokeCap.BUTT, 0.5f);
        assertTrue(area(one, EStrokeJoin.MITER, EStrokeCap.BUTT, 0.5f) < alone - 0.5);
        // A closed square: the ring with its corners
        assertEquals(11 * 11 - 9 * 9, area(lines(true, new float[]{0, 0, 10, 0, 10, 10, 0, 10}), EStrokeJoin.MITER,
                EStrokeCap.BUTT, 0.5f), AREA_EPSILON);
    }

    @Test
    void dashesThatMeetAreCoveredOnce() {
        Polylines line = lines(false, new float[]{0, 0, 10, 0});
        PathStrokes strokes = new PathStrokes();
        // Dashes [0, 2], [4, 6], [8, 10]
        strokes.fillStroke(line, new float[]{2, 2}, 0, EStrokeJoin.MITER, EStrokeCap.BUTT, EStrokeCap.BUTT,
                Stroker.DEFAULT_MITER_LIMIT, 0.5f, Collections.emptyList(), TOLERANCE, "test", tessellator, fill);
        assertEquals(3 * 2, fill.area(), AREA_EPSILON);
        // Dashes [0, 2], [3, 5], [6, 8], [9, 10] with square caps of 1: they overlap, [-1, 11] covered once
        strokes.fillStroke(line, new float[]{2, 1}, 0, EStrokeJoin.MITER, EStrokeCap.SQUARE, EStrokeCap.SQUARE,
                Stroker.DEFAULT_MITER_LIMIT, 1, Collections.emptyList(), TOLERANCE, "test", tessellator, fill);
        assertEquals(12 * 2, fill.area(), AREA_EPSILON);
    }

    @Test
    void theDirectionOfTheLineChangesNothing() {
        float[] counterClockwise = {0, 0, 10, 0, 10, 10, 0, 10};
        float[] clockwise = {0, 0, 0, 10, 10, 10, 10, 0};
        for (EStrokeJoin join : EStrokeJoin.values()) {
            assertEquals(area(lines(true, counterClockwise), join, EStrokeCap.BUTT, 1),
                    area(lines(true, clockwise), join, EStrokeCap.BUTT, 1), AREA_EPSILON, join.name());
        }
        float[] zigzag = {0, 0, 3, 8, 4, 0, 6, 9, 6.5f, 0, 12, 4};
        float[] back = new float[zigzag.length];
        for (int i = 0; i < zigzag.length; i += 2) {
            back[i] = zigzag[zigzag.length - 2 - i];
            back[i + 1] = zigzag[zigzag.length - 1 - i];
        }
        assertEquals(area(lines(false, zigzag), EStrokeJoin.MITER, EStrokeCap.ROUND, 1.5f),
                area(lines(false, back), EStrokeJoin.MITER, EStrokeCap.ROUND, 1.5f), AREA_EPSILON);
    }

    @Test
    void aStrokeClipped() {
        Polylines clip = lines(true, new float[]{5, -5, 20, -5, 20, 5, 5, 5});
        strokes.fillStroke(lines(false, new float[]{0, 0, 10, 0}), null, 0f, EStrokeJoin.MITER, EStrokeCap.BUTT,
                EStrokeCap.BUTT, Stroker.DEFAULT_MITER_LIMIT, 1,
                Collections.singletonList(new PathRegion(clip, EFillRule.NON_ZERO)), TOLERANCE, "test", tessellator,
                fill);
        assertEquals(10, fill.area(), AREA_EPSILON);
    }

    // With round joins and caps the stroke is the points at most the half width from the line (its arcs inscribed
    // polygons of steps of pi / 16, within 0.5 % of the half width): covered nearer, empty farther
    @Test
    void randomLinesAreCoveredByTheirDistance() {
        Random random = new Random(20261216L);
        for (int test = 0; test < 200; test++) {
            boolean closed = test % 4 == 0;
            int points = 2 + random.nextInt(12);
            float[] coordinates = new float[points * 2];
            for (int i = 0; i < coordinates.length; i++)
                coordinates[i] = random.nextFloat() * 50;
            Polylines lines = lines(closed, coordinates);
            float halfWidth = 0.3f + random.nextFloat() * 6;
            area(lines, EStrokeJoin.ROUND, EStrokeCap.ROUND, halfWidth);
            for (int sample = 0; sample < 400; sample++) {
                double x = -8 + random.nextDouble() * 66, y = -8 + random.nextDouble() * 66;
                double distance = distance(coordinates, closed, x, y);
                String where = "case " + test + ", point " + x + ", " + y + " at " + distance + " for a half width "
                        + halfWidth;
                if (distance < halfWidth * 0.99 - 0.01)
                    assertTrue(FillChecks.covers(fill, x, y), "not covered: " + where);
                else if (distance > halfWidth * 1.01 + 0.01)
                    assertFalse(FillChecks.covers(fill, x, y), "covered: " + where);
            }
        }
    }

    // Small closed polylines under a stroke about as wide as them: convex, concave or crossing themselves, in both
    // directions, against the distance to the line; the inner side left out only when nothing stays uncovered
    @Test
    void smallClosedShapesUnderAWideStroke() {
        Random random = new Random(20261227L);
        for (int test = 0; test < 150; test++) {
            int points = 3 + random.nextInt(8);
            boolean onAnEllipse = test % 2 == 0;
            float radiusX = 2 + random.nextFloat() * 8, radiusY = 2 + random.nextFloat() * 8;
            int direction = random.nextBoolean() ? 1 : -1;
            float[] coordinates = new float[points * 2];
            for (int i = 0; i < points; i++) {
                double angle = direction * 2 * Math.PI * (i + 0.8 * random.nextDouble()) / points;
                float reach = onAnEllipse ? 1 : 0.2f + 0.8f * random.nextFloat();
                coordinates[i * 2] = 500 + reach * radiusX * (float) Math.cos(angle);
                coordinates[i * 2 + 1] = -300 + reach * radiusY * (float) Math.sin(angle);
            }
            float halfWidth = (0.3f + random.nextFloat()) * Math.min(radiusX, radiusY);
            area(lines(true, coordinates), EStrokeJoin.ROUND, EStrokeCap.ROUND, halfWidth);
            for (int sample = 0; sample < 100; sample++) {
                double x = 500 + (random.nextDouble() * 2 - 1) * 20, y = -300 + (random.nextDouble() * 2 - 1) * 20;
                double distance = distance(coordinates, true, x, y);
                String where = "case " + test + ", point " + x + ", " + y + " at " + distance + " for a half width "
                        + halfWidth;
                if (distance < halfWidth * 0.99 - 0.02)
                    assertTrue(FillChecks.covers(fill, x, y), "not covered: " + where);
                else if (distance > halfWidth * 1.01 + 0.02)
                    assertFalse(FillChecks.covers(fill, x, y), "covered: " + where);
            }
        }
    }

    @Test
    void theInnerSideIsLeftOutWhenTheStrokeCoversAConvexShape() {
        // A square of side 10: its largest circle inside has a radius of 5
        for (float[] square : new float[][]{{0, 0, 10, 0, 10, 10, 0, 10}, {0, 0, 0, 10, 10, 10, 10, 0}}) {
            Polylines lines = lines(true, square);
            assertEquals(2, subpaths(lines, 4.9f));
            assertEquals(1, subpaths(lines, 5.1f));
            assertEquals(20 * 20, area(lines, EStrokeJoin.MITER, EStrokeCap.BUTT, 5), AREA_EPSILON);
        }
        // A pentagram turns always to the same side, twice around: not convex; nor is a bow tie, of no area
        float[] pentagram = new float[10];
        for (int i = 0; i < 5; i++) {
            pentagram[i * 2] = 10 * (float) Math.cos(4 * Math.PI * i / 5);
            pentagram[i * 2 + 1] = 10 * (float) Math.sin(4 * Math.PI * i / 5);
        }
        assertEquals(2, subpaths(lines(true, pentagram), 50));
        assertEquals(2, subpaths(lines(true, new float[]{0, 0, 10, 10, 10, 0, 0, 10}), 50));
        // A segment walked there and back
        assertEquals(2, subpaths(lines(true, new float[]{0, 0, 10, 0}), 50));
    }

    private int subpaths(Polylines lines, float halfWidth) {
        return outline.outline(lines, EStrokeJoin.MITER, EStrokeCap.BUTT, EStrokeCap.BUTT,
                Stroker.DEFAULT_MITER_LIMIT, halfWidth).subpathCount();
    }

    private static double distance(float[] coordinates, boolean closed, double x, double y) {
        int points = coordinates.length / 2;
        double best = Double.MAX_VALUE;
        int segments = closed ? points : points - 1;
        for (int i = 0; i < segments; i++) {
            int j = (i + 1) % points;
            double ax = coordinates[i * 2], ay = coordinates[i * 2 + 1];
            double dx = coordinates[j * 2] - ax, dy = coordinates[j * 2 + 1] - ay;
            double lengthSquared = dx * dx + dy * dy;
            double t = lengthSquared == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy)
                    / lengthSquared));
            // Not Math.hypot, ten times slower: millions of calls
            double toX = x - ax - dx * t;
            double toY = y - ay - dy * t;
            best = Math.min(best, Math.sqrt(toX * toX + toY * toY));
        }
        return best;
    }

    // A dashed polyline turned into a fill and clipped: the arrays grown by the first call, the next ones allocate
    // nothing (miter joins and butt caps: a few hundred points, under the size where the sort of the tessellator
    // allocates, PathTessellatorTest.aLargeFillAllocatesNothingOnceGrown)
    @Test
    void aStrokeAsAFillAllocatesNothingOnceGrown() {
        Polylines line = lines(false, new float[]{0, 0, 20, 0, 20, 20, 0, 20, 10, -5});
        float[] dashes = {6, 2};
        List<PathRegion> clips = Collections.singletonList(new PathRegion(lines(true,
                new float[]{2, -10, 30, -10, 30, 30, 2, 30}), EFillRule.NON_ZERO));
        strokes.fillStroke(line, dashes, 0f, EStrokeJoin.MITER, EStrokeCap.BUTT, EStrokeCap.BUTT,
                Stroker.DEFAULT_MITER_LIMIT, 1.5f, clips, TOLERANCE, "test", tessellator, fill);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; i++)
                strokes.fillStroke(line, dashes, 0f, EStrokeJoin.MITER, EStrokeCap.BUTT, EStrokeCap.BUTT,
                        Stroker.DEFAULT_MITER_LIMIT, 1.5f, clips, TOLERANCE, "test", tessellator, fill);
        }, 200);
    }
}
