package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.graphics.path.EFillRule;
import io.github.mightycode.mightylib.graphics.path.FillGeometry;
import io.github.mightycode.mightylib.graphics.path.PathDetail;
import io.github.mightycode.mightylib.graphics.path.PathFlattener;
import io.github.mightycode.mightylib.graphics.path.PathTessellator;
import io.github.mightycode.mightylib.graphics.path.Polylines;
import io.github.mightycode.mightylib.graphics.path.VectorPath;

/*
 * The geometry of the path of a PathRenderer, without GL: its polylines at a level of detail, mapped onto the frame of
 * the shape (the box of the path stretched onto the size, from the reference point, in world units), and their fill
 * under the rule. Built again only when the level, the size, the reference point, the rule or the path changed.
 */
final class PathShape {
    // Smallest side of the box of a path, so that a flat path still maps onto the size
    private static final float MIN_SIDE = 1e-6f;

    private VectorPath path = VectorPath.EMPTY;
    private EFillRule rule = EFillRule.NON_ZERO;
    private final PathFlattener flattener = new PathFlattener();
    private final PathTessellator tessellator = new PathTessellator();
    private final Polylines lines = new Polylines();
    private final FillGeometry fill = new FillGeometry();

    private boolean changed = true;
    private int builtLevel;
    private float builtSizeX, builtSizeY, builtReferenceX, builtReferenceY;
    private int builds;

    void setPath(VectorPath path) {
        if (path == null)
            throw new IllegalArgumentException("The path can't be null");
        this.path = path;
        changed = true;
    }

    VectorPath path() {
        return path;
    }

    void setRule(EFillRule rule) {
        if (rule == null)
            throw new IllegalArgumentException("The fill rule can't be null");
        this.rule = rule;
        changed = true;
    }

    EFillRule rule() {
        return rule;
    }

    float boxWidth() {
        return Math.max(path.maxX() - path.minX(), MIN_SIDE);
    }

    float boxHeight() {
        return Math.max(path.maxY() - path.minY(), MIN_SIDE);
    }

    // World units per unit of the path: the box stretched onto the size, along the axis stretched the most
    float stretch(float sizeX, float sizeY) {
        return Math.max(Math.abs(sizeX) / boxWidth(), Math.abs(sizeY) / boxHeight());
    }

    /*
     * The level of detail when a pixel covers this many world units, at most the finest level a float holds at the
     * extent of the path, in its units and in the frame of the shape (beyond it, that level drawn larger)
     */
    int level(float worldPerPixel, float sizeX, float sizeY, float referenceX, float referenceY) {
        float stretch = stretch(sizeX, sizeY);
        int level = PathDetail.level(stretch / worldPerPixel);
        float pathExtent = Math.max(Math.max(Math.abs(path.minX()), Math.abs(path.maxX())),
                Math.max(Math.abs(path.minY()), Math.abs(path.maxY())));
        // The frame of the shape spans [-reference, 1 - reference] x size on each axis, in path units / stretch
        float frameExtent = Math.max(
                Math.max(Math.abs(referenceX), Math.abs(1f - referenceX)) * Math.abs(sizeX),
                Math.max(Math.abs(referenceY), Math.abs(1f - referenceY)) * Math.abs(sizeY)) / stretch;
        float extent = Float.isFinite(frameExtent) ? Math.max(pathExtent, frameExtent) : pathExtent;
        return Math.min(level, PathDetail.maxLevel(extent));
    }

    boolean outdated(int level, float sizeX, float sizeY, float referenceX, float referenceY) {
        return changed || level != builtLevel || sizeX != builtSizeX || sizeY != builtSizeY
                || referenceX != builtReferenceX || referenceY != builtReferenceY;
    }

    // Flattens the path at the level, maps it onto the frame of the shape, fills it; name: for a WARNING
    void build(int level, float sizeX, float sizeY, float referenceX, float referenceY, String name) {
        float tolerance = PathDetail.tolerance(level);
        Polylines flat = flattener.flatten(path, tolerance);
        float minX = path.minX(), minY = path.minY();
        float scaleX = sizeX / boxWidth(), scaleY = sizeY / boxHeight();
        float originX = referenceX * sizeX, originY = referenceY * sizeY;
        lines.clear();
        for (int s = 0; s < flat.subpathCount(); ++s) {
            lines.beginSubpath();
            int start = flat.start(s);
            for (int i = start; i < start + flat.pointCount(s); ++i)
                lines.addPoint((flat.x(i) - minX) * scaleX - originX, (flat.y(i) - minY) * scaleY - originY,
                        flat.isSmooth(i));
            lines.endSubpath(flat.isClosed(s));
        }
        tessellator.fill(lines, rule, tolerance * stretch(sizeX, sizeY), name, fill);

        changed = false;
        builtLevel = level;
        builtSizeX = sizeX;
        builtSizeY = sizeY;
        builtReferenceX = referenceX;
        builtReferenceY = referenceY;
        ++builds;
    }

    // The polylines of the last build, in the frame of the shape
    Polylines lines() {
        return lines;
    }

    // The fill of the last build
    FillGeometry fill() {
        return fill;
    }

    int builtLevel() {
        return builtLevel;
    }

    // How many times the geometry was built
    int builds() {
        return builds;
    }
}
