package io.github.mightycode.mightylib.graphics.path;

import org.joml.Vector2f;

/**
 * Lengths of a path and the point at a distance along it, for a line drawn progressively or an object moving along
 * the path. The path is flattened once, at a fine tolerance relative to its size (10^-4 of the diagonal of its box),
 * whatever the level of detail it is drawn at. Distances run along every subpath in order, closing segments
 * included; a move between two subpaths adds nothing. Immutable once made: readable from any thread.
 */
public final class PathMeasure {
    private final Polylines polylines = new Polylines();
    // Distance from the start of the path to the start of each subpath, and one more entry: the total length
    private final double[] subpathStarts;

    public PathMeasure(VectorPath path) {
        float width = path.maxX() - path.minX();
        float height = path.maxY() - path.minY();
        float diagonal = (float) Math.hypot(width, height);
        float tolerance = Math.max(diagonal * 1e-4f, 1e-6f);
        if (Float.isInfinite(tolerance))
            tolerance = Float.MAX_VALUE;
        new PathFlattener().flatten(path, tolerance, polylines);
        subpathStarts = new double[polylines.subpathCount() + 1];
        for (int s = 0; s < polylines.subpathCount(); s++)
            subpathStarts[s + 1] = subpathStarts[s] + polylines.length(s);
    }

    /** Number of subpaths with at least one point. */
    public int subpathCount() {
        return polylines.subpathCount();
    }

    /** Length of the subpath, its closing segment included. */
    public float length(int subpath) {
        return polylines.length(subpath);
    }

    /** Length of the whole path. */
    public float length() {
        return (float) subpathStarts[subpathStarts.length - 1];
    }

    /**
     * The point at a distance along the path, clamped to [0, {@link #length()}]; (0, 0) for an empty path.
     *
     * @return {@code out}
     */
    public Vector2f point(float distance, Vector2f out) {
        locate(distance, out, null);
        return out;
    }

    /**
     * The direction of the path at a distance along it, a unit vector (that of the segment the distance falls on, of
     * the next one at a vertex); (1, 0) for an empty path or a subpath of a single point.
     *
     * @return {@code out}
     */
    public Vector2f tangent(float distance, Vector2f out) {
        locate(distance, null, out);
        return out;
    }

    private void locate(float distance, Vector2f point, Vector2f tangent) {
        int subpaths = polylines.subpathCount();
        if (subpaths == 0) {
            set(point, 0, 0);
            set(tangent, 1, 0);
            return;
        }
        double total = subpathStarts[subpaths];
        double d = Double.isNaN(distance) ? 0 : Math.max(0, Math.min(total, distance));

        // First subpath that ends at or after the distance (between two subpaths: the end of the first one)
        int subpath = 0;
        while (subpath + 1 < subpaths && d > subpathStarts[subpath + 1])
            subpath++;
        double along = d - subpathStarts[subpath];

        int first = polylines.start(subpath);
        int count = polylines.pointCount(subpath);
        boolean closed = polylines.isClosed(subpath);
        int segments = closed ? count : count - 1;
        if (segments <= 0) {
            set(point, polylines.x(first), polylines.y(first));
            set(tangent, 1, 0);
            return;
        }

        // Segment whose start is the last at or before the distance (binary search on the distances of the points)
        int low = 0, high = segments - 1;
        while (low < high) {
            int middle = (low + high + 1) >>> 1;
            if (polylines.distance(first + middle) <= along)
                low = middle;
            else
                high = middle - 1;
        }
        int a = first + low;
        int b = low + 1 < count ? a + 1 : first;
        double start = polylines.distance(a);
        double end = low + 1 < count ? polylines.distance(b) : polylines.length(subpath);
        double dx = polylines.x(b) - polylines.x(a);
        double dy = polylines.y(b) - polylines.y(a);
        double t = end > start ? Math.max(0, Math.min(1, (along - start) / (end - start))) : 0;
        set(point, (float) (polylines.x(a) + dx * t), (float) (polylines.y(a) + dy * t));
        double norm = Math.hypot(dx, dy);
        if (norm > 0)
            set(tangent, (float) (dx / norm), (float) (dy / norm));
        else
            set(tangent, 1, 0);
    }

    private static void set(Vector2f out, float x, float y) {
        if (out != null)
            out.set(x, y);
    }
}
