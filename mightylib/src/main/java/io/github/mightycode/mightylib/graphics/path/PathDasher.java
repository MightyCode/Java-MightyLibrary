package io.github.mightycode.mightylib.graphics.path;

import io.github.mightycode.mightylib.utils.Logger;

/**
 * Cuts polylines into dashes, under the rules of SVG: the lengths alternate dash and gap (an odd count is repeated
 * once to make it even), the pattern starts again at each subpath, shifted by the offset (negative or longer than the
 * pattern: brought back into it); a negative or non-finite length or a pattern of total length 0 draws the line
 * solid. The pattern is fixed on the distances of the polylines: a subpath that starts at a distance d (a piece of a
 * longer line, {@link Polylines#beginSubpath(float)}, such as a part kept by {@link PolylineTrim}) starts d into it,
 * as the line it comes from. On a closed subpath, the last dash and the first one are welded into one when the pattern is on at the
 * starting point; a closed subpath inside a single dash stays closed. Each dash is an open subpath that keeps the
 * distances of the line ({@link Polylines#distance(int)}) and its corners, to be stroked with the caps of the line.
 * A dash of length 0 is a dot ({@link Polylines#isDot(int)}): a point with the direction of the line, drawn by its
 * round or square caps; as in SVG, there is none at the very end of a subpath. A dot of the polylines stays one when the
 * pattern is on there.
 * <p>
 * Beyond {@link #MAX_DASHES} dashes, the line is drawn solid with a WARNING that names it. Reusable and
 * allocation-free once its arrays have grown; not thread-safe.
 */
public final class PathDasher {
    /** Most dashes made by one call; beyond them the line is drawn solid with a WARNING. */
    public static final int MAX_DASHES = 100_000;

    private final Polylines output = new Polylines();
    private float[] pattern = new float[8];
    private int patternCount;
    private double patternLength;

    // Walk along a subpath: the element of the pattern, what is left of it, and the dash being drawn
    private Polylines out;
    private int element;
    private double left;
    private boolean on;
    private boolean dashOpen, dashPending;
    private float pendingX, pendingY, pendingDistance;
    private boolean welding, welded;

    /** Dashes the polylines into the polylines of this dasher, valid until its next call. */
    public Polylines dash(Polylines polylines, float[] dashes, float offset) {
        dash(polylines, dashes, offset, null, output);
        return output;
    }

    /**
     * Dashes the polylines into {@code out}, cleared first.
     *
     * @param dashes the lengths, dash then gap, in the units of the polylines; {@code null} or empty: solid
     * @param offset where the pattern starts along each subpath (at its distance 0); any finite value
     * @param name   what the WARNING of too many dashes names, or {@code null}
     * @throws IllegalArgumentException when the polylines or {@code out} is {@code null}, both are the same, or the
     *                                  offset is not finite
     */
    public void dash(Polylines polylines, float[] dashes, float offset, String name, Polylines out) {
        if (polylines == null || out == null)
            throw new IllegalArgumentException("The polylines of a dash and its output can't be null");
        if (polylines == out)
            throw new IllegalArgumentException("The polylines of a dash can't be its output");
        if (!Float.isFinite(offset))
            throw new IllegalArgumentException("The offset of a dash must be finite: " + offset);
        out.clear();
        if (!loadPattern(dashes)) {
            out.addAll(polylines);
            return;
        }
        long count = dashCount(polylines);
        if (count > MAX_DASHES) {
            Logger.Warn(Logger.CATEGORY_GL, "The dashes of " + (name != null ? name : "a line") + " would be "
                    + count + ", more than " + MAX_DASHES + ": drawn solid");
            out.addAll(polylines);
            return;
        }
        this.out = out;
        for (int s = 0; s < polylines.subpathCount(); s++) {
            double phase = ((double) offset + polylines.distance(polylines.start(s))) % patternLength;
            if (phase < 0)
                phase += patternLength;
            dashSubpath(polylines, s, phase);
        }
        this.out = null;
    }

    // False when the line is solid
    private boolean loadPattern(float[] dashes) {
        if (dashes == null || dashes.length == 0)
            return false;
        double sum = 0;
        for (float length : dashes) {
            if (!(length >= 0) || Float.isInfinite(length))
                return false;
            sum += length;
        }
        if (!(sum > 0))
            return false;
        patternCount = dashes.length % 2 == 0 ? dashes.length : dashes.length * 2;
        if (pattern.length < patternCount)
            pattern = new float[patternCount];
        for (int i = 0; i < patternCount; i++)
            pattern[i] = dashes[i % dashes.length];
        patternLength = dashes.length % 2 == 0 ? sum : sum * 2;
        return true;
    }

    // Upper bound of the dashes: a dash per dash of the pattern started along each subpath
    private long dashCount(Polylines polylines) {
        int dashesPerPattern = patternCount / 2;
        long count = 0;
        for (int s = 0; s < polylines.subpathCount(); s++)
            count += ((long) Math.ceil(polylines.length(s) / patternLength) + 1) * dashesPerPattern;
        return count;
    }

    private void dashSubpath(Polylines polylines, int subpath, double phase) {
        int start = polylines.start(subpath), count = polylines.pointCount(subpath);
        boolean closed = polylines.isClosed(subpath);
        boolean dot = polylines.isDot(subpath);
        if (count < 2 && !dot)
            return;
        // The element of the pattern at the start of the subpath
        element = 0;
        while (phase >= pattern[element] && !(phase == 0 && isDot())) {
            phase -= pattern[element];
            element = (element + 1) % patternCount;
        }
        left = pattern[element] - phase;
        on = element % 2 == 0;
        if (dot) {
            if (on)
                out.addDot(polylines.x(start), polylines.y(start), polylines.directionX(subpath),
                        polylines.directionY(subpath), polylines.distance(start));
            return;
        }
        dashOpen = false;
        dashPending = false;
        welding = false;
        welded = false;

        double firstLeft = left;
        boolean firstOn = on;
        // A dash at the start point of a closed subpath, to weld to the last one (not a dot)
        boolean weld = closed && firstOn && firstLeft > 0;
        if (closed && firstOn && firstLeft >= polylines.length(subpath)) {
            // A single dash around the whole subpath: kept closed
            out.beginSubpath(polylines.distance(start));
            for (int i = start; i < start + count; i++)
                out.addPoint(polylines.x(i), polylines.y(i), polylines.isSmooth(i));
            out.endSubpath(true);
            return;
        }
        // On a closed subpath, the first dash is drawn last, welded to the last one when it reaches the start
        if (on && !closed)
            startDash(polylines.x(start), polylines.y(start), polylines.distance(start));

        int segments = closed ? count : count - 1;
        for (int i = 0; i < segments; i++) {
            int a = start + i, b = start + (i + 1) % count;
            boolean closing = closed && i == count - 1;
            float bDistance = closing ? polylines.distance(start) + polylines.length(subpath) : polylines.distance(b);
            // An element that ends exactly at the end is not ended there: the dash is welded to the first one or
            // ended below, and nothing starts there
            segment(polylines.x(a), polylines.y(a), polylines.x(b), polylines.y(b), polylines.distance(a), bDistance,
                    polylines.isSmooth(b), i == segments - 1);
        }

        if (weld) {
            // The last dash goes on through the start point for the length of the first one, or the first is alone
            if (!dashOpen)
                startDash(polylines.x(start), polylines.y(start), polylines.distance(start));
            left = firstLeft;
            on = true;
            welding = true;
            // The first dash is shorter than the subpath (else kept closed above) but may reach into its closing
            // segment
            float base = polylines.length(subpath);
            for (int i = 0; i < count && !welded; i++) {
                int a = start + i, b = start + (i + 1) % count;
                float bDistance = i == count - 1 ? polylines.distance(start) + base : polylines.distance(b);
                segment(polylines.x(a), polylines.y(a), polylines.x(b), polylines.y(b), base + polylines.distance(a),
                        base + bDistance, polylines.isSmooth(b), false);
            }
        }
        endDash();
    }

    // The element of the pattern is a dash of length 0
    private boolean isDot() {
        return element % 2 == 0 && pattern[element] == 0;
    }

    // Walks the pattern along the segment from a to b, at the distances aDistance and bDistance of the line; with
    // openEnd, an element that ends exactly at b goes on past it
    private void segment(float ax, float ay, float bx, float by, float aDistance, float bDistance, boolean bSmooth,
                         boolean openEnd) {
        double length = Math.hypot((double) bx - ax, (double) by - ay);
        // A chord that stands for a longer curve out of a crop (Polylines.addPoint with a length): the pattern walks
        // the length of the curve, so that the dashes after it stay where they are on the curve
        double along = (double) bDistance - aDistance;
        if (along - length > 2.0 * Math.ulp(Math.abs(bDistance)))
            length = along;
        double t = 0;
        while (openEnd ? length - t > left : length - t >= left) {
            t += left;
            double f = length > 0 ? t / length : 1;
            float x = (float) (ax + (bx - ax) * f), y = (float) (ay + (by - ay) * f);
            float distance = (float) (aDistance + (bDistance - aDistance) * f);
            if (!welding && isDot()) {
                dashPending = false;
                if (bx != ax || by != ay)
                    out.addDot(x, y, bx - ax, by - ay, distance);
            } else if (on) {
                addDashPoint(x, y, false);
                endDash();
                if (welding) {
                    welded = true;
                    return;
                }
            }
            element = (element + 1) % patternCount;
            left = pattern[element];
            on = element % 2 == 0;
            if (on)
                startDash(x, y, distance);
        }
        left -= length - t;
        if (on)
            addDashPoint(bx, by, bSmooth);
    }

    // The dash starts at a point, begun in the output with its second point: a dash cut at its very start
    // is not drawn
    private void startDash(float x, float y, float distance) {
        dashPending = true;
        pendingX = x;
        pendingY = y;
        pendingDistance = distance;
    }

    private void addDashPoint(float x, float y, boolean smooth) {
        if (dashPending) {
            if (x == pendingX && y == pendingY)
                return;
            out.beginSubpath(pendingDistance);
            out.addPoint(pendingX, pendingY, false);
            dashPending = false;
            dashOpen = true;
        }
        if (dashOpen)
            out.addPoint(x, y, smooth);
    }

    private void endDash() {
        if (dashOpen)
            out.endSubpath(false);
        dashOpen = false;
        dashPending = false;
    }
}
