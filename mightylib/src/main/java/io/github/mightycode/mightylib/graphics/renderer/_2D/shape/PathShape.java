package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.graphics.path.EFillRule;
import io.github.mightycode.mightylib.graphics.path.FillGeometry;
import io.github.mightycode.mightylib.graphics.path.PathBounds;
import io.github.mightycode.mightylib.graphics.path.PathCrop;
import io.github.mightycode.mightylib.graphics.path.PathDetail;
import io.github.mightycode.mightylib.graphics.path.PathFlattener;
import io.github.mightycode.mightylib.graphics.path.PathTessellator;
import io.github.mightycode.mightylib.graphics.path.Polylines;
import io.github.mightycode.mightylib.graphics.path.VectorPath;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.CropRegion;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

/*
 * The geometry of the path of a PathRenderer, without GL: its polylines at a level of detail, mapped onto the frame of
 * the shape (the box of the path stretched onto the size, from the reference point, in world units), and their fill
 * under the rule. Built again only when the level, the size, the reference point, the rule, the path or the region
 * changed. Zoomed deep into the path (CropRegion), it is moved into the frame of the shape and flattened there cropped
 * to the region of the view, widened by the reach of the stroke and a pixel of the level: its curves out of it are
 * chords, so that its cost grows with the view, not with the zoom; built again when the center of the view goes into
 * another cell. A view out of the path builds the whole path at the fallback level.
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

    private final CropRegion region = new CropRegion();
    private final PathCrop crop = new PathCrop();
    // The coordinates of the path moved into the frame of the shape (a cropped build)
    private float[] frameCoordinates = new float[0];
    private byte[] frameCommands = new byte[0];
    private final float[] frameBox = new float[4];

    private boolean changed = true;
    private int builtLevel, drawnLevel;
    private CropRegion.EKind builtKind = CropRegion.EKind.WHOLE;
    private int builtExponent, builtCellX, builtCellY;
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

    /*
     * Chooses what the next build draws at the level: frameToClip goes from the frame of the shape to clip space
     * (projection x view x model); the whole path, the region of the view (CropRegion) or, for a view out of the path,
     * the fallback level
     */
    CropRegion.EKind choose(Matrix4fc frameToClip, int level, float sizeX, float sizeY, float referenceX,
                            float referenceY) {
        float x0 = -referenceX * sizeX, x1 = (1f - referenceX) * sizeX;
        float y0 = -referenceY * sizeY, y1 = (1f - referenceY) * sizeY;
        return region.choose(frameToClip, Math.min(x0, x1), Math.min(y0, y1), Math.max(x0, x1), Math.max(y0, y1),
                level);
    }

    // The last choice
    CropRegion region() {
        return region;
    }

    boolean outdated(int level, float sizeX, float sizeY, float referenceX, float referenceY) {
        if (changed || level != builtLevel || sizeX != builtSizeX || sizeY != builtSizeY
                || referenceX != builtReferenceX || referenceY != builtReferenceY || region.kind() != builtKind)
            return true;
        return builtKind == CropRegion.EKind.REGION && (region.exponent() != builtExponent
                || region.cellX() != builtCellX || region.cellY() != builtCellY);
    }

    // Flattens the path at the level, maps it onto the frame of the shape, fills it; name: for a WARNING
    void build(int level, float sizeX, float sizeY, float referenceX, float referenceY, String name) {
        build(level, sizeX, sizeY, referenceX, referenceY, 0f, name);
    }

    /*
     * As build, for the last choice: cropped to its region widened by reach (how far the stroke goes from the path, in
     * world units) and a pixel of the level, or at its fallback level for a view out of the path
     */
    void build(int level, float sizeX, float sizeY, float referenceX, float referenceY, float reach, String name) {
        CropRegion.EKind kind = region.kind();
        int drawn = kind == CropRegion.EKind.OUTSIDE ? Math.min(level, region.fallback()) : level;
        float tolerance = PathDetail.tolerance(drawn);
        float stretch = stretch(sizeX, sizeY);
        float minX = path.minX(), minY = path.minY();
        float scaleX = sizeX / boxWidth(), scaleY = sizeY / boxHeight();
        float originX = referenceX * sizeX, originY = referenceY * sizeY;
        if (kind == CropRegion.EKind.REGION) {
            // In the frame (an affine map keeps the curves): the chords keep their true lengths there
            int count = path.coordinateCount();
            if (frameCoordinates.length < count)
                frameCoordinates = new float[count];
            if (frameCommands.length < path.commandCount())
                frameCommands = new byte[path.commandCount()];
            for (int i = 0; i < count; i += 2) {
                frameCoordinates[i] = (path.coordinate(i) - minX) * scaleX - originX;
                frameCoordinates[i + 1] = (path.coordinate(i + 1) - minY) * scaleY - originY;
            }
            for (int i = 0; i < path.commandCount(); ++i)
                frameCommands[i] = path.command(i);
            crop.set(region.crop()).widen(reach + Math.scalb(stretch, -drawn));
            flattener.flatten(frameCommands, path.commandCount(), frameCoordinates, tolerance * stretch, crop, lines);
            PathBounds.Of(frameCommands, path.commandCount(), frameCoordinates, frameBox);
        } else {
            Polylines flat = flattener.flatten(path, tolerance);
            lines.clear();
            for (int s = 0; s < flat.subpathCount(); ++s) {
                lines.beginSubpath();
                int start = flat.start(s);
                for (int i = start; i < start + flat.pointCount(s); ++i)
                    lines.addPoint((flat.x(i) - minX) * scaleX - originX, (flat.y(i) - minY) * scaleY - originY,
                            flat.isSmooth(i));
                lines.endSubpath(flat.isClosed(s));
            }
        }
        tessellator.fill(lines, rule, tolerance * stretch, name, fill);

        changed = false;
        builtKind = kind;
        builtExponent = region.exponent();
        builtCellX = region.cellX();
        builtCellY = region.cellY();
        drawnLevel = drawn;
        builtLevel = level;
        builtSizeX = sizeX;
        builtSizeY = sizeY;
        builtReferenceX = referenceX;
        builtReferenceY = referenceY;
        ++builds;
    }

    // True when the last build is cropped to the region of the view
    boolean isCropped() {
        return builtKind == CropRegion.EKind.REGION;
    }

    // The exact box of the curves of the path in the frame of the last cropped build (min x, min y, width, height)
    void frameBox(Vector4f out) {
        out.set(frameBox[0], frameBox[1], frameBox[2] - frameBox[0], frameBox[3] - frameBox[1]);
    }

    // The polylines of the last build, in the frame of the shape
    Polylines lines() {
        return lines;
    }

    // The fill of the last build
    FillGeometry fill() {
        return fill;
    }

    // The level of the geometry built last (the fallback level for a view out of the path)
    int builtLevel() {
        return drawnLevel;
    }

    // How many times the geometry was built
    int builds() {
        return builds;
    }
}
