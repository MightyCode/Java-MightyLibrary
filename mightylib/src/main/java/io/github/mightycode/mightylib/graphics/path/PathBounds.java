package io.github.mightycode.mightylib.graphics.path;

import org.joml.Matrix3x2fc;

/**
 * The exact box of the curves of a path (their extremes, not their control points), whatever the tolerance or crop
 * it is flattened at: the box a flattened path tends to, the same for a path cropped to a view and for the whole one.
 */
public final class PathBounds {
    private PathBounds() {}

    /**
     * Writes the box of the curves of the path at {@code out[0..3]} (min x, min y, max x, max y); an empty path gives
     * +infinity for the minimums and -infinity for the maximums.
     */
    public static void Of(VectorPath path, float[] out) {
        Of(path.commandArray(), path.commandCount(), path.coordinateArray(), out);
    }

    /**
     * Same as {@link #Of(VectorPath, float[])} for the path moved by the matrix: the box of the moved curves, not the
     * larger one of their box moved (a turned circle keeps its size).
     */
    public static void Of(VectorPath path, Matrix3x2fc matrix, float[] out) {
        float[] moved = path.coordinates();
        for (int i = 0; i < moved.length; i += 2) {
            float x = moved[i], y = moved[i + 1];
            moved[i] = matrix.m00() * x + matrix.m10() * y + matrix.m20();
            moved[i + 1] = matrix.m01() * x + matrix.m11() * y + matrix.m21();
        }
        Of(path.commandArray(), path.commandCount(), moved, out);
    }

    /**
     * Writes the box of the curves of the first {@code commandCount} commands of a path given as its arrays (as
     * {@link PathFlattener} reads them) at {@code out[0..3]}.
     */
    public static void Of(byte[] commands, int commandCount, float[] coordinates, float[] out) {
        out[0] = out[1] = Float.POSITIVE_INFINITY;
        out[2] = out[3] = Float.NEGATIVE_INFINITY;
        int c = 0;
        float x = 0, y = 0;
        for (int i = 0; i < commandCount; i++) {
            byte command = commands[i];
            switch (command) {
                case VectorPath.MOVE_TO:
                case VectorPath.LINE_TO:
                    x = coordinates[c];
                    y = coordinates[c + 1];
                    Add(out, x, y);
                    break;
                case VectorPath.QUAD_TO: {
                    float x1 = coordinates[c], y1 = coordinates[c + 1];
                    float x2 = coordinates[c + 2], y2 = coordinates[c + 3];
                    Add(out, x2, y2);
                    QuadExtreme(out, 0, x, x1, x2);
                    QuadExtreme(out, 1, y, y1, y2);
                    x = x2;
                    y = y2;
                    break;
                }
                case VectorPath.CUBIC_TO: {
                    float x1 = coordinates[c], y1 = coordinates[c + 1];
                    float x2 = coordinates[c + 2], y2 = coordinates[c + 3];
                    float x3 = coordinates[c + 4], y3 = coordinates[c + 5];
                    Add(out, x3, y3);
                    CubicExtremes(out, 0, x, x1, x2, x3);
                    CubicExtremes(out, 1, y, y1, y2, y3);
                    x = x3;
                    y = y3;
                    break;
                }
                default:
                    // A close: back to the start of the subpath, already in the box
                    break;
            }
            c += VectorPath.coordinatesOf(command);
        }
    }

    private static void Add(float[] out, float x, float y) {
        out[0] = Math.min(out[0], x);
        out[1] = Math.min(out[1], y);
        out[2] = Math.max(out[2], x);
        out[3] = Math.max(out[3], y);
    }

    private static void AddAxis(float[] out, int axis, double value) {
        float v = (float) value;
        out[axis] = Math.min(out[axis], v);
        out[axis + 2] = Math.max(out[axis + 2], v);
    }

    // The extreme of a quadratic curve on one axis (axis 0: x, 1: y), where its derivative is 0 inside (0, 1)
    private static void QuadExtreme(float[] out, int axis, double p0, double p1, double p2) {
        double denominator = p0 - 2 * p1 + p2;
        if (denominator == 0)
            return;
        double t = (p0 - p1) / denominator;
        if (t > 0 && t < 1) {
            double mt = 1 - t;
            AddAxis(out, axis, mt * mt * p0 + 2 * mt * t * p1 + t * t * p2);
        }
    }

    // The extremes of a cubic curve on one axis: the roots inside (0, 1) of its derivative a t^2 + b t + c
    private static void CubicExtremes(float[] out, int axis, double p0, double p1, double p2, double p3) {
        double a = -p0 + 3 * p1 - 3 * p2 + p3;
        double b = 2 * (p0 - 2 * p1 + p2);
        double c = p1 - p0;
        if (Math.abs(a) < 1e-12 * (Math.abs(b) + Math.abs(c) + 1e-300)) {
            if (b != 0)
                CubicAt(out, axis, p0, p1, p2, p3, -c / b);
            return;
        }
        double discriminant = b * b - 4 * a * c;
        if (discriminant < 0)
            return;
        double root = Math.sqrt(discriminant);
        // The stable form of the two roots
        double q = -0.5 * (b + Math.copySign(root, b));
        CubicAt(out, axis, p0, p1, p2, p3, q / a);
        if (q != 0)
            CubicAt(out, axis, p0, p1, p2, p3, c / q);
    }

    private static void CubicAt(float[] out, int axis, double p0, double p1, double p2, double p3, double t) {
        if (!(t > 0 && t < 1))
            return;
        double mt = 1 - t;
        AddAxis(out, axis, mt * mt * mt * p0 + 3 * mt * mt * t * p1 + 3 * mt * t * t * p2 + t * t * t * p3);
    }
}
