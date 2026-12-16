package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.graphics.path.EFillRule;
import io.github.mightycode.mightylib.graphics.path.FillGeometry;
import io.github.mightycode.mightylib.graphics.path.PathTessellator;
import io.github.mightycode.mightylib.graphics.path.Polylines;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The fringe of a fill (Stroker.fringe): two vertices per point, the band outside the outline at the width of the
// fringe (its area against the offset polygon), a bevel past the miter limit, short edges on a concave corner
class StrokerFringeTest {
    private static final double AREA_EPSILON = 1e-3;

    private static Polylines ring(float... coordinates) {
        Polylines ring = new Polylines();
        ring.beginSubpath();
        for (int i = 0; i < coordinates.length; i += 2)
            ring.addPoint(coordinates[i], coordinates[i + 1], false);
        ring.endSubpath(true);
        return ring;
    }

    private static StrokeGeometry fringe(Polylines outline, float miterLimit) {
        StrokeGeometry.Builder builder = new StrokeGeometry.Builder();
        Stroker.fringe(outline, miterLimit, builder);
        return builder.build();
    }

    // The area covered by the triangles placed for this fringe (their union: overlaps counted once)
    private static double coveredArea(StrokeGeometry geometry, float fringe) {
        Polylines pieces = new Polylines();
        int[] indices = geometry.indices();
        for (int i = 0; i < indices.length; i += 3) {
            Vector2f a = geometry.position(indices[i], 0f, fringe);
            Vector2f b = geometry.position(indices[i + 1], 0f, fringe);
            Vector2f c = geometry.position(indices[i + 2], 0f, fringe);
            double area = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x);
            if (Math.abs(area) < 1e-9)
                continue;
            pieces.beginSubpath();
            pieces.addPoint(a.x, a.y, false);
            pieces.addPoint(area > 0 ? b.x : c.x, area > 0 ? b.y : c.y, false);
            pieces.addPoint(area > 0 ? c.x : b.x, area > 0 ? c.y : b.y, false);
            pieces.endSubpath(true);
        }
        FillGeometry union = new PathTessellator().fill(pieces, EFillRule.NON_ZERO);
        return union.area();
    }

    @Test
    void aSquareHasTwoVerticesPerCornerAndItsMiteredBand() {
        // Counter-clockwise with y up: the filled area on the left, the band outside
        StrokeGeometry geometry = fringe(ring(0, 0, 10, 0, 10, 10, 0, 10), 20f);
        assertEquals(8, geometry.vertexCount());
        assertEquals(8 * 3, geometry.indexCount());
        assertEquals(12 * 12 - 10 * 10, coveredArea(geometry, 1f), AREA_EPSILON);
        // The vertices on the edge have the side 0 and stay there, the outer ones the side -1
        float[] sides = geometry.sides();
        for (int i = 0; i < geometry.vertexCount(); ++i) {
            Vector2f placed = geometry.position(i, 0f, 1f);
            boolean outside = placed.x < 0 || placed.x > 10 || placed.y < 0 || placed.y > 10;
            assertEquals(outside ? -1f : 0f, sides[i], "vertex " + i + " at " + placed);
        }
        // A hole (clockwise): its band goes into the hole
        assertEquals(10 * 10 - 8 * 8, coveredArea(fringe(ring(0, 0, 0, 10, 10, 10, 10, 0), 20f), 1f),
                AREA_EPSILON);
    }

    @Test
    void aSharpCornerPastTheMiterLimitIsBeveled() {
        // A thin triangle: its tip turns by almost a half turn
        Polylines thin = ring(0, 0, 100, 2, 0, 4);
        StrokeGeometry mitered = fringe(thin, 1000f);
        StrokeGeometry beveled = fringe(thin, 4f);
        assertEquals(6, mitered.vertexCount());
        // One more vertex at the tip, and its triangle
        assertEquals(7, beveled.vertexCount());
        assertEquals(mitered.indexCount() + 3, beveled.indexCount());
        assertTrue(coveredArea(beveled, 1f) < coveredArea(mitered, 1f) - 10);
    }

    @Test
    void aConcaveCornerOfShortEdges() {
        // An L whose inner corner has edges of 0.5 against a fringe of 1: past the meeting point, each edge keeps
        // its own corner; the band is still the offset of the L, without gaps or flips
        Polylines l = ring(0, 0, 4, 0, 4, 1, 1, 1, 1, 1.5f, 0.5f, 1.5f, 0.5f, 4, 0, 4);
        StrokeGeometry geometry = fringe(l, 20f);
        // A vertex on the edge per point, one outer vertex per convex corner (6), two per concave one (2)
        assertEquals(8 + 6 + 2 * 2, geometry.vertexCount());
        double band = coveredArea(geometry, 1f);
        assertTrue(band > 4 * 2 + 4 * 2 && band < 6 * 6 - 1, String.valueOf(band));
        // A small fringe: the meeting points are within the edges, the band is the offset by d less the L: the
        // perimeter times d, plus d squared at each convex corner, less at each concave one
        assertEquals(perimeterOfL() * 0.1 + 0.01 * (6 - 2), coveredArea(geometry, 0.1f), 1e-3);
    }

    // The perimeter of the L of aConcaveCornerOfShortEdges
    private static double perimeterOfL() {
        return 4 + 1 + 3 + 0.5 + 0.5 + 2.5 + 0.5 + 4;
    }
}
