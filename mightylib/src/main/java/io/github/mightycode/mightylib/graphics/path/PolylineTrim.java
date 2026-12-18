package io.github.mightycode.mightylib.graphics.path;

/**
 * Cuts polylines to a part of their length, as the trim paths of animation tools (a line that draws itself): start,
 * end and offset are fractions of the length, every subpath counted end to end in their order. Start and end are
 * clamped into [0, 1] and swapped when the start is after the end; the offset (any finite value) shifts both, taken
 * modulo 1: a part that goes past the end of the polylines goes on from their start. A start equal to the end keeps
 * nothing, a part of length 1 or more keeps everything (closed subpaths stay closed).
 * <p>
 * Each piece is an open subpath that keeps the distances of the polylines ({@link Polylines#distance(int)}): the
 * distance of its first point is where it starts along its subpath, such as for dashes that stay fixed on the line.
 * A closed subpath covered whole stays closed; a part that goes through the start point of a lone closed subpath is a
 * single piece through it (a join there, no caps), whose distances go on past the length of the subpath.
 * <p>
 * The polylines may be a part of a longer sequence (the shapes of a group trimmed end to end): the caller gives the
 * fractions of the sequence this part covers, measured in any common unit. Reusable and allocation-free once its
 * output has grown; not thread-safe.
 */
public final class PolylineTrim {
    private final Polylines output = new Polylines();

    // The subpath being walked by piece
    private Polylines walked;
    private int start, count;
    private boolean closed;
    private double walkedLength;

    /** The part of the polylines into the polylines of this trim, valid until its next call. */
    public Polylines trim(Polylines polylines, float start, float end, float offset) {
        trim(polylines, start, end, offset, 0, 1, output);
        return output;
    }

    /** The part of the polylines into {@code out}, cleared first. */
    public void trim(Polylines polylines, float start, float end, float offset, Polylines out) {
        trim(polylines, start, end, offset, 0, 1, out);
    }

    /**
     * The part of a sequence that falls on these polylines, into {@code out}, cleared first.
     *
     * @param start     where the kept part starts, a fraction of the length of the sequence
     * @param end       where it ends, a fraction of the length of the sequence
     * @param offset    shift of both, a fraction of the length of the sequence, taken modulo 1
     * @param partStart the fraction of the sequence where these polylines start
     * @param partEnd   the fraction of the sequence where they end; 0 and 1 when they are the whole sequence
     * @throws IllegalArgumentException when the polylines or {@code out} is {@code null}, both are the same, a value
     *                                  is not finite or {@code 0 <= partStart <= partEnd <= 1} does not hold
     */
    public void trim(Polylines polylines, float start, float end, float offset, float partStart, float partEnd,
                     Polylines out) {
        if (polylines == null || out == null)
            throw new IllegalArgumentException("The polylines of a trim and its output can't be null");
        if (polylines == out)
            throw new IllegalArgumentException("The polylines of a trim can't be its output");
        if (!Float.isFinite(start) || !Float.isFinite(end) || !Float.isFinite(offset))
            throw new IllegalArgumentException("The fractions of a trim must be finite: " + start + ", " + end
                    + ", " + offset);
        if (!(partStart >= 0 && partStart <= partEnd && partEnd <= 1))
            throw new IllegalArgumentException("The part of a trim must be inside [0, 1]: " + partStart + ", "
                    + partEnd);
        out.clear();
        double from = Math.min(Math.max(start, 0f), 1f), to = Math.min(Math.max(end, 0f), 1f);
        if (from > to) {
            double swap = from;
            from = to;
            to = swap;
        }
        double span = to - from;
        if (span <= 0)
            return;
        if (span >= 1) {
            out.addAll(polylines);
            return;
        }
        double total = 0;
        for (int s = 0; s < polylines.subpathCount(); s++)
            total += polylines.length(s);
        if (!(total > 0) || partEnd <= partStart)
            return;
        from += offset;
        from -= Math.floor(from);
        to = from + span;
        int lone = partStart == 0 && partEnd == 1 ? loneClosedSubpath(polylines) : -1;
        if (to <= 1) {
            part(polylines, total, partStart, partEnd, from, to, out);
        } else if (lone >= 0) {
            float subpathLength = polylines.length(lone);
            piece(polylines, lone, from * subpathLength, to * subpathLength, out);
        } else {
            // In the order of the polylines: from their start, then up to their end
            part(polylines, total, partStart, partEnd, 0, to - 1, out);
            part(polylines, total, partStart, partEnd, from, 1, out);
        }
    }

    // The only subpath of positive length when it is closed, else -1
    private static int loneClosedSubpath(Polylines polylines) {
        int found = -1;
        for (int s = 0; s < polylines.subpathCount(); s++) {
            if (polylines.length(s) > 0) {
                if (found >= 0)
                    return -1;
                found = s;
            }
        }
        return found >= 0 && polylines.isClosed(found) ? found : -1;
    }

    // The pieces of [from, to], fractions of the sequence, that fall on the polylines
    private void part(Polylines polylines, double total, float partStart, float partEnd, double from,
                             double to, Polylines out) {
        double partLength = (double) partEnd - partStart;
        double begin = Math.max((from - partStart) / partLength, 0) * total;
        double finish = Math.min((to - partStart) / partLength, 1) * total;
        if (!(finish > begin))
            return;
        double subpathStart = 0;
        for (int s = 0; s < polylines.subpathCount() && subpathStart < finish; s++) {
            float subpathLength = polylines.length(s);
            double u = Math.max(begin - subpathStart, 0), v = Math.min(finish - subpathStart, subpathLength);
            subpathStart += subpathLength;
            if (!(v > u))
                continue;
            if (u == 0 && v == subpathLength && polylines.isClosed(s))
                copyClosed(polylines, s, out);
            else
                piece(polylines, s, u, v, out);
        }
    }

    private static void copyClosed(Polylines polylines, int subpath, Polylines out) {
        int start = polylines.start(subpath), count = polylines.pointCount(subpath);
        out.beginSubpath(polylines.distance(start));
        for (int i = start; i < start + count; i++)
            out.addPoint(polylines.x(i), polylines.y(i), polylines.isSmooth(i));
        out.endSubpath(true);
    }

    // Distance from the first point of the walked subpath to the start of its segment k; a closed subpath is walked
    // twice over, its segment k + count being its segment k one length farther
    private double segmentStart(int k) {
        if (closed && k > count)
            return walkedLength + segmentStart(k - count);
        if (k >= count)
            return walkedLength;
        return (double) walked.distance(start + k) - walked.distance(start);
    }

    // The open piece of the subpath between the distances u and v from its first point (v past the length of a closed
    // subpath goes on through its start point)
    private void piece(Polylines polylines, int subpath, double u, double v, Polylines out) {
        walked = polylines;
        start = polylines.start(subpath);
        count = polylines.pointCount(subpath);
        closed = polylines.isClosed(subpath);
        walkedLength = polylines.length(subpath);
        int segments = closed ? count : count - 1;
        if (segments >= 1) {
            // The last segment that starts at or before u
            int low = 0, high = segments - 1;
            while (low < high) {
                int middle = (low + high + 1) >>> 1;
                if (segmentStart(middle) <= u)
                    low = middle;
                else
                    high = middle - 1;
            }
            out.beginSubpath((float) (polylines.distance(start) + u));
            addPointAt(low, u, out);
            int last = closed ? segments * 2 : segments;
            int k = low + 1;
            for (; k < last && segmentStart(k) < v; k++) {
                int point = start + k % count;
                out.addPoint(polylines.x(point), polylines.y(point), polylines.isSmooth(point));
            }
            addPointAt(k - 1, v, out);
            out.endSubpath(false);
        }
        walked = null;
    }

    // The point at a distance from the first point of the walked subpath, on its segment k
    private void addPointAt(int k, double distance, Polylines out) {
        int a = start + k % count, b = start + (k + 1) % count;
        double from = segmentStart(k), to = segmentStart(k + 1);
        double f = to > from ? Math.min(Math.max((distance - from) / (to - from), 0), 1) : 1;
        float x = (float) (walked.x(a) + (walked.x(b) - (double) walked.x(a)) * f);
        float y = (float) (walked.y(a) + (walked.y(b) - (double) walked.y(a)) * f);
        out.addPoint(x, y, false);
    }
}
