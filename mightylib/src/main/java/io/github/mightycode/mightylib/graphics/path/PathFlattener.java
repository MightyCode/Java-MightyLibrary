package io.github.mightycode.mightylib.graphics.path;

/**
 * Flattens a {@link VectorPath} into {@link Polylines}: each curve becomes segments of equal parameter steps, their
 * number given by Wang's formula so that no point of the curve is farther than the tolerance from its polyline. The
 * count is known before any point is computed, without recursion. The points inside a curve are marked smooth.
 * <p>
 * Reusable and allocation-free once its output has grown to the size of the paths; not thread-safe: one per thread
 * or per renderer. {@link PathDetail} gives the tolerance for a scale on screen.
 */
public final class PathFlattener {
    /** Most segments of one curve, whatever the tolerance. */
    public static final int MAX_CURVE_SEGMENTS = 4096;

    private final Polylines output = new Polylines();

    /**
     * Flattens the path into the polylines of this flattener, valid until its next call.
     *
     * @param tolerance greatest distance between a curve and its polyline, in the units of the path, above 0
     */
    public Polylines flatten(VectorPath path, float tolerance) {
        flatten(path, tolerance, output);
        return output;
    }

    /**
     * Flattens the path into {@code out}, cleared first.
     *
     * @param tolerance greatest distance between a curve and its polyline, in the units of the path, above 0
     */
    public void flatten(VectorPath path, float tolerance, Polylines out) {
        flatten(path.commandArray(), path.commandCount(), path.coordinateArray(), tolerance, out);
    }

    /**
     * Flattens the commands of a builder so far into {@code out}, cleared first, as the path it would build, without
     * building it: nothing allocated once {@code out} has grown.
     *
     * @param tolerance greatest distance between a curve and its polyline, in the units of the path, above 0
     */
    public void flatten(VectorPath.Builder path, float tolerance, Polylines out) {
        flatten(path.commandArray(), path.builtCommandCount(), path.coordinateArray(), tolerance, out);
    }

    /**
     * Flattens the first {@code commandCount} commands of a path given as its arrays ({@link VectorPath#MOVE_TO}...
     * and their coordinates in order, absolute, the first command a move) into {@code out}, cleared first.
     *
     * @param tolerance greatest distance between a curve and its polyline, in the units of the path, above 0
     */
    public void flatten(byte[] commands, int commandCount, float[] coordinates, float tolerance, Polylines out) {
        if (!(tolerance > 0) || Float.isInfinite(tolerance))
            throw new IllegalArgumentException("The tolerance must be above 0 and finite: " + tolerance);
        out.clear();
        int c = 0;
        float x = 0, y = 0;
        for (int i = 0; i < commandCount; i++) {
            byte command = commands[i];
            switch (command) {
                case VectorPath.MOVE_TO:
                    if (out.isSubpathOpen())
                        out.endSubpath(false);
                    x = coordinates[c];
                    y = coordinates[c + 1];
                    out.beginSubpath();
                    out.addPoint(x, y, false);
                    break;
                case VectorPath.LINE_TO:
                    x = coordinates[c];
                    y = coordinates[c + 1];
                    out.addPoint(x, y, false);
                    break;
                case VectorPath.QUAD_TO: {
                    float x1 = coordinates[c], y1 = coordinates[c + 1];
                    float x2 = coordinates[c + 2], y2 = coordinates[c + 3];
                    quad(out, x, y, x1, y1, x2, y2, quadSegments(x, y, x1, y1, x2, y2, tolerance));
                    x = x2;
                    y = y2;
                    break;
                }
                case VectorPath.CUBIC_TO: {
                    float x1 = coordinates[c], y1 = coordinates[c + 1];
                    float x2 = coordinates[c + 2], y2 = coordinates[c + 3];
                    float x3 = coordinates[c + 4], y3 = coordinates[c + 5];
                    cubic(out, x, y, x1, y1, x2, y2, x3, y3, cubicSegments(x, y, x1, y1, x2, y2, x3, y3, tolerance));
                    x = x3;
                    y = y3;
                    break;
                }
                default:
                    out.endSubpath(true);
                    break;
            }
            c += VectorPath.coordinatesOf(command);
        }
        if (out.isSubpathOpen())
            out.endSubpath(false);
    }

    /**
     * Segments of a quadratic curve for the tolerance (Wang's formula): sqrt(|P0 - 2 P1 + P2| / (4 tolerance)),
     * rounded up, between 1 and {@link #MAX_CURVE_SEGMENTS}.
     */
    public static int quadSegments(float x0, float y0, float x1, float y1, float x2, float y2, float tolerance) {
        double ddx = (double) x0 - 2.0 * x1 + x2;
        double ddy = (double) y0 - 2.0 * y1 + y2;
        return segments(0.25 * Math.sqrt(ddx * ddx + ddy * ddy) / tolerance);
    }

    /**
     * Segments of a cubic curve for the tolerance (Wang's formula): sqrt(3/4 max(|P0 - 2 P1 + P2|, |P1 - 2 P2 + P3|)
     * / tolerance), rounded up, between 1 and {@link #MAX_CURVE_SEGMENTS}.
     */
    public static int cubicSegments(float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3,
                                    float tolerance) {
        double ax = (double) x0 - 2.0 * x1 + x2;
        double ay = (double) y0 - 2.0 * y1 + y2;
        double bx = (double) x1 - 2.0 * x2 + x3;
        double by = (double) y1 - 2.0 * y2 + y3;
        double second = Math.sqrt(Math.max(ax * ax + ay * ay, bx * bx + by * by));
        return segments(0.75 * second / tolerance);
    }

    private static int segments(double squared) {
        double count = Math.ceil(Math.sqrt(squared));
        if (!(count >= 1))
            return 1;
        return count >= MAX_CURVE_SEGMENTS ? MAX_CURVE_SEGMENTS : (int) count;
    }

    private static void quad(Polylines out, double x0, double y0, double x1, double y1, double x2, double y2,
                             int segments) {
        for (int i = 1; i < segments; i++) {
            double t = (double) i / segments;
            double mt = 1 - t;
            double a = mt * mt, b = 2 * mt * t, d = t * t;
            out.addPoint((float) (a * x0 + b * x1 + d * x2), (float) (a * y0 + b * y1 + d * y2), true);
        }
        out.addPoint((float) x2, (float) y2, false);
    }

    private static void cubic(Polylines out, double x0, double y0, double x1, double y1, double x2, double y2,
                              double x3, double y3, int segments) {
        for (int i = 1; i < segments; i++) {
            double t = (double) i / segments;
            double mt = 1 - t;
            double a = mt * mt * mt, b = 3 * mt * mt * t, d = 3 * mt * t * t, e = t * t * t;
            out.addPoint((float) (a * x0 + b * x1 + d * x2 + e * x3), (float) (a * y0 + b * y1 + d * y2 + e * y3),
                    true);
        }
        out.addPoint((float) x3, (float) y3, false);
    }
}
