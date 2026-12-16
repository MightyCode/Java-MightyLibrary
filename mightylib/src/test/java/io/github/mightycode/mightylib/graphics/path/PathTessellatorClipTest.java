package io.github.mightycode.mightylib.graphics.path;

import io.github.mightycode.mightylib.Allocations;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static io.github.mightycode.mightylib.graphics.path.FillChecks.assertConsistent;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The intersection of a fill with clips: written cases, then properties on random paths of a fixed seed against the
// winding numbers of every source sampled on a grid
class PathTessellatorClipTest {
    private static final double AREA_EPSILON = 1e-3;

    private final PathTessellator tessellator = new PathTessellator();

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

    // Rectangle from (x, y), counter-clockwise with y up unless reversed
    private static float[] rectangle(float x, float y, float width, float height, boolean reversed) {
        return reversed ? new float[]{x, y, x, y + height, x + width, y + height, x + width, y}
                : new float[]{x, y, x + width, y, x + width, y + height, x, y + height};
    }

    private static PathRegion region(EFillRule rule, float[]... subpaths) {
        return new PathRegion(polylines(subpaths), rule);
    }

    private FillGeometry clipped(PathRegion content, PathRegion... clips) {
        FillGeometry geometry = new FillGeometry();
        tessellator.fillClipped(content.polylines(), content.rule(), Arrays.asList(clips), 0, "test", geometry);
        PathRegion[] sources = new PathRegion[clips.length + 1];
        sources[0] = content;
        System.arraycopy(clips, 0, sources, 1, clips.length);
        assertConsistent(sources, 0, geometry);
        return geometry;
    }

    private static PathRegion square(float x, float y, float size) {
        return region(EFillRule.NON_ZERO, rectangle(x, y, size, size, false));
    }

    @Test
    void disjointPathsFillNothing() {
        assertTrue(clipped(square(0, 0, 10), square(20, 0, 10)).isEmpty());
        assertTrue(clipped(square(0, 0, 10), square(5, 20, 10)).isEmpty());
    }

    @Test
    void aPathInsideItsClipIsWhole() {
        FillGeometry geometry = clipped(square(2, 2, 6), square(0, 0, 10));
        assertEquals(36, geometry.area(), AREA_EPSILON);
    }

    @Test
    void aClipInsideItsPathLeavesTheClip() {
        FillGeometry geometry = clipped(square(0, 0, 10), square(2, 3, 4));
        assertEquals(16, geometry.area(), AREA_EPSILON);
    }

    @Test
    void overlappingSquaresLeaveTheirCommonPart() {
        FillGeometry geometry = clipped(square(0, 0, 10), square(6, 4, 10));
        assertEquals(24, geometry.area(), AREA_EPSILON);
        assertEquals(1, geometry.outline().subpathCount());
    }

    @Test
    void sharedAndCollinearSides() {
        // The clip shares the left and right sides of the path for half their length, and its bottom on the middle
        assertEquals(50, clipped(square(0, 0, 10),
                region(EFillRule.NON_ZERO, rectangle(0, 5, 10, 10, false))).area(), AREA_EPSILON);
        // The same square, wound the other way
        assertEquals(100, clipped(square(0, 0, 10),
                region(EFillRule.NON_ZERO, rectangle(0, 0, 10, 10, true))).area(), AREA_EPSILON);
        assertEquals(100, clipped(square(0, 0, 10), square(0, 0, 10)).area(), AREA_EPSILON);
    }

    @Test
    void touchingPathsFillNothing() {
        assertTrue(clipped(square(0, 0, 10), square(10, 10, 10)).isEmpty());
        assertTrue(clipped(square(0, 0, 10), square(10, 0, 10)).isEmpty());
        assertTrue(clipped(square(0, 0, 10), square(10, 3, 4)).isEmpty());
    }

    @Test
    void theRuleOfTheClipCounts() {
        PathRegion content = square(-5, -5, 30);
        float[] outer = rectangle(0, 0, 20, 20, false);
        float[] inner = rectangle(5, 5, 10, 10, false);
        assertEquals(300, clipped(content, region(EFillRule.EVEN_ODD, outer, inner)).area(), AREA_EPSILON);
        assertEquals(400, clipped(content, region(EFillRule.NON_ZERO, outer, inner)).area(), AREA_EPSILON);
        // And the rule of the path: the same rings filled, clipped by a square
        PathRegion rings = region(EFillRule.EVEN_ODD, outer, inner);
        assertEquals(300, clipped(rings, square(-5, -5, 30)).area(), AREA_EPSILON);
    }

    @Test
    void aPathWithAHoleClipped() {
        PathRegion ring = region(EFillRule.NON_ZERO, rectangle(0, 0, 20, 20, false), rectangle(5, 5, 10, 10, true));
        FillGeometry geometry = clipped(ring, region(EFillRule.NON_ZERO, rectangle(10, -5, 30, 30, false)));
        assertEquals(150, geometry.area(), AREA_EPSILON);
        // The hole inside the clip: it stays a hole
        assertEquals(300, clipped(ring, square(-1, -1, 22)).area(), AREA_EPSILON);
    }

    @Test
    void anEmptyClipFillsNothing() {
        assertTrue(clipped(square(0, 0, 10), new PathRegion(new Polylines(), EFillRule.NON_ZERO)).isEmpty());
        assertTrue(clipped(square(0, 0, 10), region(EFillRule.NON_ZERO, new float[]{1, 1, 5, 5})).isEmpty());
        assertTrue(clipped(square(0, 0, 10), region(EFillRule.NON_ZERO, new float[]{1, 1, 5, 5, 9, 9}))
                .isEmpty());
    }

    @Test
    void severalClipsAreIntersected() {
        FillGeometry geometry = clipped(square(0, 0, 10), square(2, 0, 10), square(0, 3, 10), square(-5, -5, 13));
        // [2, 8] x [3, 8]
        assertEquals(30, geometry.area(), AREA_EPSILON);
    }

    @Test
    void noClipFillsAsTheFill() {
        Random random = new Random(11L);
        for (int test = 0; test < 30; test++) {
            Polylines polylines = randomPolylines(random, test % 2 == 0, 100);
            FillGeometry fill = new FillGeometry();
            FillGeometry clipped = new FillGeometry();
            tessellator.fill(polylines, EFillRule.NON_ZERO, 0, null, fill);
            tessellator.fillClipped(polylines, EFillRule.NON_ZERO, Collections.emptyList(), 0, null, clipped);
            assertArrayEquals(fill.positions(), clipped.positions());
            assertArrayEquals(fill.indices(), clipped.indices());
        }
    }

    @Test
    void aClipThatCoversItAllKeepsTheArea() {
        Random random = new Random(5L);
        for (int test = 0; test < 30; test++) {
            Polylines polylines = randomPolylines(random, test % 2 == 0, 100);
            double area = tessellator.fill(polylines, EFillRule.EVEN_ODD).area();
            FillGeometry clipped = clipped(new PathRegion(polylines, EFillRule.EVEN_ODD), square(-10, -10, 120));
            // The grid spans the clip too: its points are rounded a little differently
            assertEquals(area, clipped.area(), AREA_EPSILON + area * 1e-5);
        }
    }

    @Test
    void randomPathsAreClippedAsTheirWindingsSay() {
        Random random = new Random(20261216L);
        FillGeometry alone = new FillGeometry();
        for (int test = 0; test < 300; test++) {
            PathRegion content = new PathRegion(randomPolylines(random, test % 3 == 0, 100),
                    EFillRule.values()[random.nextInt(2)]);
            List<PathRegion> clips = new ArrayList<>();
            int clipCount = 1 + random.nextInt(2);
            for (int c = 0; c < clipCount; c++)
                clips.add(new PathRegion(randomPolylines(random, test % 3 == 0, 100),
                        EFillRule.values()[random.nextInt(2)]));
            // The coarse cases on a grid that holds their points exactly (1/64): on the grid of a polygon given
            // exactly, their collinear points are off it and the cuts cascade (PathTessellatorTest, disabled case)
            float tolerance = test % 3 == 0 ? 0.25f : 0;
            FillGeometry geometry = new FillGeometry();
            tessellator.fillClipped(content.polylines(), content.rule(), clips, tolerance, null, geometry);
            PathRegion[] sources = new PathRegion[clipCount + 1];
            sources[0] = content;
            for (int c = 0; c < clipCount; c++)
                sources[c + 1] = clips.get(c);
            try {
                assertConsistent(sources, tolerance, geometry);
                for (PathRegion source : sources) {
                    tessellator.fill(source.polylines(), source.rule(), tolerance, null, alone);
                    assertTrue(geometry.area() <= alone.area() + AREA_EPSILON, "area above the one of a source");
                }
            } catch (AssertionError error) {
                StringBuilder description = new StringBuilder();
                for (PathRegion source : sources)
                    description.append(" [").append(source.rule()).append(' ')
                            .append(describe(source.polylines())).append(']');
                throw new AssertionError("Case " + test + ":" + description, error);
            }
        }
    }

    @Test
    void nullClipsAreRefused() {
        Polylines polylines = square(0, 0, 10).polylines();
        FillGeometry out = new FillGeometry();
        assertThrows(IllegalArgumentException.class,
                () -> tessellator.fillClipped(polylines, EFillRule.NON_ZERO, null, 0, null, out));
        assertThrows(IllegalArgumentException.class, () -> tessellator.fillClipped(polylines, EFillRule.NON_ZERO,
                Collections.singletonList(null), 0, null, out));
        assertThrows(IllegalArgumentException.class, () -> new PathRegion(polylines, null));
    }

    // A few subpaths of random points; on a coarse grid of integers, many collinear, shared and repeated points
    private static Polylines randomPolylines(Random random, boolean coarse, float size) {
        Polylines polylines = new Polylines();
        int subpaths = 1 + random.nextInt(3);
        for (int s = 0; s < subpaths; s++) {
            polylines.beginSubpath();
            int points = 3 + random.nextInt(8);
            for (int i = 0; i < points; i++) {
                float x = coarse ? random.nextInt(6) * size / 5 : random.nextFloat() * size;
                float y = coarse ? random.nextInt(6) * size / 5 : random.nextFloat() * size;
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

    // The intersection with two clips (one even-odd): the arrays grown by the first call, the next ones allocate
    // nothing
    @Test
    void clippingAllocatesNothingOnceGrown() {
        Polylines content = polylines(rectangle(0, 0, 10, 10, false), rectangle(3, 3, 4, 4, true));
        List<PathRegion> clips = Arrays.asList(square(5, -2, 10),
                region(EFillRule.EVEN_ODD, rectangle(-1, -1, 9, 9, false), rectangle(1, 1, 2, 2, false)));
        FillGeometry out = new FillGeometry();
        tessellator.fillClipped(content, EFillRule.NON_ZERO, clips, 0.1f, "test", out);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; i++)
                tessellator.fillClipped(content, EFillRule.NON_ZERO, clips, 0.1f, "test", out);
        }, 200);
    }
}
