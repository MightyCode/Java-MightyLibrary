package io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal;

import io.github.mightycode.mightylib.graphics.path.PathCrop;
import io.github.mightycode.mightylib.graphics.path.PathDetail;
import org.joml.Matrix4fc;

/*
 * What a renderer of a path or of an SVG file draws of it at a level, without GL: the whole level, or a region cropped
 * to the view (PathFlattener with a PathCrop) when the box of the document is more than twice the region on one axis.
 * The view is the clip rectangle [-1, 1]^2 brought into user units of the root (its box: rotations included); a cell
 * is the side of the view rounded up to a power of 2 (at least 64 pixels of the level); the region is the 3 x 3 cells
 * around the cell of the center of the view, made again only when the center goes into another cell. A view out of
 * the box of the document draws the fallback level: the coarsest at which the whole document is at most twice a region.
 */
public final class CropRegion {
    public enum EKind {
        // The whole document at the level
        WHOLE,
        // The region of the cell
        REGION,
        // The fallback level: the view sees nothing of the document
        OUTSIDE
    }

    // Cells of at least 2^6 pixels of the level: no region finer than what the level holds
    private static final int MIN_CELL_PIXELS_EXPONENT = 6;
    // A region is this many cells on a side, the document at least this many regions to be cropped
    private static final int REGION_CELLS = 3;
    private static final float DOCUMENT_REGIONS = 2f;

    private EKind kind = EKind.WHOLE;
    private int exponent, cellX, cellY, fallback;
    private final PathCrop crop = new PathCrop();
    private final PathCrop view = new PathCrop();

    /*
     * Chooses for a level, rootToClip: from the units of the document (user units of the root of an SVG file, the frame
     * of a path) to clip space, the box of the document in those units
     */
    public EKind choose(Matrix4fc rootToClip, float minX, float minY, float maxX, float maxY, int level) {
        kind = EKind.WHOLE;
        // Not a 2D affine transformation (a perspective): the whole level
        if (rootToClip.m03() != 0f || rootToClip.m13() != 0f || rootToClip.m33() != 1f || !(maxX >= minX)
                || !(maxY >= minY))
            return kind;
        float a = rootToClip.m00(), b = rootToClip.m01(), c = rootToClip.m10(), d = rootToClip.m11();
        float tx = rootToClip.m30(), ty = rootToClip.m31();
        float determinant = a * d - b * c;
        if (determinant == 0f || !Float.isFinite(determinant))
            return kind;
        float viewMinX = Float.POSITIVE_INFINITY, viewMinY = Float.POSITIVE_INFINITY;
        float viewMaxX = Float.NEGATIVE_INFINITY, viewMaxY = Float.NEGATIVE_INFINITY;
        for (int corner = 0; corner < 4; ++corner) {
            float px = ((corner & 1) == 0 ? -1f : 1f) - tx, py = ((corner & 2) == 0 ? -1f : 1f) - ty;
            float x = (d * px - c * py) / determinant, y = (-b * px + a * py) / determinant;
            viewMinX = Math.min(viewMinX, x);
            viewMinY = Math.min(viewMinY, y);
            viewMaxX = Math.max(viewMaxX, x);
            viewMaxY = Math.max(viewMaxY, y);
        }
        view.set(viewMinX, viewMinY, viewMaxX, viewMaxY);
        float side = Math.max(viewMaxX - viewMinX, viewMaxY - viewMinY);
        if (!(side > 0f) || !Float.isFinite(side))
            return kind;

        int cellExponent = Math.max(CeilExponent(side), MIN_CELL_PIXELS_EXPONENT - level);
        double cell = Math.scalb(1.0, cellExponent);
        double region = REGION_CELLS * cell;
        double documentSide = Math.max((double) maxX - minX, (double) maxY - minY);
        if (documentSide <= DOCUMENT_REGIONS * region)
            return kind;
        // The coarsest level at which the document is at most twice a region (its pixels as many as the region's)
        int below = (int) Math.ceil(Math.log(documentSide / (DOCUMENT_REGIONS * region)) / Math.log(2.0));
        fallback = Math.max(PathDetail.MIN_LEVEL, level - Math.max(below, 0));
        if (viewMaxX < minX || viewMinX > maxX || viewMaxY < minY || viewMinY > maxY) {
            kind = EKind.OUTSIDE;
            return kind;
        }
        double centerX = 0.5 * ((double) viewMinX + viewMaxX), centerY = 0.5 * ((double) viewMinY + viewMaxY);
        exponent = cellExponent;
        cellX = Cell(centerX / cell);
        cellY = Cell(centerY / cell);
        crop.set((float) ((cellX - 1.0) * cell), (float) ((cellY - 1.0) * cell), (float) ((cellX + 2.0) * cell),
                (float) ((cellY + 2.0) * cell));
        kind = EKind.REGION;
        return kind;
    }

    // The smallest e such that 2^e is at least the side (above 0)
    public static int CeilExponent(float side) {
        int e = Math.getExponent(side);
        return side == Math.scalb(1f, e) ? e : e + 1;
    }

    private static int Cell(double position) {
        double floor = Math.floor(position);
        return (int) Math.max(Integer.MIN_VALUE + 2, Math.min(Integer.MAX_VALUE - 2, floor));
    }

    public EKind kind() {
        return kind;
    }

    // The exponent of the cells and the cell of the center of the view (REGION)
    public int exponent() {
        return exponent;
    }

    public int cellX() {
        return cellX;
    }

    public int cellY() {
        return cellY;
    }

    // The region in user units of the root (REGION); changed by the next choice
    public PathCrop crop() {
        return crop;
    }

    // The box of the view in user units of the root (REGION, OUTSIDE); changed by the next choice
    public PathCrop view() {
        return view;
    }

    // The level drawn while the region builds, or for a view out of the document (REGION, OUTSIDE)
    public int fallback() {
        return fallback;
    }
}
