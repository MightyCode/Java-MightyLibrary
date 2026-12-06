package io.github.mightycode.mightylib.graphics.path;

import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PathMeasureTest {
    private static final float EPSILON = 1e-4f;

    private static VectorPath circle(float radius) {
        // Two half circles from (radius, 0), increasing angle
        return new VectorPath.Builder()
                .moveTo(radius, 0)
                .arcTo(radius, radius, 0, false, true, -radius, 0)
                .arcTo(radius, radius, 0, false, true, radius, 0)
                .close()
                .build();
    }

    @Test
    void circleLengthIsTwoPiR() {
        for (float radius : new float[]{0.01f, 1f, 50f, 10000f}) {
            float length = new PathMeasure(circle(radius)).length();
            double expected = 2 * Math.PI * radius;
            assertEquals(expected, length, expected * 1e-4, "radius " + radius);
        }
    }

    @Test
    void lineLengthIsExact() {
        PathMeasure measure = new PathMeasure(new VectorPath.Builder().moveTo(0, 0).lineTo(3, 4).build());
        assertEquals(5f, measure.length());
        assertEquals(1, measure.subpathCount());
    }

    @Test
    void pointAndTangentAtHalfTheLength() {
        PathMeasure line = new PathMeasure(new VectorPath.Builder().moveTo(0, 0).lineTo(3, 4).build());
        Vector2f point = line.point(2.5f, new Vector2f());
        assertEquals(1.5f, point.x, EPSILON);
        assertEquals(2f, point.y, EPSILON);
        Vector2f tangent = line.tangent(2.5f, new Vector2f());
        assertEquals(0.6f, tangent.x, EPSILON);
        assertEquals(0.8f, tangent.y, EPSILON);

        PathMeasure circle = new PathMeasure(circle(10));
        Vector2f half = circle.point(circle.length() / 2, new Vector2f());
        assertEquals(-10f, half.x, 1e-2f);
        assertEquals(0f, half.y, 1e-2f);
        // Going toward negative y at the half (increasing angle); the tangent is that of a chord of the polyline
        Vector2f direction = circle.tangent(circle.length() / 2, new Vector2f());
        assertEquals(0f, direction.x, 0.05f);
        assertEquals(-1f, direction.y, 1e-2f);
    }

    @Test
    void distanceIsClampedAndClosingSegmentsCount() {
        VectorPath square = new VectorPath.Builder().moveTo(0, 0).lineTo(10, 0).lineTo(10, 10).lineTo(0, 10).close()
                .build();
        PathMeasure measure = new PathMeasure(square);
        assertEquals(40f, measure.length());
        Vector2f point = measure.point(35, new Vector2f());
        assertEquals(0f, point.x, EPSILON);
        assertEquals(5f, point.y, EPSILON);
        assertEquals(0f, measure.point(-5, new Vector2f()).x);
        Vector2f end = measure.point(100, new Vector2f());
        assertEquals(0f, end.x, EPSILON);
        assertEquals(0f, end.y, EPSILON);
    }

    @Test
    void distancesRunAcrossTheSubpaths() {
        VectorPath path = new VectorPath.Builder().moveTo(0, 0).lineTo(10, 0).moveTo(0, 5).lineTo(0, 15).build();
        PathMeasure measure = new PathMeasure(path);
        assertEquals(2, measure.subpathCount());
        assertEquals(10f, measure.length(0));
        assertEquals(20f, measure.length());
        Vector2f point = measure.point(12, new Vector2f());
        assertEquals(0f, point.x, EPSILON);
        assertEquals(7f, point.y, EPSILON);
        // Between the two subpaths: the end of the first one
        assertEquals(10f, measure.point(10, new Vector2f()).x, EPSILON);
    }

    @Test
    void emptyPathHasNoLength() {
        PathMeasure measure = new PathMeasure(VectorPath.EMPTY);
        assertEquals(0f, measure.length());
        assertEquals(0, measure.subpathCount());
        assertEquals(1f, measure.tangent(3, new Vector2f()).x);
    }
}
