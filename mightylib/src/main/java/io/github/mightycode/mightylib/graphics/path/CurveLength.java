package io.github.mightycode.mightylib.graphics.path;

/*
 * The true length of a Bézier curve, in double: the integral of the speed |B'(t)| over [0, 1] by an adaptive
 * Gauss-Legendre quadrature (5 points by interval, an interval halved while the two halves differ from it). It does
 * not depend on any tolerance nor crop: a curve replaced by its chord out of a crop keeps this length along its
 * subpath. No allocation; the quadratic curve is measured as its cubic of the same points.
 */
final class CurveLength {
    // Nodes in [-1, 1] and weights of the 5-point Gauss-Legendre rule
    private static final double[] NODES = {
            0.0, -0.5384693101056831, 0.5384693101056831, -0.9061798459386640, 0.9061798459386640};
    private static final double[] WEIGHTS = {
            0.5688888888888889, 0.4786286704993665, 0.4786286704993665, 0.2369268850561891, 0.2369268850561891};
    // Halvings at most: 2^-24 of the curve, far below what a float coordinate holds
    private static final int MAX_DEPTH = 24;
    private static final double RELATIVE_ERROR = 1e-12;

    private CurveLength() {}

    // The length of the quadratic curve P0 P1 P2
    static double Quad(double x0, double y0, double x1, double y1, double x2, double y2) {
        return Cubic(x0, y0, x0 + 2.0 / 3.0 * (x1 - x0), y0 + 2.0 / 3.0 * (y1 - y0),
                x2 + 2.0 / 3.0 * (x1 - x2), y2 + 2.0 / 3.0 * (y1 - y2), x2, y2);
    }

    // The length of the cubic curve P0 P1 P2 P3
    static double Cubic(double x0, double y0, double x1, double y1, double x2, double y2, double x3, double y3) {
        // B'(t) / 3 = a (1 - t)^2 + 2 b (1 - t) t + c t^2
        double ax = x1 - x0, ay = y1 - y0;
        double bx = x2 - x1, by = y2 - y1;
        double cx = x3 - x2, cy = y3 - y2;
        if (ax == 0 && ay == 0 && bx == 0 && by == 0 && cx == 0 && cy == 0)
            return 0;
        double whole = Interval(ax, ay, bx, by, cx, cy, 0, 1);
        return 3 * Adaptive(ax, ay, bx, by, cx, cy, 0, 1, whole, 0);
    }

    // The integral over [t0, t1], halved while the halves differ from the whole
    private static double Adaptive(double ax, double ay, double bx, double by, double cx, double cy, double t0,
                                   double t1, double whole, int depth) {
        double middle = 0.5 * (t0 + t1);
        double left = Interval(ax, ay, bx, by, cx, cy, t0, middle);
        double right = Interval(ax, ay, bx, by, cx, cy, middle, t1);
        double halves = left + right;
        if (depth >= MAX_DEPTH || Math.abs(halves - whole) <= RELATIVE_ERROR * Math.abs(halves))
            return halves;
        return Adaptive(ax, ay, bx, by, cx, cy, t0, middle, left, depth + 1)
                + Adaptive(ax, ay, bx, by, cx, cy, middle, t1, right, depth + 1);
    }

    // The 5-point rule over [t0, t1] of |a (1 - t)^2 + 2 b (1 - t) t + c t^2|
    private static double Interval(double ax, double ay, double bx, double by, double cx, double cy, double t0,
                                   double t1) {
        double half = 0.5 * (t1 - t0), center = 0.5 * (t0 + t1);
        double sum = 0;
        for (int i = 0; i < NODES.length; ++i) {
            double t = center + half * NODES[i], mt = 1 - t;
            double p = mt * mt, q = 2 * mt * t, r = t * t;
            sum += WEIGHTS[i] * Math.hypot(p * ax + q * bx + r * cx, p * ay + q * by + r * cy);
        }
        return sum * half;
    }
}
