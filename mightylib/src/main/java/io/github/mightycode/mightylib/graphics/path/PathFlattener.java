package io.github.mightycode.mightylib.graphics.path;

import java.util.Arrays;

/**
 * Flattens a {@link VectorPath} into {@link Polylines}: each curve becomes segments of equal parameter steps, their
 * number given by Wang's formula so that no point of the curve is farther than the tolerance from its polyline. The
 * count is known before any point is computed, without recursion. The points inside a curve are marked smooth. A
 * subpath drawn without any length ({@code M10 10 z} in SVG) is a dot turned to the right
 * ({@link Polylines#isDot(int)}); a move alone is a point that no stroke draws.
 * <p>
 * <b>Crop to view</b>: flattened with a crop rectangle (in the units of the path), a curve whose control points are
 * all out of it on one side is replaced by its chord, which stays in their convex hull out of the rectangle, so that
 * the fill inside the rectangle is the same; its distance along the subpath is its true length (computed in
 * {@code double}, whatever the rectangle), as at the end of each piece of a curve seen, so that the dashes and the
 * trims inside it do not move when it does. A
 * curve that reaches the rectangle is halved, its halves out of the rectangle replaced by their chords, while it
 * would need more than {@link #MAX_CURVE_SEGMENTS} segments, or while its control points span more than
 * {@link #CROP_SPAN} times the rectangle on one axis with more than {@link #MIN_SPLIT_SEGMENTS} segments (at most
 * {@link #MAX_CROP_SPLITS} halvings by curve): a curve across a deep zoom stays smooth where it is seen, and what is
 * flattened grows with the rectangle, not with the curve. A stroke
 * needs the rectangle widened by its reach (half its width, times the miter limit for miter joins).
 * <p>
 * Reusable and allocation-free once its output has grown to the size of the paths; not thread-safe: one per thread
 * or per renderer. {@link PathDetail} gives the tolerance for a scale on screen.
 */
public final class PathFlattener {
    /** Most segments of one curve, whatever the tolerance. */
    public static final int MAX_CURVE_SEGMENTS = 4096;
    /** Most halvings of one curve flattened with a crop rectangle; beyond them, its pieces are cut as without one. */
    public static final int MAX_CROP_SPLITS = 256;
    /** A curve seen whose control points span more than this many times the crop rectangle on one axis is halved. */
    public static final float CROP_SPAN = 4f;
    /** A curve that holds the tolerance in this many segments or fewer is not halved for its span. */
    public static final int MIN_SPLIT_SEGMENTS = 8;

    private final Polylines output = new Polylines();
    // The pieces of a curve left to flatten with a crop: 8 doubles each (its cubic), the next one on top
    private double[] pieces = new double[8 * 32];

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
        flatten(commands, commandCount, coordinates, tolerance, null, out);
    }

    /**
     * Flattens the path cropped to a rectangle into the polylines of this flattener, valid until its next call: the
     * curves out of it replaced by their chords (see the class).
     *
     * @param tolerance greatest distance between a curve and its polyline, in the units of the path, above 0
     * @param crop      the rectangle seen, in the units of the path (widened by the reach of a stroke); for the whole
     *                  path, {@link #flatten(VectorPath, float)}
     */
    public Polylines flatten(VectorPath path, float tolerance, PathCrop crop) {
        flatten(path, tolerance, crop, output);
        return output;
    }

    /**
     * Flattens the path cropped to a rectangle into {@code out}, cleared first.
     *
     * @param tolerance greatest distance between a curve and its polyline, in the units of the path, above 0
     * @param crop      the rectangle seen, in the units of the path, or {@code null} for the whole path
     */
    public void flatten(VectorPath path, float tolerance, PathCrop crop, Polylines out) {
        flatten(path.commandArray(), path.commandCount(), path.coordinateArray(), tolerance, crop, out);
    }

    /**
     * Flattens the commands of a builder so far cropped to a rectangle into {@code out}, cleared first, without
     * building the path.
     *
     * @param tolerance greatest distance between a curve and its polyline, in the units of the path, above 0
     * @param crop      the rectangle seen, in the units of the path, or {@code null} for the whole path
     */
    public void flatten(VectorPath.Builder path, float tolerance, PathCrop crop, Polylines out) {
        flatten(path.commandArray(), path.builtCommandCount(), path.coordinateArray(), tolerance, crop, out);
    }

    /**
     * Flattens the first {@code commandCount} commands of a path given as its arrays cropped to a rectangle into
     * {@code out}, cleared first.
     *
     * @param tolerance greatest distance between a curve and its polyline, in the units of the path, above 0
     * @param crop      the rectangle seen, in the units of the path, or {@code null} for the whole path
     */
    public void flatten(byte[] commands, int commandCount, float[] coordinates, float tolerance, PathCrop crop,
                        Polylines out) {
        if (!(tolerance > 0) || Float.isInfinite(tolerance))
            throw new IllegalArgumentException("The tolerance must be above 0 and finite: " + tolerance);
        out.clear();
        int c = 0;
        float x = 0, y = 0;
        // Whether something was drawn since the last move
        boolean drawn = false;
        for (int i = 0; i < commandCount; i++) {
            byte command = commands[i];
            switch (command) {
                case VectorPath.MOVE_TO:
                    if (out.isSubpathOpen())
                        end(out, drawn);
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
                    if (crop == null)
                        quad(out, x, y, x1, y1, x2, y2, quadSegments(x, y, x1, y1, x2, y2, tolerance), Double.NaN);
                    else
                        cropQuad(out, x, y, x1, y1, x2, y2, tolerance, crop);
                    x = x2;
                    y = y2;
                    break;
                }
                case VectorPath.CUBIC_TO: {
                    float x1 = coordinates[c], y1 = coordinates[c + 1];
                    float x2 = coordinates[c + 2], y2 = coordinates[c + 3];
                    float x3 = coordinates[c + 4], y3 = coordinates[c + 5];
                    if (crop == null)
                        cubic(out, x, y, x1, y1, x2, y2, x3, y3, cubicSegments(x, y, x1, y1, x2, y2, x3, y3,
                                tolerance), false, Double.NaN);
                    else
                        cropCubic(out, x, y, x1, y1, x2, y2, x3, y3, tolerance, crop);
                    x = x3;
                    y = y3;
                    break;
                }
                default:
                    out.endDrawnSubpath(true);
                    break;
            }
            drawn = command != VectorPath.MOVE_TO;
            c += VectorPath.coordinatesOf(command);
        }
        if (out.isSubpathOpen())
            end(out, drawn);
    }

    private static void end(Polylines out, boolean drawn) {
        if (drawn)
            out.endDrawnSubpath(false);
        else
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

    // Wang's count of a cubic without its bound (more than MAX_CURVE_SEGMENTS: to halve)
    private static double cubicCount(double x0, double y0, double x1, double y1, double x2, double y2, double x3,
                                     double y3, double tolerance) {
        double ax = x0 - 2.0 * x1 + x2, ay = y0 - 2.0 * y1 + y2;
        double bx = x1 - 2.0 * x2 + x3, by = y1 - 2.0 * y2 + y3;
        return Math.sqrt(0.75 * Math.sqrt(Math.max(ax * ax + ay * ay, bx * bx + by * by)) / tolerance);
    }

    // ---- Crop to view ----

    // A quadratic curve with a crop: as without it when it reaches the rectangle and holds the tolerance in its
    // bound (its last point at its true length), its chord at its true length when out of it, else halved as its
    // cubic. The distance along the subpath after a curve is thus its true length whatever the rectangle.
    private void cropQuad(Polylines out, float x0, float y0, float x1, float y1, float x2, float y2, float tolerance,
                          PathCrop crop) {
        if (crop.excludes(Math.min(x0, Math.min(x1, x2)), Math.min(y0, Math.min(y1, y2)),
                Math.max(x0, Math.max(x1, x2)), Math.max(y0, Math.max(y1, y2)))) {
            out.addPoint(x2, y2, false, CurveLength.Quad(x0, y0, x1, y1, x2, y2));
            return;
        }
        double ddx = (double) x0 - 2.0 * x1 + x2, ddy = (double) y0 - 2.0 * y1 + y2;
        double count = Math.sqrt(0.25 * Math.sqrt(ddx * ddx + ddy * ddy) / tolerance);
        if (!toHalve(crop, count, Math.max(x0, Math.max(x1, x2)) - Math.min(x0, Math.min(x1, x2)),
                Math.max(y0, Math.max(y1, y2)) - Math.min(y0, Math.min(y1, y2)))) {
            quad(out, x0, y0, x1, y1, x2, y2, quadSegments(x0, y0, x1, y1, x2, y2, tolerance),
                    CurveLength.Quad(x0, y0, x1, y1, x2, y2));
            return;
        }
        // Its cubic: the same curve, the same count
        double c1x = x0 + 2.0 / 3.0 * ((double) x1 - x0), c1y = y0 + 2.0 / 3.0 * ((double) y1 - y0);
        double c2x = x2 + 2.0 / 3.0 * ((double) x1 - x2), c2y = y2 + 2.0 / 3.0 * ((double) y1 - y2);
        halve(out, x0, y0, c1x, c1y, c2x, c2y, x2, y2, tolerance, crop);
    }

    private void cropCubic(Polylines out, float x0, float y0, float x1, float y1, float x2, float y2, float x3,
                           float y3, float tolerance, PathCrop crop) {
        if (crop.excludes(Math.min(Math.min(x0, x1), Math.min(x2, x3)), Math.min(Math.min(y0, y1), Math.min(y2, y3)),
                Math.max(Math.max(x0, x1), Math.max(x2, x3)), Math.max(Math.max(y0, y1), Math.max(y2, y3)))) {
            out.addPoint(x3, y3, false, CurveLength.Cubic(x0, y0, x1, y1, x2, y2, x3, y3));
            return;
        }
        if (!toHalve(crop, cubicCount(x0, y0, x1, y1, x2, y2, x3, y3, tolerance),
                Math.max(Math.max(x0, x1), Math.max(x2, x3)) - Math.min(Math.min(x0, x1), Math.min(x2, x3)),
                Math.max(Math.max(y0, y1), Math.max(y2, y3)) - Math.min(Math.min(y0, y1), Math.min(y2, y3)))) {
            cubic(out, x0, y0, x1, y1, x2, y2, x3, y3, cubicSegments(x0, y0, x1, y1, x2, y2, x3, y3, tolerance),
                    false, CurveLength.Cubic(x0, y0, x1, y1, x2, y2, x3, y3));
            return;
        }
        halve(out, x0, y0, x1, y1, x2, y2, x3, y3, tolerance, crop);
    }

    // A curve seen is halved beyond the bound of its segments, or when it spans far more than the rectangle
    private static boolean toHalve(PathCrop crop, double count, double spanX, double spanY) {
        if (count > MAX_CURVE_SEGMENTS)
            return true;
        return count > MIN_SPLIT_SEGMENTS && (spanX > CROP_SPAN * ((double) crop.maxX() - crop.minX())
                || spanY > CROP_SPAN * ((double) crop.maxY() - crop.minY()));
    }

    /*
     * A cubic that reaches the rectangle and needs more segments than the bound, or spans far more than it: halved
     * (t = 1/2, de Casteljau) on an explicit stack, in order along the curve; a piece out of the rectangle becomes its
     * chord at its true length, a piece no longer to halve is cut as without a crop, its last point at its true
     * length; beyond MAX_CROP_SPLITS halvings, the pieces left are cut at the bound. The points inside the curve are
     * smooth.
     */
    private void halve(Polylines out, double x0, double y0, double x1, double y1, double x2, double y2, double x3,
                       double y3, float tolerance, PathCrop crop) {
        int top = 0;
        push(top++, x0, y0, x1, y1, x2, y2, x3, y3);
        int splits = 0;
        while (top > 0) {
            int at = --top * 8;
            double ax = pieces[at], ay = pieces[at + 1], bx = pieces[at + 2], by = pieces[at + 3];
            double cx = pieces[at + 4], cy = pieces[at + 5], dx = pieces[at + 6], dy = pieces[at + 7];
            // The last piece ends the curve (a real point), the others inside it
            boolean endSmooth = top > 0;
            if (crop.excludes(Math.min(Math.min(ax, bx), Math.min(cx, dx)),
                    Math.min(Math.min(ay, by), Math.min(cy, dy)), Math.max(Math.max(ax, bx), Math.max(cx, dx)),
                    Math.max(Math.max(ay, by), Math.max(cy, dy)))) {
                out.addPoint((float) dx, (float) dy, endSmooth, CurveLength.Cubic(ax, ay, bx, by, cx, cy, dx, dy));
                continue;
            }
            double count = cubicCount(ax, ay, bx, by, cx, cy, dx, dy, tolerance);
            if (splits >= MAX_CROP_SPLITS || !toHalve(crop, count,
                    Math.max(Math.max(ax, bx), Math.max(cx, dx)) - Math.min(Math.min(ax, bx), Math.min(cx, dx)),
                    Math.max(Math.max(ay, by), Math.max(cy, dy)) - Math.min(Math.min(ay, by), Math.min(cy, dy)))) {
                int segments = !(count >= 1) ? 1 : count >= MAX_CURVE_SEGMENTS ? MAX_CURVE_SEGMENTS
                        : (int) Math.ceil(count);
                cubic(out, ax, ay, bx, by, cx, cy, dx, dy, segments, endSmooth,
                        CurveLength.Cubic(ax, ay, bx, by, cx, cy, dx, dy));
                continue;
            }
            ++splits;
            // De Casteljau at 1/2: the right half pushed first, the left one on top
            double abx = 0.5 * (ax + bx), aby = 0.5 * (ay + by);
            double bcx = 0.5 * (bx + cx), bcy = 0.5 * (by + cy);
            double cdx = 0.5 * (cx + dx), cdy = 0.5 * (cy + dy);
            double abcx = 0.5 * (abx + bcx), abcy = 0.5 * (aby + bcy);
            double bcdx = 0.5 * (bcx + cdx), bcdy = 0.5 * (bcy + cdy);
            double mx = 0.5 * (abcx + bcdx), my = 0.5 * (abcy + bcdy);
            push(top++, mx, my, bcdx, bcdy, cdx, cdy, dx, dy);
            push(top++, ax, ay, abx, aby, abcx, abcy, mx, my);
        }
    }

    private void push(int piece, double x0, double y0, double x1, double y1, double x2, double y2, double x3,
                      double y3) {
        int at = piece * 8;
        if (at + 8 > pieces.length)
            pieces = Arrays.copyOf(pieces, pieces.length * 2);
        pieces[at] = x0;
        pieces[at + 1] = y0;
        pieces[at + 2] = x1;
        pieces[at + 3] = y1;
        pieces[at + 4] = x2;
        pieces[at + 5] = y2;
        pieces[at + 6] = x3;
        pieces[at + 7] = y3;
    }

    /*
     * The segments of a quadratic curve; with a trueLength (not NaN: with a crop), its last point ends at the true
     * length of the curve, so that the distance after it does not depend on how the curve was cut (the cuts of a
     * curve seen change with the region)
     */
    private static void quad(Polylines out, double x0, double y0, double x1, double y1, double x2, double y2,
                             int segments, double trueLength) {
        double from = out.distance();
        for (int i = 1; i < segments; i++) {
            double t = (double) i / segments;
            double mt = 1 - t;
            double a = mt * mt, b = 2 * mt * t, d = t * t;
            out.addPoint((float) (a * x0 + b * x1 + d * x2), (float) (a * y0 + b * y1 + d * y2), true);
        }
        out.addPoint((float) x2, (float) y2, false, from + trueLength - out.distance());
    }

    // The segments of a cubic curve, its last point at its trueLength when it is not NaN (as quad)
    private static void cubic(Polylines out, double x0, double y0, double x1, double y1, double x2, double y2,
                              double x3, double y3, int segments, boolean endSmooth, double trueLength) {
        double from = out.distance();
        for (int i = 1; i < segments; i++) {
            double t = (double) i / segments;
            double mt = 1 - t;
            double a = mt * mt * mt, b = 3 * mt * mt * t, d = 3 * mt * t * t, e = t * t * t;
            out.addPoint((float) (a * x0 + b * x1 + d * x2 + e * x3), (float) (a * y0 + b * y1 + d * y2 + e * y3),
                    true);
        }
        out.addPoint((float) x3, (float) y3, endSmooth, from + trueLength - out.distance());
    }
}
