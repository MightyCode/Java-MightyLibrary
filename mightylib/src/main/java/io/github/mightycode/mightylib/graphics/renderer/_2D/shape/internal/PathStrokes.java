package io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal;

import io.github.mightycode.mightylib.graphics.path.EFillRule;
import io.github.mightycode.mightylib.graphics.path.FillGeometry;
import io.github.mightycode.mightylib.graphics.path.PathDasher;
import io.github.mightycode.mightylib.graphics.path.PathRegion;
import io.github.mightycode.mightylib.graphics.path.PathTessellator;
import io.github.mightycode.mightylib.graphics.path.Polylines;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeCap;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeJoin;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.StrokeGeometry;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.Stroker;

import java.util.List;

/*
 * The strokes shared by the geometric shapes (PathRenderer, GeometricShape2DRenderer) and the geometry of the SVG
 * files: the fringe of anti-aliasing of a fill (a band outside its outline, Stroker.fringe), the stroke of polylines,
 * cut into dashes on the CPU, and the same stroke turned into a fill. Same calls in the same order for both: the same
 * vertices. Without GL; not thread-safe (one per thread), reusable without allocation once its arrays have grown.
 */
public final class PathStrokes {
    // Miter limit of the fringe of a fill: it follows the sharp corners
    public static final float FRINGE_MITER_LIMIT = 20f;

    private final PathDasher dasher = new PathDasher();
    private final Polylines dashed = new Polylines();
    private final StrokeOutline outline = new StrokeOutline();

    /*
     * Adds to into the fringe of the fill along its outline (the edges of the filled area, the area on their left):
     * two vertices per point (Stroker.fringe), its outer side -1 as KeepOuterSide with the side -1 keeps it.
     */
    public static void FillOutline(FillGeometry fill, StrokeGeometry.Builder into) {
        Stroker.fringe(fill.outline(), FRINGE_MITER_LIMIT, into);
    }

    /*
     * The fringe of a fill from the stroke of its closed outline (or from FillOutline), on the packed attributes of
     * count vertices from first: the vertices on the inner side (and the centers) are kept on the edge, the outer ones
     * extruded by the fringe; outerSide: the side (1 or -1) of the outside.
     */
    public static void KeepOuterSide(float[] extrusions, float[] coverages, int first, int count, float outerSide) {
        for (int i = first; i < first + count; ++i) {
            if (coverages[i * 4] * outerSide <= 0f) {
                extrusions[i * 4] = extrusions[i * 4 + 1] = extrusions[i * 4 + 2] = extrusions[i * 4 + 3] = 0f;
                coverages[i * 4] = 0f;
            } else {
                coverages[i * 4] = 1f;
            }
        }
    }

    /*
     * Adds to into the stroke of the polylines, cut into dashes when dashes is not null (lengths in the units of the
     * polylines, offset into the pattern): each dash then has the start cap at both ends. name: what a WARNING of
     * too many dashes names.
     */
    public void stroke(Polylines lines, float[] dashes, float offset, EStrokeJoin join, EStrokeCap startCap,
                       EStrokeCap endCap, float miterLimit, String name, StrokeGeometry.Builder into) {
        Polylines stroked = lines;
        EStrokeCap dashEndCap = endCap;
        if (dashes != null) {
            dasher.dash(lines, dashes, offset, name, dashed);
            stroked = dashed;
            dashEndCap = startCap;
        }
        Stroker.stroke(stroked, join, startCap, dashEndCap, miterLimit, into);
    }

    /*
     * The same stroke at the half width turned into a fill into out (cleared first), inside every clip (an empty list
     * for none), at the flattening tolerance of the lines (StrokeOutline): covered once where it overlaps itself.
     */
    public void fillStroke(Polylines lines, float[] dashes, float offset, EStrokeJoin join, EStrokeCap startCap,
                           EStrokeCap endCap, float miterLimit, float halfWidth, List<PathRegion> clips,
                           float tolerance, String name, PathTessellator tessellator, FillGeometry out) {
        tessellator.fillClipped(outlineStroke(lines, dashes, offset, join, startCap, endCap, miterLimit, halfWidth,
                0f, name), EFillRule.NON_ZERO, clips, tolerance, name, out);
    }

    // The lines cut into dashes (lengths in their units, offset into the pattern), or the lines themselves without
    // dashes; valid until the next call
    public Polylines dashed(Polylines lines, float[] dashes, float offset, String name) {
        if (dashes == null)
            return lines;
        dasher.dash(lines, dashes, offset, name, dashed);
        return dashed;
    }

    /*
     * The outline of the same stroke (StrokeOutline.outline), to fill under NON_ZERO, alone or with other outlines
     * turning the same way (StrokeOutline.AddPolygon), its flat ends flatInset in; valid until the next call.
     */
    public Polylines outlineStroke(Polylines lines, float[] dashes, float offset, EStrokeJoin join,
                                   EStrokeCap startCap, EStrokeCap endCap, float miterLimit, float halfWidth,
                                   float flatInset, String name) {
        Polylines stroked = lines;
        EStrokeCap dashEndCap = endCap;
        if (dashes != null) {
            dasher.dash(lines, dashes, offset, name, dashed);
            stroked = dashed;
            dashEndCap = startCap;
        }
        return outline.outline(stroked, join, startCap, dashEndCap, miterLimit, halfWidth, flatInset);
    }
}
