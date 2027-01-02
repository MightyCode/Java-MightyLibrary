package io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal;

import io.github.mightycode.mightylib.graphics.path.PathDetail;
import io.github.mightycode.mightylib.graphics.path.Polylines;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeCap;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeJoin;

/*
 * A stroke turned into a fill: the outline of the stroke of each subpath at a known half width, filled under NON_ZERO
 * by the tessellator (as Skia, Cairo and tiny-skia do). An open subpath is one closed outline: its left side forward,
 * the end cap, its left side walking back (the right side), the start cap; a closed one is two, the left side of each
 * direction, or only its outer one when the stroke covers all that a convex subpath encloses (coveredSide). Both
 * sides wind the same way whatever the direction of the line (negatively: clockwise with y up, the winding -1 inside
 * the stroke, -2 where it covers itself, AddPolygon for an area to unite with it): where it covers a point twice
 * (crossings, dashes that meet), the fill covers it once, so a semi-transparent stroke blends once, and it can be
 * clipped like any fill. Its fringe of anti-aliasing is then the one of a fill (PathStrokes.FillOutline).
 * The joins and caps follow Stroker: miter up to the miter limit then bevel, round fans of steps of pi / 16, a smooth
 * point (inside a curve) a miter for a small turn and a round join for a sharper one, a U-turn round with the round
 * join or at a smooth point; on the inner side of a turn, the meeting point of the two edges while it lies within half
 * the shorter segment, else a pivot through the point itself (the loop it makes is filled the same way).
 * Without GL; not thread-safe (one per thread), reusable without allocation once its arrays have grown.
 */
public final class StrokeOutline {
    // As Stroker: steps of the round joins and caps, smooth points turning less than a step get a miter
    private static final double ROUND_STEP = Math.PI / 16;
    private static final float SMOOTH_MITER_COS_HALF = (float) Math.cos(ROUND_STEP / 2);
    private static final float SAME_POINT = 1e-5f;
    private static final float STRAIGHT = 1e-4f;
    // The part of an open line that the inset of a flat end takes at most
    private static final double MAX_FLAT_INSET = 0.45;

    private final Polylines outline = new Polylines();

    // The cleaned points of the subpath and its segments (segment i from point i to point i + 1, or 0 for the last
    // one of a closed subpath)
    private int count;
    private boolean closed;
    private float[] pointX = new float[16], pointY = new float[16];
    private boolean[] pointSmooth = new boolean[16];
    private float[] directionX = new float[16], directionY = new float[16], length = new float[16];

    private float halfWidth;
    private EStrokeJoin join;
    private float miterLimit;
    private float flatInset;

    /*
     * The outline of the stroke of every subpath of the lines at the half width (units of the lines): closed
     * polylines to fill under NON_ZERO. A dot (Polylines.isDot) has the outline of its two caps back to back, none
     * when they are flat; any other subpath of fewer than two different points has none, as in Stroker. Valid until
     * the next call.
     */
    public Polylines outline(Polylines lines, EStrokeJoin join, EStrokeCap startCap, EStrokeCap endCap,
                             float miterLimit, float halfWidth) {
        return outline(lines, join, startCap, endCap, miterLimit, halfWidth, 0f);
    }

    /*
     * The same, the flat (BUTT) ends of the open subpaths flatInset in along the line, without going past each other:
     * for a fringe drawn full over that distance (no antialiasing). The other caps already end half a pixel in, as
     * far as halfWidth does.
     */
    public Polylines outline(Polylines lines, EStrokeJoin join, EStrokeCap startCap, EStrokeCap endCap,
                             float miterLimit, float halfWidth, float flatInset) {
        if (lines == null || join == null || startCap == null || endCap == null)
            throw new IllegalArgumentException("The lines, the join and the caps of a stroke can't be null");
        outline.clear();
        if (!(halfWidth > 0) || Float.isInfinite(halfWidth))
            return outline;
        this.halfWidth = halfWidth;
        this.join = join;
        this.miterLimit = miterLimit;
        this.flatInset = flatInset;
        for (int subpath = 0; subpath < lines.subpathCount(); subpath++) {
            load(lines, subpath);
            if (lines.isDot(subpath)) {
                if (startCap == EStrokeCap.BUTT && endCap == EStrokeCap.BUTT)
                    continue;
                // A segment of length 0 with the direction of the dot
                pointX[1] = pointX[0];
                pointY[1] = pointY[0];
                pointSmooth[1] = false;
                directionX[0] = lines.directionX(subpath);
                directionY[0] = lines.directionY(subpath);
                length[0] = 0f;
                count = 2;
            }
            if (count < 2)
                continue;
            if (closed) {
                int covered = coveredSide();
                if (covered >= 0) {
                    outline.beginSubpath();
                    side(true);
                    outline.endSubpath(true);
                }
                if (covered <= 0) {
                    outline.beginSubpath();
                    side(false);
                    outline.endSubpath(true);
                }
            } else {
                if (flatInset > 0f && !lines.isDot(subpath))
                    insetFlatEnds(startCap == EStrokeCap.BUTT, endCap == EStrokeCap.BUTT);
                outline.beginSubpath();
                side(true);
                cap(true, endCap);
                side(false);
                cap(false, startCap);
                outline.endSubpath(true);
            }
        }
        return outline;
    }

    /*
     * The half width to build the outline at so that the stroke is drawn at halfWidth: the fringe of a fill is centered
     * half a pixel outside its edge (strokeCoverage.glsl), so the outline goes half a pixel in (pixel: the size of a
     * pixel in the units of the stroke), no more than half of the half width for a stroke thinner than a pixel (drawn
     * a little bolder then). Without antialiasing, the fringe of a stroke turned into a fill is drawn full over that
     * half pixel (strokeKind 3 of stroke2DVertex.glsl): the same width.
     */
    public static float DrawnHalfWidth(float halfWidth, float pixel) {
        return Math.max(halfWidth - 0.5f * pixel, 0.5f * halfWidth);
    }

    /*
     * The size of a pixel, in units, for the geometry of a level of detail (PathDetail): the geometric middle of the
     * sizes of the level, within a factor of sqrt(2) of the size at every scale of it.
     */
    public static float LevelPixel(int level) {
        return Math.scalb((float) Math.sqrt(2), -Math.max(PathDetail.MIN_LEVEL, Math.min(PathDetail.MAX_LEVEL,
                level)));
    }

    /*
     * Adds to into the polygon (x, y pairs) as a closed subpath turning as the outlines of the strokes do (negatively:
     * clockwise with y up), to be filled with them under NON_ZERO as one area (the filled head of an arrow).
     */
    public static void AddPolygon(Polylines into, float[] coordinates) {
        int points = coordinates.length / 2;
        double area = 0;
        for (int i = 0; i < points; i++) {
            int j = (i + 1) % points;
            area += (double) coordinates[i * 2] * coordinates[j * 2 + 1]
                    - (double) coordinates[j * 2] * coordinates[i * 2 + 1];
        }
        if (area == 0)
            return;
        into.beginSubpath();
        for (int k = 0; k < points; k++) {
            int i = area < 0 ? k : points - 1 - k;
            into.addPoint(coordinates[i * 2], coordinates[i * 2 + 1], false);
        }
        into.endSubpath(true);
    }

    /*
     * The triangle (x, y pairs) with its edges moved in by the inset (half of its inscribed circle at most: never
     * empty), itself for 0: scaled around the center of that circle.
     */
    public static float[] InsetTriangle(float[] triangle, float inset) {
        if (!(inset > 0f))
            return triangle;
        // The lengths of the edges opposite to each corner weigh the center
        double a = Math.hypot(triangle[4] - triangle[2], triangle[5] - triangle[3]);
        double b = Math.hypot(triangle[0] - triangle[4], triangle[1] - triangle[5]);
        double c = Math.hypot(triangle[2] - triangle[0], triangle[3] - triangle[1]);
        double perimeter = a + b + c;
        double doubleArea = Math.abs(((double) triangle[2] - triangle[0]) * ((double) triangle[5] - triangle[1])
                - ((double) triangle[3] - triangle[1]) * ((double) triangle[4] - triangle[0]));
        if (doubleArea == 0)
            return triangle;
        double centerX = (a * triangle[0] + b * triangle[2] + c * triangle[4]) / perimeter;
        double centerY = (a * triangle[1] + b * triangle[3] + c * triangle[5]) / perimeter;
        double scale = Math.max(1 - inset * perimeter / doubleArea, 0.5);
        float[] moved = new float[6];
        for (int i = 0; i < 6; i += 2) {
            moved[i] = (float) (centerX + (triangle[i] - centerX) * scale);
            moved[i + 1] = (float) (centerY + (triangle[i + 1] - centerY) * scale);
        }
        return moved;
    }

    // ---- The points of a subpath, repeated ones dropped, and its segments ----

    private void load(Polylines lines, int subpath) {
        int first = lines.start(subpath);
        int points = lines.pointCount(subpath);
        if (pointX.length < points + 1) {
            int capacity = Math.max(points + 1, pointX.length * 2);
            pointX = new float[capacity];
            pointY = new float[capacity];
            pointSmooth = new boolean[capacity];
            directionX = new float[capacity];
            directionY = new float[capacity];
            length = new float[capacity];
        }
        count = 0;
        for (int i = first; i < first + points; i++) {
            float x = lines.x(i), y = lines.y(i);
            if (count > 0 && same(x, y, pointX[count - 1], pointY[count - 1]))
                continue;
            pointX[count] = x;
            pointY[count] = y;
            pointSmooth[count] = lines.isSmooth(i);
            count++;
        }
        closed = lines.isClosed(subpath);
        if (closed && count > 1 && same(pointX[0], pointY[0], pointX[count - 1], pointY[count - 1]))
            count--;
        int segments = closed ? count : count - 1;
        for (int i = 0; i < segments; i++) {
            int next = (i + 1) % count;
            float dx = pointX[next] - pointX[i], dy = pointY[next] - pointY[i];
            float segmentLength = (float) Math.sqrt(dx * dx + dy * dy);
            length[i] = segmentLength;
            directionX[i] = dx / segmentLength;
            directionY[i] = dy / segmentLength;
        }
    }

    // The flat ends of the open subpath loaded, moved in by flatInset along the line, never past each other
    private void insetFlatEnds(boolean start, boolean end) {
        double total = 0;
        for (int i = 0; i < count - 1; i++)
            total += length[i];
        float inset = (float) Math.min(flatInset, MAX_FLAT_INSET * total);
        if (end)
            count -= cut(count - 1, -1, inset);
        if (start) {
            int dropped = cut(0, 1, inset);
            count -= dropped;
            if (dropped > 0) {
                System.arraycopy(pointX, dropped, pointX, 0, count);
                System.arraycopy(pointY, dropped, pointY, 0, count);
                System.arraycopy(pointSmooth, dropped, pointSmooth, 0, count);
                System.arraycopy(directionX, dropped, directionX, 0, count - 1);
                System.arraycopy(directionY, dropped, directionY, 0, count - 1);
                System.arraycopy(length, dropped, length, 0, count - 1);
            }
        }
    }

    // Cuts the distance from the line at its point from (an end), walking by step (1 or -1): the number of points to
    // drop, the next one moved to the cut
    private int cut(int from, int step, float distance) {
        int point = from;
        float left = distance;
        while (true) {
            int segment = step > 0 ? point : point - 1;
            if (left < length[segment] || (step > 0 ? segment == count - 2 : segment == 0)) {
                pointX[point] += directionX[segment] * left * step;
                pointY[point] += directionY[segment] * left * step;
                length[segment] -= left;
                return Math.abs(point - from);
            }
            left -= length[segment];
            point += step;
        }
    }

    private static boolean same(float x0, float y0, float x1, float y1) {
        float dx = x1 - x0, dy = y1 - y0;
        return dx * dx + dy * dy <= SAME_POINT * SAME_POINT;
    }

    // ---- The walk along the subpath, forward or back: its points and segments in the order of the walk ----

    private int walkPoint(int k, boolean forward) {
        if (forward)
            return k;
        return closed ? (count - k) % count : count - 1 - k;
    }

    // The segment k of the walk as a segment of the subpath (walked back when the walk is)
    private int walkSegment(int k, boolean forward) {
        if (forward)
            return k;
        return closed ? (count - k - 1 + count) % count : count - 2 - k;
    }

    private float walkDirectionX(int k, boolean forward) {
        float x = directionX[walkSegment(k, forward)];
        return forward ? x : -x;
    }

    private float walkDirectionY(int k, boolean forward) {
        float y = directionY[walkSegment(k, forward)];
        return forward ? y : -y;
    }

    // The left side of the walk: offset by the half width on the left of each segment, joined at each point
    private void side(boolean forward) {
        if (closed) {
            for (int k = 0; k < count; k++)
                join(walkPoint(k, forward), (k - 1 + count) % count, k, forward);
            return;
        }
        int last = count - 2;
        int start = walkPoint(0, forward);
        add(pointX[start], pointY[start], -walkDirectionY(0, forward), walkDirectionX(0, forward));
        for (int k = 1; k < count - 1; k++)
            join(walkPoint(k, forward), k - 1, k, forward);
        int end = walkPoint(count - 1, forward);
        add(pointX[end], pointY[end], -walkDirectionY(last, forward), walkDirectionX(last, forward));
    }

    // The point at base + (ox, oy) * half width
    private void add(float baseX, float baseY, float ox, float oy) {
        outline.addPoint(baseX + ox * halfWidth, baseY + oy * halfWidth, false);
    }

    private void join(int point, int previous, int next, boolean forward) {
        float baseX = pointX[point], baseY = pointY[point];
        float d1x = walkDirectionX(previous, forward), d1y = walkDirectionY(previous, forward);
        float d2x = walkDirectionX(next, forward), d2y = walkDirectionY(next, forward);
        float n1x = -d1y, n1y = d1x;
        float n2x = -d2y, n2y = d2x;
        float cross = d1x * d2y - d1y * d2x;
        float dot = d1x * d2x + d1y * d2y;

        if (Math.abs(cross) < STRAIGHT && dot > 0) {
            // Straight on: one point on the mean normal
            float sumX = n1x + n2x, sumY = n1y + n2y;
            float inverse = 1f / (float) Math.sqrt(sumX * sumX + sumY * sumY);
            add(baseX, baseY, sumX * inverse, sumY * inverse);
            return;
        }
        if (Math.abs(cross) < STRAIGHT) {
            // U-turn: a half disk beyond the point with the round join or at a smooth point, else flat
            add(baseX, baseY, n1x, n1y);
            if (join == EStrokeJoin.ROUND || pointSmooth[point])
                arc(baseX, baseY, n1x, n1y, d1x, d1y, Math.PI);
            add(baseX, baseY, n2x, n2y);
            return;
        }

        float sumX = n1x + n2x, sumY = n1y + n2y;
        float inverse = 1f / (float) Math.sqrt(sumX * sumX + sumY * sumY);
        float bisectorX = sumX * inverse, bisectorY = sumY * inverse;
        float cosHalf = Math.max(bisectorX * n1x + bisectorY * n1y, 1e-6f);
        float tanHalf = (float) Math.sqrt(Math.max(1 - cosHalf * cosHalf, 0f)) / cosHalf;

        if (cross > 0) {
            // Turning left: the left side is the inner one
            float innerLimit = 0.5f * Math.min(length[walkSegment(previous, forward)],
                    length[walkSegment(next, forward)]) / Math.max(tanHalf, 1e-6f);
            if (halfWidth <= innerLimit) {
                add(baseX, baseY, bisectorX / cosHalf, bisectorY / cosHalf);
            } else {
                add(baseX, baseY, n1x, n1y);
                outline.addPoint(baseX, baseY, false);
                add(baseX, baseY, n2x, n2y);
            }
            return;
        }

        // Turning right: the left side is the outer one
        EStrokeJoin used;
        if (pointSmooth[point])
            used = cosHalf >= SMOOTH_MITER_COS_HALF ? EStrokeJoin.MITER : EStrokeJoin.ROUND;
        else if (join == EStrokeJoin.MITER && 1f / cosHalf > miterLimit)
            used = EStrokeJoin.BEVEL;
        else
            used = join;
        add(baseX, baseY, n1x, n1y);
        switch (used) {
            case MITER:
                add(baseX, baseY, bisectorX / cosHalf, bisectorY / cosHalf);
                break;
            case ROUND:
                double angle = Math.acos(Math.max(-1f, Math.min(1f, n1x * n2x + n1y * n2y)));
                // From n1 toward n2, clockwise (turning right): toward -d1
                arc(baseX, baseY, n1x, n1y, d1x, d1y, angle);
                break;
            case BEVEL:
                break;
            default:
                throw new IllegalStateException("Unknown join " + used);
        }
        add(baseX, baseY, n2x, n2y);
    }

    /*
     * The outer side of a closed convex subpath whose stroke covers all it encloses (a dot with a thick outline): 1
     * for the left side of the walk forward, -1 for the one of the walk back, 0 for any other subpath. The outer side
     * alone then bounds the stroke. The inner one, thrown across the shape, would only cross itself around its center
     * at every pair of its points. Covered when the half width reaches the radius of the largest circle inside, which
     * is at most twice the area over the perimeter for a convex polygon (exactly that for a circle).
     */
    private int coveredSide() {
        double area = 0, perimeter = 0;
        for (int i = 0; i < count; i++) {
            int next = (i + 1) % count;
            // From the first point: exact enough far from the origin
            area += ((double) pointX[i] - pointX[0]) * ((double) pointY[next] - pointY[0])
                    - ((double) pointX[next] - pointX[0]) * ((double) pointY[i] - pointY[0]);
            perimeter += length[i];
        }
        if (area == 0 || halfWidth * perimeter < Math.abs(area))
            return 0;

        // Convex: every turn to the same side, one turn in all (a star that crosses itself makes two)
        double turn = 0;
        for (int i = 0; i < count; i++) {
            int previous = (i - 1 + count) % count;
            float cross = directionX[previous] * directionY[i] - directionY[previous] * directionX[i];
            float dot = directionX[previous] * directionX[i] + directionY[previous] * directionY[i];
            if (Math.abs(cross) < STRAIGHT) {
                if (dot > 0)
                    continue;
                return 0;
            }
            if (cross * area < 0)
                return 0;
            turn += Math.atan2(cross, dot);
        }
        if (Math.abs(turn) > 3 * Math.PI)
            return 0;
        // Turning right, the left side is the outer one
        return area < 0 ? 1 : -1;
    }

    // The points strictly inside the arc around base from the direction (fromX, fromY) turning toward (towardX,
    // towardY) by the sweep, in steps of ROUND_STEP at most (as the fans of Stroker)
    private void arc(float baseX, float baseY, float fromX, float fromY, float towardX, float towardY, double sweep) {
        int steps = Math.max(1, (int) Math.ceil(sweep / ROUND_STEP));
        for (int step = 1; step < steps; step++) {
            double t = sweep * step / steps;
            add(baseX, baseY, (float) (fromX * Math.cos(t) + towardX * Math.sin(t)),
                    (float) (fromY * Math.cos(t) + towardY * Math.sin(t)));
        }
    }

    // The cap at the end of the walk, from its left side to its right side
    private void cap(boolean forward, EStrokeCap cap) {
        int last = count - 2;
        int end = walkPoint(count - 1, forward);
        float baseX = pointX[end], baseY = pointY[end];
        float dx = walkDirectionX(last, forward), dy = walkDirectionY(last, forward);
        float nx = -dy, ny = dx;
        switch (cap) {
            case BUTT:
                break;
            case SQUARE:
                add(baseX, baseY, nx + dx, ny + dy);
                add(baseX, baseY, -nx + dx, -ny + dy);
                break;
            case ROUND:
                arc(baseX, baseY, nx, ny, dx, dy, Math.PI);
                break;
            default:
                throw new IllegalStateException("Unknown cap " + cap);
        }
    }
}
