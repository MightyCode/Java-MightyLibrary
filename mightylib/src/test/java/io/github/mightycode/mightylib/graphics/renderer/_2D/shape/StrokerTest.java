package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.graphics.path.PathFlattener;
import io.github.mightycode.mightylib.graphics.path.Polylines;
import io.github.mightycode.mightylib.graphics.path.VectorPath;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The triangles of the strokes, for each join and cap, and the vertices placed for a width
class StrokerTest {
    private static final float EPSILON = 1e-4f;
    // Vertices and triangles of a butt or square cap: the two edge vertices, then the fringe quad
    private static final int FLAT_CAP_VERTICES = 6;
    private static final int FLAT_CAP_TRIANGLES = 2;
    private static final int ROUND_STEPS = 16;

    private static List<Vector2f> points(float... coordinates) {
        List<Vector2f> points = new ArrayList<>();
        for (int i = 0; i < coordinates.length; i += 2)
            points.add(new Vector2f(coordinates[i], coordinates[i + 1]));
        return points;
    }

    private static StrokeGeometry stroke(List<Vector2f> points, boolean closed, EStrokeJoin join, EStrokeCap cap) {
        return Stroker.stroke(points, closed, join, cap, Stroker.DEFAULT_MITER_LIMIT);
    }

    private static int triangles(StrokeGeometry geometry) {
        assertEquals(0, geometry.indexCount() % 3);
        return geometry.indexCount() / 3;
    }

    // Twice the signed area of each triangle once placed, none flat, but those of an inner vertex of a join placed at
    // the corner of its segment (the meeting point of the inner edges limited), flat by design
    private static void assertNoDegenerateTriangle(StrokeGeometry geometry, float halfWidth, float fringe) {
        int[] indices = geometry.indices();
        for (int i = 0; i < indices.length; i += 3) {
            Vector2f a = geometry.position(indices[i], halfWidth, fringe);
            Vector2f b = geometry.position(indices[i + 1], halfWidth, fringe);
            Vector2f c = geometry.position(indices[i + 2], halfWidth, fringe);
            float area = Math.abs((b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x));
            boolean corner = false;
            for (int k = i; k < i + 3; k++)
                corner |= geometry.limits()[indices[k]] < 0f && halfWidth + fringe > -geometry.limits()[indices[k]];
            assertTrue(area > 1e-5f || corner, "triangle " + i / 3 + " is flat: " + a + " " + b + " " + c);
        }
        for (int index : indices)
            assertTrue(index >= 0 && index < geometry.vertexCount());
    }

    @Test
    void aSegmentWithButtCapsIsAQuadAndTwoFringes() {
        StrokeGeometry geometry = stroke(points(0, 0, 10, 0), false, EStrokeJoin.MITER, EStrokeCap.BUTT);
        assertEquals(2 * FLAT_CAP_VERTICES, geometry.vertexCount());
        assertEquals(2 + 2 * FLAT_CAP_TRIANGLES, triangles(geometry));
        assertNoDegenerateTriangle(geometry, 2f, 0.5f);
    }

    @Test
    void roundCapsAreHalfDisks() {
        StrokeGeometry geometry = stroke(points(0, 0, 10, 0), false, EStrokeJoin.MITER, EStrokeCap.ROUND);
        // Per cap: the two edge vertices, the center, the rim
        assertEquals(2 * (2 + 1 + ROUND_STEPS + 1), geometry.vertexCount());
        assertEquals(2 + 2 * ROUND_STEPS, triangles(geometry));
        assertNoDegenerateTriangle(geometry, 2f, 0.5f);

        // The rim at half the width plus the fringe from the end point
        for (int i = 0; i < geometry.vertexCount(); ++i) {
            if (geometry.sides()[i] != 0f)
                assertEquals(2.5f, distanceToNearestEnd(geometry.position(i, 2f, 0.5f)), EPSILON);
        }
    }

    @Test
    void eachEndHasItsOwnCap() {
        StrokeGeometry geometry = Stroker.stroke(points(0, 0, 10, 0), false, EStrokeJoin.MITER, EStrokeCap.ROUND,
                EStrokeCap.BUTT, Stroker.DEFAULT_MITER_LIMIT);
        // A round cap at the start, a butt one at the end
        assertEquals((2 + 1 + ROUND_STEPS + 1) + FLAT_CAP_VERTICES, geometry.vertexCount());
        assertEquals(2 + ROUND_STEPS + FLAT_CAP_TRIANGLES, triangles(geometry));
        assertNoDegenerateTriangle(geometry, 2f, 0.5f);

        // The end stops half a fringe after the end point, the start goes round before it
        assertEquals(10f + 0.5f, maxX(geometry, 2f, 0.5f), EPSILON);
        float minX = Float.MAX_VALUE;
        for (int i = 0; i < geometry.vertexCount(); ++i)
            minX = Math.min(minX, geometry.position(i, 2f, 0.5f).x);
        assertEquals(-2.5f, minX, EPSILON);
    }

    @Test
    void aDotIsItsTwoCapsAlone() {
        Polylines dot = new Polylines();
        dot.addDot(3, 4, 0, 1, 5);
        for (EStrokeCap cap : EStrokeCap.values()) {
            StrokeGeometry.Builder builder = new StrokeGeometry.Builder();
            Stroker.stroke(dot, EStrokeJoin.MITER, cap, cap, Stroker.DEFAULT_MITER_LIMIT, builder);
            StrokeGeometry geometry = builder.build();
            if (cap == EStrokeCap.BUTT) {
                assertEquals(0, geometry.vertexCount());
                continue;
            }
            assertNoDegenerateTriangle(geometry, 2f, 0.5f);
            assertEquals(cap == EStrokeCap.ROUND ? 2 * ROUND_STEPS : 2 * FLAT_CAP_TRIANGLES, triangles(geometry));
            // The four sides of the square and points of the disk
            for (float[] side : new float[][]{{1, 0}, {0, 1}, {-1, 0}, {0, -1}}) {
                assertTrue(covered(geometry, 2f, new Vector2f(3 + 1.9f * side[0], 4 + 1.9f * side[1])),
                        cap + " " + side[0] + " " + side[1]);
                assertFalse(covered(geometry, 2f, new Vector2f(3 + 2.1f * side[0], 4 + 2.1f * side[1])),
                        cap + " " + side[0] + " " + side[1]);
            }
            assertEquals(cap == EStrokeCap.SQUARE, covered(geometry, 2f, new Vector2f(4.9f, 5.9f)));
        }
    }

    private static float distanceToNearestEnd(Vector2f point) {
        return Math.min(point.distance(0, 0), point.distance(10, 0));
    }

    @Test
    void theButtCapEndsHalfAFringeAfterTheEndPointAndTheSquareOneHalfAWidth() {
        StrokeGeometry butt = stroke(points(0, 0, 10, 0), false, EStrokeJoin.MITER, EStrokeCap.BUTT);
        StrokeGeometry square = stroke(points(0, 0, 10, 0), false, EStrokeJoin.MITER, EStrokeCap.SQUARE);
        float halfWidth = 2f;
        float fringe = 0.5f;

        assertEquals(10f + fringe, maxX(butt, halfWidth, fringe), EPSILON);
        assertEquals(10f + halfWidth + fringe, maxX(square, halfWidth, fringe), EPSILON);

        // Along: the distance beyond the end goes from inside to +fringe / 2 at the far vertices
        float[] alongs = square.alongs();
        float farthest = -Float.MAX_VALUE;
        for (int i = 0; i < square.vertexCount(); ++i)
            farthest = Math.max(farthest, alongs[i * 2] * halfWidth + alongs[i * 2 + 1] * fringe);
        assertEquals(fringe / 2, farthest, EPSILON);
    }

    private static float maxX(StrokeGeometry geometry, float halfWidth, float fringe) {
        float max = -Float.MAX_VALUE;
        for (int i = 0; i < geometry.vertexCount(); ++i)
            max = Math.max(max, geometry.position(i, halfWidth, fringe).x);
        return max;
    }

    @Test
    void aRightAngleMiterMeetsTheEdgesInsideAndOutside() {
        StrokeGeometry geometry = stroke(points(0, 0, 10, 0, 10, 10), false, EStrokeJoin.MITER, EStrokeCap.BUTT);
        // Join: inner point of each segment, two outer vertices, center, tip
        assertEquals(2 * FLAT_CAP_VERTICES + 6, geometry.vertexCount());
        assertEquals(2 * 2 + 2 * FLAT_CAP_TRIANGLES + 4, triangles(geometry));
        assertNoDegenerateTriangle(geometry, 1f, 0.25f);

        List<Vector2f> placed = placed(geometry, 1f, 0f);
        assertTrue(contains(placed, new Vector2f(9, 1)), "inner meeting point");
        assertTrue(contains(placed, new Vector2f(11, -1)), "miter tip");
    }

    @Test
    void bevelAndRoundJoins() {
        StrokeGeometry bevel = stroke(points(0, 0, 10, 0, 10, 10), false, EStrokeJoin.BEVEL, EStrokeCap.BUTT);
        assertEquals(2 * FLAT_CAP_VERTICES + 5, bevel.vertexCount());
        assertEquals(2 * 2 + 2 * FLAT_CAP_TRIANGLES + 3, triangles(bevel));
        assertNoDegenerateTriangle(bevel, 1f, 0.25f);

        // A quarter turn: 8 steps of the fan, 7 vertices between the outer ones
        StrokeGeometry round = stroke(points(0, 0, 10, 0, 10, 10), false, EStrokeJoin.ROUND, EStrokeCap.BUTT);
        assertEquals(2 * FLAT_CAP_VERTICES + 5 + 7, round.vertexCount());
        assertEquals(2 * 2 + 2 * FLAT_CAP_TRIANGLES + 2 + 8, triangles(round));
        assertNoDegenerateTriangle(round, 1f, 0.25f);
        for (Vector2f point : placed(round, 1f, 0f)) {
            if (point.distance(10, 0) > 0.5f && point.x > 10f && point.y < 0f)
                assertEquals(1f, point.distance(10, 0), EPSILON, "the fan is on the circle of the half width");
        }
    }

    @Test
    void aSharpMiterBecomesABevelBeyondTheLimit() {
        // Turn of 170 degrees: the miter would be 11.5 times the width
        double angle = Math.toRadians(170);
        List<Vector2f> sharp = points(0, 0, 10, 0, 10 + 10 * (float) Math.cos(angle), 10 * (float) Math.sin(angle));

        StrokeGeometry limited = Stroker.stroke(sharp, false, EStrokeJoin.MITER, EStrokeCap.BUTT, 4f);
        StrokeGeometry bevel = Stroker.stroke(sharp, false, EStrokeJoin.BEVEL, EStrokeCap.BUTT, 4f);
        assertEquals(bevel.vertexCount(), limited.vertexCount());
        assertEquals(triangles(bevel), triangles(limited));

        StrokeGeometry generous = Stroker.stroke(sharp, false, EStrokeJoin.MITER, EStrokeCap.BUTT, 20f);
        assertEquals(bevel.vertexCount() + 1, generous.vertexCount());
        assertEquals(triangles(bevel) + 1, triangles(generous));
        assertNoDegenerateTriangle(generous, 0.5f, 0.25f);
    }

    @Test
    void aClosedLineHasAJoinAtEveryPointAndNoCap() {
        List<Vector2f> square = points(0, 0, 10, 0, 10, 10, 0, 10);
        StrokeGeometry closed = stroke(square, true, EStrokeJoin.MITER, EStrokeCap.ROUND);
        assertEquals(4 * 6, closed.vertexCount());
        assertEquals(4 * 2 + 4 * 4, triangles(closed));
        assertNoDegenerateTriangle(closed, 1f, 0.25f);

        // The last point repeating the first one changes nothing
        List<Vector2f> repeated = new ArrayList<>(square);
        repeated.add(new Vector2f(0, 0));
        StrokeGeometry same = stroke(repeated, true, EStrokeJoin.MITER, EStrokeCap.ROUND);
        assertEquals(closed.vertexCount(), same.vertexCount());
        assertArrayEquals(closed.indices(), same.indices());
    }

    @Test
    void repeatedPointsAreIgnored() {
        StrokeGeometry once = stroke(points(0, 0, 10, 0), false, EStrokeJoin.ROUND, EStrokeCap.BUTT);
        StrokeGeometry repeated = stroke(points(0, 0, 0, 0, 10, 0, 10, 0, 10, 0), false, EStrokeJoin.ROUND,
                EStrokeCap.BUTT);
        assertEquals(once.vertexCount(), repeated.vertexCount());
        assertArrayEquals(once.indices(), repeated.indices());

        assertTrue(stroke(points(3, 3, 3, 3), false, EStrokeJoin.ROUND, EStrokeCap.ROUND).isEmpty());
        assertTrue(stroke(points(3, 3), true, EStrokeJoin.ROUND, EStrokeCap.ROUND).isEmpty());
        assertTrue(stroke(new ArrayList<>(), false, EStrokeJoin.ROUND, EStrokeCap.ROUND).isEmpty());
    }

    @Test
    void collinearSegmentsShareTheirVertices() {
        StrokeGeometry geometry = stroke(points(0, 0, 5, 0, 10, 0), false, EStrokeJoin.ROUND, EStrokeCap.BUTT);
        assertEquals(2 * FLAT_CAP_VERTICES + 2, geometry.vertexCount());
        assertEquals(2 * 2 + 2 * FLAT_CAP_TRIANGLES, triangles(geometry));
        assertNoDegenerateTriangle(geometry, 1f, 0.25f);
    }

    @Test
    void aUTurnHasAHalfDiskWithTheRoundJoinAndNothingOtherwise() {
        List<Vector2f> back = points(0, 0, 10, 0, 0, 0);
        StrokeGeometry miter = stroke(back, false, EStrokeJoin.MITER, EStrokeCap.BUTT);
        assertEquals(2 * FLAT_CAP_VERTICES + 4, miter.vertexCount());
        assertEquals(2 * 2 + 2 * FLAT_CAP_TRIANGLES, triangles(miter));
        assertNoDegenerateTriangle(miter, 1f, 0.25f);

        StrokeGeometry round = stroke(back, false, EStrokeJoin.ROUND, EStrokeCap.BUTT);
        assertEquals(miter.vertexCount() + 1 + ROUND_STEPS + 1, round.vertexCount());
        assertEquals(triangles(miter) + ROUND_STEPS, triangles(round));
        assertNoDegenerateTriangle(round, 1f, 0.25f);
        // The half disk is beyond the turning point
        assertEquals(11f + 0.25f, maxX(round, 1f, 0.25f), EPSILON);
    }

    @Test
    void theEdgesAreExtrudedByUnitVectorsAcrossTheLine() {
        StrokeGeometry geometry = stroke(points(0, 0, 3, 4), false, EStrokeJoin.MITER, EStrokeCap.BUTT);
        Vector2f direction = new Vector2f(0.6f, 0.8f);
        Vector2f left = new Vector2f(-0.8f, 0.6f);
        float[] extrusions = geometry.extrusions();
        float[] fringes = geometry.fringeExtrusions();
        float[] sides = geometry.sides();
        for (int i = 0; i < geometry.vertexCount(); ++i) {
            Vector2f extrusion = new Vector2f(extrusions[i * 2], extrusions[i * 2 + 1]);
            assertEquals(1f, extrusion.length(), EPSILON);
            assertEquals(1f, Math.abs(sides[i]), EPSILON);
            // Across the direction (0.6, 0.8), on the side given
            assertEquals(0f, extrusion.dot(direction), EPSILON);
            assertEquals(Math.signum(sides[i]), Math.signum(extrusion.dot(left)));
            // The fringe extrusion of a butt cap is along the line
            Vector2f fringe = new Vector2f(fringes[i * 2], fringes[i * 2 + 1]);
            assertTrue(fringe.length() == 0f || Math.abs(Math.abs(fringe.dot(direction)) - 1f) < EPSILON);
        }
    }

    @Test
    void theInnerPointIsLimitedByTheShortSegments() {
        // A sharp turn on short segments: the inner point stays within half the shorter one
        StrokeGeometry geometry = stroke(points(0, 0, 1, 0, 0, 0.2f), false, EStrokeJoin.BEVEL, EStrokeCap.BUTT);
        float[] limits = geometry.limits();
        float smallest = Float.MAX_VALUE;
        for (float limit : limits)
            smallest = Math.min(smallest, Math.abs(limit));
        assertTrue(smallest < 1f);

        for (Vector2f point : placed(geometry, 5f, 0f))
            assertTrue(point.length() < 20f, "no vertex thrown far away: " + point);
    }

    // Whether a triangle of the geometry placed for this half width covers the point
    private static boolean covered(StrokeGeometry geometry, float halfWidth, Vector2f point) {
        int[] indices = geometry.indices();
        for (int i = 0; i < indices.length; i += 3) {
            Vector2f a = geometry.position(indices[i], halfWidth, 0f);
            Vector2f b = geometry.position(indices[i + 1], halfWidth, 0f);
            Vector2f c = geometry.position(indices[i + 2], halfWidth, 0f);
            float ab = (b.x - a.x) * (point.y - a.y) - (b.y - a.y) * (point.x - a.x);
            float bc = (c.x - b.x) * (point.y - b.y) - (c.y - b.y) * (point.x - b.x);
            float ca = (a.x - c.x) * (point.y - c.y) - (a.y - c.y) * (point.x - c.x);
            if ((ab >= 0 && bc >= 0 && ca >= 0) || (ab <= 0 && bc <= 0 && ca <= 0))
                return true;
        }
        return false;
    }

    // Every point within 0.9 of the half width of the segment from (x0, y0) to (x1, y1), but near its ends, is
    // covered by the stroke (points off the round numbers, not on an edge shared by two triangles)
    private static void assertSegmentCovered(StrokeGeometry geometry, float halfWidth, float x0, float y0, float x1,
                                             float y1, String name) {
        Vector2f direction = new Vector2f(x1 - x0, y1 - y0);
        float length = direction.length();
        direction.div(length);
        for (int i = 1; i < 20; i++) {
            float t = length * (i + 0.037f) / 20.3f;
            for (int j = -9; j <= 9; j++) {
                float u = halfWidth * (j + 0.013f) / 10f;
                Vector2f point = new Vector2f(x0 + direction.x * t - direction.y * u, y0 + direction.y * t + direction.x * u);
                assertTrue(covered(geometry, halfWidth, point), name + ": " + point + " not covered");
            }
        }
    }

    @Test
    void aShortSegmentDoesNotPinchTheNextOne() {
        // A dash cut just beside two vertices of a flattened curve: a tiny piece at each end
        float[] curve = {0, 0, 0.001f, 0, 10, 0.5f, 10.001f, 0.5001f};
        // A dash across a sharp corner: two short pieces, the inner edges meeting far beyond them
        float[] corner = {0, 0, 1, 0, 0.2f, 1.5f};
        for (EStrokeCap cap : EStrokeCap.values()) {
            for (EStrokeJoin join : EStrokeJoin.values()) {
                StrokeGeometry.Builder builder = new StrokeGeometry.Builder();
                Stroker.stroke(curve, new boolean[]{false, true, true, false}, 0, 4, false, join, cap, cap, 4f,
                        builder);
                StrokeGeometry geometry = builder.build();
                assertSegmentCovered(geometry, 2.5f, 0.001f, 0, 10, 0.5f, cap + " " + join + " curve");

                builder.clear();
                Stroker.stroke(corner, null, 0, 3, false, join, cap, cap, 4f, builder);
                geometry = builder.build();
                assertSegmentCovered(geometry, 2.5f, 0, 0, 1, 0, cap + " " + join + " corner, first");
                assertSegmentCovered(geometry, 2.5f, 1, 0, 0.2f, 1.5f, cap + " " + join + " corner, second");
                assertNoDegenerateTriangle(geometry, 2.5f, 0.5f);
            }
        }
    }

    @Test
    void nullsAreRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> Stroker.stroke(null, false, EStrokeJoin.MITER, EStrokeCap.BUTT, 4f));
        assertThrows(IllegalArgumentException.class,
                () -> Stroker.stroke(points(0, 0, 1, 1), false, null, EStrokeCap.BUTT, 4f));
        assertThrows(IllegalArgumentException.class,
                () -> Stroker.stroke(points(0, 0, 1, 1), false, EStrokeJoin.MITER, null, 4f));
        assertThrows(IllegalArgumentException.class,
                () -> Stroker.stroke(points(0, 0, 1, 1), false, EStrokeJoin.MITER, EStrokeCap.BUTT, null, 4f));
    }

    @Test
    void thePackedAttributesFollowTheVertices() {
        StrokeGeometry geometry = stroke(points(0, 0, 10, 0, 10, 10), false, EStrokeJoin.ROUND, EStrokeCap.SQUARE);
        float[] extrusions = geometry.packedExtrusions();
        float[] coverage = geometry.packedCoverage();
        assertEquals(geometry.vertexCount() * 4, extrusions.length);
        assertEquals(geometry.vertexCount() * 4, coverage.length);
        int last = geometry.vertexCount() - 1;
        assertEquals(geometry.extrusions()[last * 2], extrusions[last * 4]);
        assertEquals(geometry.fringeExtrusions()[last * 2 + 1], extrusions[last * 4 + 3]);
        assertEquals(geometry.sides()[last], coverage[last * 4]);
        assertEquals(geometry.limits()[last], coverage[last * 4 + 3]);
        assertEquals(2 * geometry.vertexCount(), geometry.bases().length);
    }

    private static List<Vector2f> placed(StrokeGeometry geometry, float halfWidth, float fringe) {
        List<Vector2f> placed = new ArrayList<>();
        for (int i = 0; i < geometry.vertexCount(); ++i)
            placed.add(geometry.position(i, halfWidth, fringe));
        return placed;
    }

    private static boolean contains(List<Vector2f> points, Vector2f expected) {
        return points.stream().anyMatch(point -> point.distance(expected) < EPSILON);
    }

    @Test
    void everyJoinAndCapGivesTrianglesWithArea() {
        List<Vector2f> zigzag = points(0, 0, 20, 0, 25, 15, 40, 5, 45, 30, 30, 32);
        for (EStrokeJoin join : EStrokeJoin.values()) {
            for (EStrokeCap cap : EStrokeCap.values()) {
                for (boolean closed : Arrays.asList(false, true))
                    assertNoDegenerateTriangle(stroke(zigzag, closed, join, cap), 1.5f, 0.5f);
            }
        }
    }

    private static float[] coordinates(List<Vector2f> points) {
        float[] coordinates = new float[points.size() * 2];
        for (int i = 0; i < points.size(); i++) {
            coordinates[i * 2] = points.get(i).x;
            coordinates[i * 2 + 1] = points.get(i).y;
        }
        return coordinates;
    }

    private static void assertSameGeometry(StrokeGeometry expected, StrokeGeometry actual) {
        assertArrayEquals(expected.bases(), actual.bases());
        assertArrayEquals(expected.extrusions(), actual.extrusions());
        assertArrayEquals(expected.fringeExtrusions(), actual.fringeExtrusions());
        assertArrayEquals(expected.sides(), actual.sides());
        assertArrayEquals(expected.alongs(), actual.alongs());
        assertArrayEquals(expected.limits(), actual.limits());
        assertArrayEquals(expected.distances(), actual.distances());
        assertArrayEquals(expected.indices(), actual.indices());
    }

    @Test
    void anArrayGivesTheGeometryOfTheList() {
        List<Vector2f> zigzag = points(0, 0, 20, 0, 20, 0, 25, 15, 40, 5, 45, 30, 30, 32);
        float[] padded = new float[zigzag.size() * 2 + 6];
        System.arraycopy(coordinates(zigzag), 0, padded, 4, zigzag.size() * 2);
        for (EStrokeJoin join : EStrokeJoin.values()) {
            for (EStrokeCap cap : EStrokeCap.values()) {
                for (boolean closed : Arrays.asList(false, true)) {
                    StrokeGeometry.Builder builder = new StrokeGeometry.Builder();
                    Stroker.stroke(padded, null, 2, zigzag.size(), closed, join, cap, cap, 4f, builder);
                    assertSameGeometry(stroke(zigzag, closed, join, cap), builder.build());
                }
            }
        }
    }

    @Test
    void polylinesAddedTogetherAreConcatenatedWithShiftedIndices() {
        List<Vector2f> first = points(0, 0, 10, 0, 10, 10);
        List<Vector2f> second = points(20, 0, 30, 5, 40, 0, 50, 5);
        StrokeGeometry one = stroke(first, false, EStrokeJoin.ROUND, EStrokeCap.ROUND);
        StrokeGeometry two = stroke(second, true, EStrokeJoin.MITER, EStrokeCap.BUTT);

        StrokeGeometry.Builder builder = new StrokeGeometry.Builder();
        float[] a = coordinates(first);
        float[] b = coordinates(second);
        Stroker.stroke(a, null, 0, first.size(), false, EStrokeJoin.ROUND, EStrokeCap.ROUND, EStrokeCap.ROUND,
                Stroker.DEFAULT_MITER_LIMIT, builder);
        Stroker.stroke(b, null, 0, second.size(), true, EStrokeJoin.MITER, EStrokeCap.BUTT, EStrokeCap.BUTT,
                Stroker.DEFAULT_MITER_LIMIT, builder);
        StrokeGeometry both = builder.build();

        assertEquals(one.vertexCount() + two.vertexCount(), both.vertexCount());
        int[] indices = both.indices();
        int[] firstIndices = one.indices();
        int[] secondIndices = two.indices();
        assertEquals(firstIndices.length + secondIndices.length, indices.length);
        for (int i = 0; i < firstIndices.length; i++)
            assertEquals(firstIndices[i], indices[i]);
        for (int i = 0; i < secondIndices.length; i++)
            assertEquals(secondIndices[i] + one.vertexCount(), indices[firstIndices.length + i]);
        float[] bases = both.bases();
        float[] secondBases = two.bases();
        for (int i = 0; i < secondBases.length; i++)
            assertEquals(secondBases[i], bases[one.vertexCount() * 2 + i]);

        // Cleared, the builder starts again from nothing
        builder.clear();
        assertTrue(builder.isEmpty());
        Stroker.stroke(a, null, 0, first.size(), false, EStrokeJoin.ROUND, EStrokeCap.ROUND, EStrokeCap.ROUND,
                Stroker.DEFAULT_MITER_LIMIT, builder);
        assertSameGeometry(one, builder.build());
    }

    @Test
    void smoothPointsFollowTheCurveWhateverTheJoin() {
        VectorPath circle = new VectorPath.Builder().moveTo(50, 0)
                .arcTo(50, 50, 0, false, true, -50, 0).arcTo(50, 50, 0, false, true, 50, 0).close().build();
        Polylines polylines = new PathFlattener().flatten(circle, 0.01f);
        int points = polylines.pointCount();
        StrokeGeometry miter = null;
        for (EStrokeJoin join : EStrokeJoin.values()) {
            StrokeGeometry.Builder builder = new StrokeGeometry.Builder();
            Stroker.stroke(polylines, join, EStrokeCap.BUTT, EStrokeCap.BUTT, 1f, builder);
            StrokeGeometry geometry = builder.build();
            if (miter == null)
                miter = geometry;
            else
                assertSameGeometry(miter, geometry);
        }
        // A miter at each point inside the arcs (two inner, two outer, center, tip: no fan), whatever the miter
        // limit; the ends of the arcs are corners (the requested join), here turning too little for more than a bevel
        assertTrue(miter.vertexCount() <= points * 6, miter.vertexCount() + " vertices for " + points + " points");
        assertTrue(miter.vertexCount() >= (points - 2) * 6);
    }

    @Test
    void aSharpSmoothTurnIsRoundAndACuspHasAHalfDisk() {
        float[] corner = {0, 0, 10, 0, 10, 10};
        boolean[] smooth = {false, true, false};
        StrokeGeometry.Builder round = new StrokeGeometry.Builder();
        Stroker.stroke(corner, smooth, 0, 3, false, EStrokeJoin.BEVEL, EStrokeCap.BUTT, EStrokeCap.BUTT, 4f, round);
        StrokeGeometry.Builder roundJoin = new StrokeGeometry.Builder();
        Stroker.stroke(corner, null, 0, 3, false, EStrokeJoin.ROUND, EStrokeCap.BUTT, EStrokeCap.BUTT, 4f, roundJoin);
        assertSameGeometry(roundJoin.build(), round.build());

        float[] cusp = {0, 0, 10, 0, 0, 0.0000001f, 0, 5};
        boolean[] cuspSmooth = {false, true, false, false};
        StrokeGeometry.Builder fan = new StrokeGeometry.Builder();
        Stroker.stroke(cusp, cuspSmooth, 0, 3, false, EStrokeJoin.BEVEL, EStrokeCap.BUTT, EStrokeCap.BUTT, 4f, fan);
        StrokeGeometry.Builder none = new StrokeGeometry.Builder();
        Stroker.stroke(cusp, null, 0, 3, false, EStrokeJoin.BEVEL, EStrokeCap.BUTT, EStrokeCap.BUTT, 4f, none);
        assertEquals(none.vertexCount() + ROUND_STEPS + 2, fan.vertexCount());
    }

    @Test
    void distancesGrowAlongTheLine() {
        List<Vector2f> line = points(0, 0, 3, 4, 3, 10, 0, 14);
        StrokeGeometry geometry = stroke(line, false, EStrokeJoin.ROUND, EStrokeCap.SQUARE);
        float[] distances = geometry.distances();
        assertEquals(geometry.vertexCount(), distances.length);
        assertEquals(0f, distances[0]);
        for (int i = 1; i < distances.length; i++)
            assertTrue(distances[i] >= distances[i - 1], "vertex " + i);
        assertEquals(16f, distances[distances.length - 1], EPSILON);
        // Each vertex is at the distance of its base point
        float[] bases = geometry.bases();
        for (int i = 0; i < distances.length; i++) {
            float x = bases[i * 2], y = bases[i * 2 + 1];
            float expected = x == 0 && y == 0 ? 0 : x == 3 && y == 4 ? 5 : x == 3 && y == 10 ? 11 : 16;
            assertEquals(expected, distances[i], EPSILON);
        }
    }

    @Test
    void polylinesKeepTheirDistances() {
        Polylines polylines = new Polylines();
        polylines.beginSubpath(7);
        polylines.addPoint(0, 0, false);
        polylines.addPoint(4, 0, false);
        polylines.endSubpath(false);
        StrokeGeometry.Builder builder = new StrokeGeometry.Builder();
        Stroker.stroke(polylines, EStrokeJoin.MITER, EStrokeCap.BUTT, EStrokeCap.BUTT, 4f, builder);
        float[] distances = builder.build().distances();
        assertEquals(7f, distances[0]);
        assertEquals(11f, distances[distances.length - 1]);
    }

    @Test
    void pointsOutOfTheArrayAreRefused() {
        StrokeGeometry.Builder builder = new StrokeGeometry.Builder();
        assertThrows(IndexOutOfBoundsException.class, () -> Stroker.stroke(new float[4], null, 1, 2, false,
                EStrokeJoin.MITER, EStrokeCap.BUTT, EStrokeCap.BUTT, 4f, builder));
        assertThrows(IndexOutOfBoundsException.class, () -> Stroker.stroke(new float[4], new boolean[1], 0, 2,
                false, EStrokeJoin.MITER, EStrokeCap.BUTT, EStrokeCap.BUTT, 4f, builder));
        assertThrows(IllegalArgumentException.class, () -> Stroker.stroke(new float[4], null, 0, 2, false,
                null, EStrokeCap.BUTT, EStrokeCap.BUTT, 4f, builder));
    }
}
