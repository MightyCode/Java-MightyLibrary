package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.graphics.path.EFillRule;
import io.github.mightycode.mightylib.graphics.path.PathDetail;
import io.github.mightycode.mightylib.graphics.path.Polylines;
import io.github.mightycode.mightylib.graphics.path.VectorPath;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.CropRegion;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The geometry of a PathRenderer without GL: built again only when its level of detail, size, reference point, rule
// or path change; the box of the path mapped onto the size
class PathShapeTest {
    private static final float EPSILON = 1e-3f;

    // A circle of radius 50 around (50, 50): a box of 100
    private static VectorPath circle() {
        return new VectorPath.Builder().moveTo(100, 50).arcTo(50, 50, 0, false, true, 0, 50)
                .arcTo(50, 50, 0, false, true, 100, 50).close().build();
    }

    @Test
    void theLevelFollowsTheSizeOfAPixelByPowersOfTwo() {
        PathShape shape = new PathShape();
        shape.setPath(circle());
        // The box of 100 drawn on 100 world units: one world unit per path unit
        assertEquals(0, shape.level(1f, 100, 100, 0.5f, 0.5f));
        assertEquals(1, shape.level(0.7f, 100, 100, 0.5f, 0.5f));
        assertEquals(1, shape.level(0.5f, 100, 100, 0.5f, 0.5f));
        assertEquals(2, shape.level(0.49f, 100, 100, 0.5f, 0.5f));
        assertEquals(-1, shape.level(2f, 100, 100, 0.5f, 0.5f));
        // Stretched twice: one level more; the axis stretched the most counts
        assertEquals(1, shape.level(1f, 200, 100, 0.5f, 0.5f));
        assertEquals(1, shape.level(1f, 50, -200, 0.5f, 0.5f));
    }

    @Test
    void theLevelStopsAtThePrecisionOfFloats() {
        PathShape shape = new PathShape();
        shape.setPath(circle());
        // Path coordinates up to 100: the finest level a float holds there, whatever the zoom
        int ceiling = PathDetail.maxLevel(100f);
        assertEquals(ceiling, shape.level(1e-9f, 100, 100, 0.5f, 0.5f));
        assertEquals(ceiling - 1, shape.level(Math.scalb(1f, -(ceiling - 1)), 100, 100, 0.5f, 0.5f));
        // A frame of the shape far wider than the path (its reference point far away): the frame bounds it
        int far = shape.level(1e-9f, 100, 100, 1000f, 0.5f);
        assertEquals(PathDetail.maxLevel(1000f * 100f), far);
    }

    @Test
    void theGeometryIsBuiltAgainOnlyWhenItChanges() {
        PathShape shape = new PathShape();
        shape.setPath(circle());
        assertTrue(shape.outdated(0, 100, 100, 0.5f, 0.5f));
        shape.build(0, 100, 100, 0.5f, 0.5f, "circle");
        assertEquals(1, shape.builds());

        // The same level: nothing to build, whatever the zoom inside the level
        for (float worldPerPixel : new float[]{1f, 1.2f, 1.5f, 1.99f})
            assertFalse(shape.outdated(shape.level(worldPerPixel, 100, 100, 0.5f, 0.5f), 100, 100, 0.5f, 0.5f));
        // Another level, size, reference point, rule or path
        assertTrue(shape.outdated(1, 100, 100, 0.5f, 0.5f));
        assertTrue(shape.outdated(0, 101, 100, 0.5f, 0.5f));
        assertTrue(shape.outdated(0, 100, 100, 0f, 0.5f));
        shape.setRule(EFillRule.EVEN_ODD);
        assertTrue(shape.outdated(0, 100, 100, 0.5f, 0.5f));
        shape.build(0, 100, 100, 0.5f, 0.5f, "circle");
        shape.setPath(circle());
        assertTrue(shape.outdated(0, 100, 100, 0.5f, 0.5f));
        assertEquals(2, shape.builds());
    }

    @Test
    void aHigherLevelHasMorePointsWithinItsTolerance() {
        PathShape shape = new PathShape();
        shape.setPath(circle());
        int previous = 0;
        for (int level = -2; level <= 4; ++level) {
            shape.build(level, 100, 100, 0.5f, 0.5f, "circle");
            Polylines lines = shape.lines();
            assertTrue(lines.pointCount() > previous, "level " + level + ": " + lines.pointCount());
            previous = lines.pointCount();
            // Every point on the circle (its arcs are cubics, off by 2.7e-4 of the radius), every chord within the
            // tolerance of the level
            float tolerance = PathDetail.tolerance(level);
            for (int i = 0; i < lines.pointCount(); ++i) {
                int next = (i + 1) % lines.pointCount();
                assertEquals(50, Math.hypot(lines.x(i), lines.y(i)), 50 * 3e-4);
                double middle = Math.hypot((lines.x(i) + lines.x(next)) / 2, (lines.y(i) + lines.y(next)) / 2);
                assertTrue(50 - middle <= tolerance + 50 * 3e-4, "level " + level + ": " + (50 - middle));
            }
            // The fill: the circle short of its chords
            assertEquals(Math.PI * 2500, shape.fill().area(), 2 * Math.PI * 50 * tolerance + 1);
        }
    }

    @Test
    void theBoxIsMappedOntoTheSizeFromTheReferencePoint() {
        PathShape shape = new PathShape();
        shape.setPath(new VectorPath.Builder().moveTo(10, 10).lineTo(30, 10).lineTo(30, 20).lineTo(10, 20).close()
                .build());
        // Stretched on 40 by -20 (mirrored), the reference point at the left bottom of the box
        shape.build(0, 40, -20, 0f, 1f, "rectangle");
        Polylines lines = shape.lines();
        assertEquals(4, lines.pointCount());
        float[] expected = {0, 20, 40, 20, 40, 0, 0, 0};
        for (int i = 0; i < 4; ++i) {
            assertEquals(expected[i * 2], lines.x(i), EPSILON, "x of " + i);
            assertEquals(expected[i * 2 + 1], lines.y(i), EPSILON, "y of " + i);
        }
        assertEquals(800, Math.abs(shape.fill().area()), EPSILON);
        assertTrue(shape.fill().area() > 0, "triangles turning positively even mirrored");
    }

    @Test
    void anEmptyPathHasNoGeometry() {
        PathShape shape = new PathShape();
        shape.build(0, 10, 10, 0.5f, 0.5f, "empty");
        assertEquals(0, shape.lines().pointCount());
        assertTrue(shape.fill().isEmpty());
    }

    // From the frame of the shape to clip space: the view centered on (x, y), half of it this many units wide
    private static Matrix4f view(float x, float y, float half) {
        return new Matrix4f().scale(1f / half, 1f / half, 1f).translate(-x, -y, 0f);
    }

    // Zoomed deep on the edge of the circle: its region only, built again only when the view goes into another cell
    @Test
    void zoomedDeepTheRegionOfTheViewIsBuilt() {
        PathShape whole = new PathShape(), cropped = new PathShape();
        whole.setPath(circle());
        cropped.setPath(circle());
        int level = 14;
        assertEquals(CropRegion.EKind.WHOLE, whole.choose(view(0, 0, 100), level, 100, 100, 0.5f, 0.5f));
        whole.build(level, 100, 100, 0.5f, 0.5f, 0f, "circle");
        assertEquals(CropRegion.EKind.REGION, cropped.choose(view(50, 0.3f, 0.05f), level, 100, 100, 0.5f, 0.5f));
        assertTrue(cropped.outdated(level, 100, 100, 0.5f, 0.5f));
        cropped.build(level, 100, 100, 0.5f, 0.5f, 1f, "circle");
        assertEquals(1, cropped.builds());
        assertTrue(cropped.fill().vertexCount() * 10 < whole.fill().vertexCount(),
                cropped.fill().vertexCount() + " of " + whole.fill().vertexCount());
        // The edge in the view: the points of the whole circle there, within the tolerance of the level
        float tolerance = PathDetail.tolerance(level);
        Polylines lines = cropped.lines();
        int seen = 0;
        for (int i = 0; i < lines.pointCount(); i++) {
            float x = lines.x(i), y = lines.y(i);
            // The region of 3 cells of 0.125 around the view
            if (Math.abs(y - 0.3f) > 0.15f || Math.abs(x - 50f) > 0.15f)
                continue;
            assertEquals(50.0, Math.hypot(x, y), 4 * tolerance, "point " + i);
            ++seen;
        }
        assertTrue(seen > 2, "points seen " + seen);

        // The view moves within its cell: nothing to build; into the next cell: built again
        cropped.choose(view(50, 0.31f, 0.05f), level, 100, 100, 0.5f, 0.5f);
        assertFalse(cropped.outdated(level, 100, 100, 0.5f, 0.5f));
        cropped.choose(view(50, 0.6f, 0.05f), level, 100, 100, 0.5f, 0.5f);
        assertTrue(cropped.outdated(level, 100, 100, 0.5f, 0.5f));
        // A view out of the path: the whole path at the fallback level
        assertEquals(CropRegion.EKind.OUTSIDE, cropped.choose(view(500, 0, 0.05f), level, 100, 100, 0.5f, 0.5f));
        cropped.build(level, 100, 100, 0.5f, 0.5f, 1f, "circle");
        assertEquals(cropped.region().fallback(), cropped.builtLevel());
    }
}
