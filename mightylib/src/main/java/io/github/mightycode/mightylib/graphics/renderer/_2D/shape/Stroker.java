package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.graphics.path.Polylines;
import org.apiguardian.api.API;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * Turns a polyline into the triangles of its stroke, independent of the width (StrokeGeometry): one quad per segment,
 * the joins on the outer side of each turn (miter, bevel or round fan) without covering the quads, the inner side
 * closed at the meeting point of the inner edges, the caps at the ends of an open line. Pure Java, without GL: used by
 * PolylineRenderer, ArrowRenderer and PolygonRenderer, and by any renderer of paths.
 * <p>
 * Repeated points are ignored; a turn back on the same line (U-turn) gets a round fan with the round join, nothing
 * with the others; the meeting point of the inner edges of a join is used while it lies within half the shorter of its
 * segments, beyond which each segment ends square at the join (the two then overlap a little, without a gap). A miter
 * longer than miterLimit times the width becomes a bevel (like SVG).
 * <p>
 * A smooth point (inside a flattened curve, {@link Polylines#isSmooth(int)}) follows the curve whatever the join asked:
 * a miter for a small turn, a round join for a sharper one (a tight curve or a cusp), never a bevel nor a long miter.
 * A dot ({@link Polylines#isDot(int)}) has its two caps alone, nothing when they are flat.
 * Several polylines go into one geometry through a {@link StrokeGeometry.Builder}, without allocating per point.
 */
@API(status = EXPERIMENTAL)
public final class Stroker {
    public static final float DEFAULT_MITER_LIMIT = 4f;
    // Angle of a step of the round joins and caps: the arc is off by 0.5 % of the half width at most
    static final double ROUND_STEP = Math.PI / 16;
    // A smooth point turning by less than a step of the round joins gets a miter (as close to the arc as a step)
    private static final float SMOOTH_MITER_COS_HALF = (float) Math.cos(ROUND_STEP / 2);
    // Points closer than this are the same one
    private static final float SAME_POINT = 1e-5f;
    // Below this sine, two segments are on the same line (straight on or U-turn)
    private static final float STRAIGHT = 1e-4f;

    private static final float INTERIOR_WIDTH = 0f;
    private static final float INTERIOR_FRINGE = -1f;

    private Stroker() {}

    /**
     * The stroke of the polyline (at least two different points, else an empty geometry); closed: the last point is
     * joined to the first one, no cap.
     */
    public static StrokeGeometry stroke(List<Vector2f> points, boolean closed, EStrokeJoin join, EStrokeCap cap,
                                        float miterLimit) {
        return stroke(points, closed, join, cap, cap, miterLimit);
    }

    /**
     * The stroke of an open polyline with a cap of its own at each end (an arrow ends flat under its head); closed:
     * no cap, as stroke.
     */
    public static StrokeGeometry stroke(List<Vector2f> points, boolean closed, EStrokeJoin join, EStrokeCap startCap,
                                        EStrokeCap endCap, float miterLimit) {
        if (points == null)
            throw new IllegalArgumentException("The points, the join and the caps of a stroke can't be null");
        checkStyle(join, startCap, endCap);
        StrokeGeometry.Builder builder = new StrokeGeometry.Builder();
        builder.ensurePoints(points.size() + 1);
        int count = 0;
        for (Vector2f point : points)
            count = addPoint(builder, count, point.x, point.y, false, 0);
        count = closeLoop(builder, count, closed);
        measure(builder, count);
        strokeClean(builder, count, closed, join, startCap, endCap, miterLimit);
        return builder.build();
    }

    /**
     * Adds the stroke of a polyline to {@code into}: {@code count} points from point {@code start} of
     * {@code coordinates} (x then y of each point). The distances of its vertices start at 0 on its first point.
     *
     * @param smooth     the points inside a curve (indexed like the points: {@code smooth[start]} for the first one),
     *                   or {@code null} when none is
     * @param closed     the last point is joined to the first one, no cap
     * @param startCap   cap of the first point of an open polyline
     * @param endCap     cap of the last point of an open polyline
     */
    public static void stroke(float[] coordinates, boolean[] smooth, int start, int count, boolean closed,
                              EStrokeJoin join, EStrokeCap startCap, EStrokeCap endCap, float miterLimit,
                              StrokeGeometry.Builder into) {
        if (coordinates == null || into == null)
            throw new IllegalArgumentException("The coordinates and the builder of a stroke can't be null");
        checkStyle(join, startCap, endCap);
        if (start < 0 || count < 0 || (start + count) * 2 > coordinates.length
                || (smooth != null && start + count > smooth.length))
            throw new IndexOutOfBoundsException("Points " + start + " to " + (start + count) + " out of the arrays");
        into.ensurePoints(count + 1);
        int clean = 0;
        for (int i = start; i < start + count; i++)
            clean = addPoint(into, clean, coordinates[i * 2], coordinates[i * 2 + 1], smooth != null && smooth[i], 0);
        clean = closeLoop(into, clean, closed);
        measure(into, clean);
        strokeClean(into, clean, closed, join, startCap, endCap, miterLimit);
    }

    /**
     * Adds the stroke of every subpath of the polylines to {@code into}, each closed or open as its subpath, with the
     * smooth points and the distances of the polylines.
     *
     * @param startCap   cap of the first point of each open subpath
     * @param endCap     cap of the last point of each open subpath
     */
    public static void stroke(Polylines polylines, EStrokeJoin join, EStrokeCap startCap, EStrokeCap endCap,
                              float miterLimit, StrokeGeometry.Builder into) {
        if (polylines == null || into == null)
            throw new IllegalArgumentException("The polylines and the builder of a stroke can't be null");
        checkStyle(join, startCap, endCap);
        for (int subpath = 0; subpath < polylines.subpathCount(); subpath++) {
            int first = polylines.start(subpath);
            int count = polylines.pointCount(subpath);
            boolean closed = polylines.isClosed(subpath);
            into.ensurePoints(count + 1);
            int clean = 0;
            if (polylines.isDot(subpath)) {
                clean = addPoint(into, clean, polylines.x(first), polylines.y(first), false,
                        polylines.distance(first));
                new Line(into, clean, false, join, startCap, endCap, miterLimit)
                        .buildDot(polylines.directionX(subpath), polylines.directionY(subpath));
                continue;
            }
            for (int i = first; i < first + count; i++)
                clean = addPoint(into, clean, polylines.x(i), polylines.y(i), polylines.isSmooth(i),
                        polylines.distance(i));
            clean = closeLoop(into, clean, closed);
            strokeClean(into, clean, closed, join, startCap, endCap, miterLimit);
        }
    }

    /**
     * Adds to {@code into} the fringe of anti-aliasing of a fill: along each closed subpath of its outline (the filled
     * area on the left of its edges, as {@link io.github.mightycode.mightylib.graphics.path.FillGeometry#outline()}
     * gives it), a band of the width of the fringe on the outside. Its vertices on the edge have the side 0 and no
     * extrusion, the outer ones the side -1 and an extrusion by the fringe only (the half width is not used): two
     * vertices per point, the outer one at the miter, a bevel past {@code miterLimit}, and on the concave side of a
     * corner the meeting point of the two edges while it lies within half the shorter one, else the corner of each
     * edge (a negative limit, {@link StrokeGeometry}). Open subpaths and subpaths of fewer than three points are
     * skipped.
     */
    public static void fringe(Polylines outline, float miterLimit, StrokeGeometry.Builder into) {
        if (outline == null || into == null)
            throw new IllegalArgumentException("The outline and the builder of a fringe can't be null");
        for (int subpath = 0; subpath < outline.subpathCount(); subpath++) {
            if (!outline.isClosed(subpath))
                continue;
            int first = outline.start(subpath);
            int count = outline.pointCount(subpath);
            into.ensurePoints(count + 1);
            int clean = 0;
            for (int i = first; i < first + count; i++)
                clean = addPoint(into, clean, outline.x(i), outline.y(i), false, 0f);
            clean = closeLoop(into, clean, true);
            if (clean >= 3)
                fringeRing(into, clean, miterLimit);
        }
    }

    // The fringe of the closed ring of count cleaned points held by the scratch of the builder
    private static void fringeRing(StrokeGeometry.Builder b, int count, float miterLimit) {
        b.distance = 0f;
        for (int i = 0; i < count; ++i) {
            int next = (i + 1) % count;
            float edgeX = b.pointX[next] - b.pointX[i];
            float edgeY = b.pointY[next] - b.pointY[i];
            float length = (float) Math.sqrt(edgeX * edgeX + edgeY * edgeY);
            b.segmentLength[i] = length;
            b.directionX[i] = edgeX / length;
            b.directionY[i] = edgeY / length;
        }
        // startLeft / endLeft: the outer vertex of each edge at its start and its end; startRight: the vertex on the
        // edge at each point
        for (int j = 0; j < count; ++j) {
            float baseX = b.pointX[j], baseY = b.pointY[j];
            int previous = (j - 1 + count) % count;
            b.startRight[j] = b.vertex(baseX, baseY, 0f, 0f, 0f, 0f, 0f, INTERIOR_WIDTH, INTERIOR_FRINGE,
                    StrokeGeometry.NO_LIMIT);
            float d1x = b.directionX[previous], d1y = b.directionY[previous];
            float d2x = b.directionX[j], d2y = b.directionY[j];
            // The outside is on the right of the edges
            float r1x = d1y, r1y = -d1x, r2x = d2y, r2y = -d2x;
            float cross = d1x * d2y - d1y * d2x;
            float dot = d1x * d2x + d1y * d2y;
            if (Math.abs(cross) < STRAIGHT) {
                if (dot > 0) {
                    int outer = fringeVertex(b, baseX, baseY, r1x + r2x, r1y + r2y, true);
                    b.endLeft[previous] = outer;
                    b.startLeft[j] = outer;
                } else {
                    // A spike back on itself: each edge ends flat on the point
                    b.endLeft[previous] = fringeVertex(b, baseX, baseY, r1x, r1y, false);
                    b.startLeft[j] = fringeVertex(b, baseX, baseY, r2x, r2y, false);
                }
                continue;
            }
            float sumX = r1x + r2x, sumY = r1y + r2y;
            float inverse = 1f / (float) Math.sqrt(sumX * sumX + sumY * sumY);
            float bisectorX = sumX * inverse, bisectorY = sumY * inverse;
            float cosHalf = Math.max(bisectorX * r1x + bisectorY * r1y, 1e-6f);
            float miterX = bisectorX / cosHalf, miterY = bisectorY / cosHalf;
            if (cross > 0) {
                // Turning left: the outside of the turn, a miter or past the limit a bevel
                if (1f / cosHalf > miterLimit) {
                    int a = fringeVertex(b, baseX, baseY, r1x, r1y, false);
                    int c = fringeVertex(b, baseX, baseY, r2x, r2y, false);
                    b.triangle(b.startRight[j], a, c);
                    b.endLeft[previous] = a;
                    b.startLeft[j] = c;
                } else {
                    int outer = b.vertex(baseX, baseY, miterX, miterY, 0f, 0f, -1f, INTERIOR_WIDTH, INTERIOR_FRINGE,
                            StrokeGeometry.NO_LIMIT);
                    b.endLeft[previous] = outer;
                    b.startLeft[j] = outer;
                }
            } else {
                // Turning right: the inside of the turn, the meeting point of the edges up to half the shorter one
                float tanHalf = (float) Math.sqrt(Math.max(1 - cosHalf * cosHalf, 0f)) / cosHalf;
                float limit = 0.5f * Math.min(b.segmentLength[previous], b.segmentLength[j])
                        / Math.max(tanHalf, 1e-6f);
                b.endLeft[previous] = b.vertex(baseX, baseY, miterX, miterY, r1x, r1y, -1f, INTERIOR_WIDTH,
                        INTERIOR_FRINGE, -limit);
                b.startLeft[j] = b.vertex(baseX, baseY, miterX, miterY, r2x, r2y, -1f, INTERIOR_WIDTH,
                        INTERIOR_FRINGE, -limit);
            }
        }
        for (int i = 0; i < count; ++i) {
            int next = (i + 1) % count;
            b.triangle(b.startRight[i], b.startLeft[i], b.endLeft[i]);
            b.triangle(b.startRight[i], b.endLeft[i], b.startRight[next]);
        }
    }

    // An outer vertex of a fringe extruded along (x, y), normalized first when asked
    private static int fringeVertex(StrokeGeometry.Builder b, float baseX, float baseY, float x, float y,
                                    boolean normalize) {
        if (normalize) {
            float inverse = 1f / (float) Math.sqrt(x * x + y * y);
            x *= inverse;
            y *= inverse;
        }
        return b.vertex(baseX, baseY, x, y, 0f, 0f, -1f, INTERIOR_WIDTH, INTERIOR_FRINGE, StrokeGeometry.NO_LIMIT);
    }

    // Without the repeated points (consecutive ones, and the last one equal to the first of a closed line)
    static List<Vector2f> cleanPoints(List<Vector2f> points, boolean closed) {
        List<Vector2f> clean = new ArrayList<>();
        for (Vector2f point : points) {
            if (clean.isEmpty() || clean.get(clean.size() - 1).distance(point) > SAME_POINT)
                clean.add(new Vector2f(point));
        }

        if (closed) {
            while (clean.size() > 1 && clean.get(clean.size() - 1).distance(clean.get(0)) <= SAME_POINT)
                clean.remove(clean.size() - 1);
        }

        return clean;
    }

    private static void checkStyle(EStrokeJoin join, EStrokeCap startCap, EStrokeCap endCap) {
        if (join == null || startCap == null || endCap == null)
            throw new IllegalArgumentException("The points, the join and the caps of a stroke can't be null");
    }

    private static float distance(float x0, float y0, float x1, float y1) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    // Adds a point to the scratch of the builder unless it repeats the last one (which then stays smooth only if
    // both are); the new count
    private static int addPoint(StrokeGeometry.Builder b, int count, float x, float y, boolean smooth,
                                float distance) {
        if (count > 0 && distance(b.pointX[count - 1], b.pointY[count - 1], x, y) <= SAME_POINT) {
            b.pointSmooth[count - 1] &= smooth;
            return count;
        }
        b.pointX[count] = x;
        b.pointY[count] = y;
        b.pointSmooth[count] = smooth;
        b.pointDistance[count] = distance;
        return count + 1;
    }

    // Drops the last points of a closed line equal to its first one; the new count
    private static int closeLoop(StrokeGeometry.Builder b, int count, boolean closed) {
        if (!closed)
            return count;
        while (count > 1 && distance(b.pointX[count - 1], b.pointY[count - 1], b.pointX[0], b.pointY[0])
                <= SAME_POINT) {
            b.pointSmooth[0] &= b.pointSmooth[count - 1];
            count--;
        }
        return count;
    }

    // Distances of the points along the line from its first point
    private static void measure(StrokeGeometry.Builder b, int count) {
        double along = 0;
        for (int i = 0; i < count; i++) {
            if (i > 0)
                along += Math.hypot(b.pointX[i] - b.pointX[i - 1], b.pointY[i] - b.pointY[i - 1]);
            b.pointDistance[i] = (float) along;
        }
    }

    // The stroke of the count cleaned points held by the scratch of the builder
    private static void strokeClean(StrokeGeometry.Builder b, int count, boolean closed, EStrokeJoin join,
                                    EStrokeCap startCap, EStrokeCap endCap, float miterLimit) {
        if (count < 2)
            return;
        new Line(b, count, closed && count >= 3, join, startCap, endCap, miterLimit).build();
    }

    // The stroke of one polyline: its points and segments are in the scratch arrays of the builder
    private static final class Line {
        private final StrokeGeometry.Builder b;
        private final int count;
        private final boolean loop;
        private final EStrokeJoin join;
        private final EStrokeCap startCap;
        private final EStrokeCap endCap;
        private final float miterLimit;
        private final int segmentCount;

        Line(StrokeGeometry.Builder b, int count, boolean loop, EStrokeJoin join, EStrokeCap startCap,
             EStrokeCap endCap, float miterLimit) {
            this.b = b;
            this.count = count;
            this.loop = loop;
            this.join = join;
            this.startCap = startCap;
            this.endCap = endCap;
            this.miterLimit = miterLimit;
            segmentCount = loop ? count : count - 1;

            for (int i = 0; i < segmentCount; ++i) {
                int next = (i + 1) % count;
                float edgeX = b.pointX[next] - b.pointX[i];
                float edgeY = b.pointY[next] - b.pointY[i];
                float length = (float) Math.sqrt(edgeX * edgeX + edgeY * edgeY);
                float inverse = 1f / length;
                b.segmentLength[i] = length;
                b.directionX[i] = edgeX * inverse;
                b.directionY[i] = edgeY * inverse;
            }
        }

        void build() {
            for (int j = 0; j < count; ++j) {
                b.distance = b.pointDistance[j];
                if (!loop && j == 0)
                    cap(0, true);
                else if (!loop && j == count - 1)
                    cap(segmentCount - 1, false);
                else
                    join(j, (j - 1 + segmentCount) % segmentCount, j % segmentCount);
            }

            for (int i = 0; i < segmentCount; ++i) {
                int startLeft = b.startLeft[i];
                int startRight = b.startRight[i];
                int endLeft = b.endLeft[i];
                int endRight = b.endRight[i];
                b.triangle(startLeft, startRight, endRight);
                b.triangle(startLeft, endRight, endLeft);
            }
        }

        // The caps of a line of one point, back to back along the direction: no segment between them
        void buildDot(float directionX, float directionY) {
            b.directionX[0] = directionX;
            b.directionY[0] = directionY;
            b.distance = b.pointDistance[0];
            if (startCap != EStrokeCap.BUTT)
                cap(0, true);
            if (endCap != EStrokeCap.BUTT)
                cap(0, false);
        }

        private void cap(int segment, boolean atStart) {
            int point = atStart ? 0 : count - 1;
            float baseX = b.pointX[point];
            float baseY = b.pointY[point];
            float normalX = -b.directionY[segment];
            float normalY = b.directionX[segment];
            float outwardX = atStart ? -b.directionX[segment] : b.directionX[segment];
            float outwardY = atStart ? -b.directionY[segment] : b.directionY[segment];

            int left = vertex(baseX, baseY, normalX, normalY, 1f, StrokeGeometry.NO_LIMIT);
            int right = vertex(baseX, baseY, -normalX, -normalY, -1f, StrokeGeometry.NO_LIMIT);
            if (atStart) {
                b.startLeft[segment] = left;
                b.startRight[segment] = right;
            } else {
                b.endLeft[segment] = left;
                b.endRight[segment] = right;
            }

            EStrokeCap cap = atStart ? startCap : endCap;
            switch (cap) {
                case ROUND:
                    // Half disk from the left edge through the outward direction to the right edge
                    fan(baseX, baseY, normalX, normalY, outwardX, outwardY, Math.PI, 1f);
                    break;
                case BUTT:
                case SQUARE:
                    flatCap(baseX, baseY, normalX, normalY, outwardX, outwardY, cap == EStrokeCap.SQUARE);
                    break;
                default:
                    throw new IllegalStateException("Unknown cap " + cap);
            }
        }

        // The end piece of a butt (one fringe long) or square (half width and one fringe long) cap, faded along
        private void flatCap(float baseX, float baseY, float normalX, float normalY, float outwardX, float outwardY,
                             boolean square) {
            float extension = square ? 1f : 0f;
            float innerWidth = -extension;
            float innerFringe = -0.5f;
            float outerWidth = 0f;
            float outerFringe = 0.5f;

            int innerLeft = b.vertex(baseX, baseY, normalX, normalY, 0f, 0f, 1f, innerWidth, innerFringe,
                    StrokeGeometry.NO_LIMIT);
            int innerRight = b.vertex(baseX, baseY, -normalX, -normalY, 0f, 0f, -1f, innerWidth, innerFringe,
                    StrokeGeometry.NO_LIMIT);
            int outerLeft;
            int outerRight;
            if (square) {
                outerLeft = b.vertex(baseX, baseY, normalX + outwardX, normalY + outwardY, 0f, 0f, 1f, outerWidth,
                        outerFringe, StrokeGeometry.NO_LIMIT);
                outerRight = b.vertex(baseX, baseY, -normalX + outwardX, -normalY + outwardY, 0f, 0f, -1f,
                        outerWidth, outerFringe, StrokeGeometry.NO_LIMIT);
            } else {
                outerLeft = b.vertex(baseX, baseY, normalX, normalY, outwardX, outwardY, 1f, outerWidth, outerFringe,
                        StrokeGeometry.NO_LIMIT);
                outerRight = b.vertex(baseX, baseY, -normalX, -normalY, outwardX, outwardY, -1f, outerWidth,
                        outerFringe, StrokeGeometry.NO_LIMIT);
            }

            b.triangle(innerLeft, innerRight, outerRight);
            b.triangle(innerLeft, outerRight, outerLeft);
        }

        private void join(int pointIndex, int previous, int next) {
            float baseX = b.pointX[pointIndex];
            float baseY = b.pointY[pointIndex];
            boolean smooth = b.pointSmooth[pointIndex];
            float d1x = b.directionX[previous];
            float d1y = b.directionY[previous];
            float d2x = b.directionX[next];
            float d2y = b.directionY[next];
            float n1x = -d1y;
            float n1y = d1x;
            float n2x = -d2y;
            float n2y = d2x;
            float cross = d1x * d2y - d1y * d2x;
            float dot = d1x * d2x + d1y * d2y;

            if (Math.abs(cross) < STRAIGHT && dot > 0) {
                // Straight on: the two segments share their vertices
                float sumX = n1x + n2x;
                float sumY = n1y + n2y;
                float inverse = 1f / (float) Math.sqrt(sumX * sumX + sumY * sumY);
                float normalX = sumX * inverse;
                float normalY = sumY * inverse;
                int left = vertex(baseX, baseY, normalX, normalY, 1f, StrokeGeometry.NO_LIMIT);
                int right = vertex(baseX, baseY, -normalX, -normalY, -1f, StrokeGeometry.NO_LIMIT);
                b.endLeft[previous] = left;
                b.endRight[previous] = right;
                b.startLeft[next] = left;
                b.startRight[next] = right;
                return;
            }

            if (Math.abs(cross) < STRAIGHT) {
                // U-turn: each segment ends square on the point, a half disk beyond it with the round join (always
                // at a cusp of a curve)
                b.endLeft[previous] = vertex(baseX, baseY, n1x, n1y, 1f, StrokeGeometry.NO_LIMIT);
                b.endRight[previous] = vertex(baseX, baseY, -n1x, -n1y, -1f, StrokeGeometry.NO_LIMIT);
                b.startLeft[next] = vertex(baseX, baseY, n2x, n2y, 1f, StrokeGeometry.NO_LIMIT);
                b.startRight[next] = vertex(baseX, baseY, -n2x, -n2y, -1f, StrokeGeometry.NO_LIMIT);
                if (join == EStrokeJoin.ROUND || smooth)
                    fan(baseX, baseY, n1x, n1y, d1x, d1y, Math.PI, 1f);
                return;
            }

            // The inner side is the one the line turns to
            float innerSide = cross > 0 ? 1f : -1f;
            float outerSide = -innerSide;

            float sumX = n1x + n2x;
            float sumY = n1y + n2y;
            float inverse = 1f / (float) Math.sqrt(sumX * sumX + sumY * sumY);
            float bisectorX = sumX * inverse;
            float bisectorY = sumY * inverse;
            float cosHalf = Math.max(bisectorX * n1x + bisectorY * n1y, 1e-6f);
            float tanHalf = (float) Math.sqrt(Math.max(1 - cosHalf * cosHalf, 0f)) / cosHalf;
            float inverseCos = 1f / cosHalf;
            float miterX = bisectorX * inverseCos;
            float miterY = bisectorY * inverseCos;

            // Meeting point of the inner edges, shared by the two segments while it lies within half of the shorter
            // one. Past that limit (a negative limit, StrokeGeometry), the inner vertex of each segment is the corner
            // of its own rectangle: the short segment does not fold back, the long one keeps its whole width (no
            // notch along it, as at a dash cut just beside a vertex or across a sharp corner), the two rectangles and
            // the outer join make the stroke, overlapping a little; the triangles below are then flat
            float innerLimit = 0.5f * Math.min(b.segmentLength[previous], b.segmentLength[next])
                    / Math.max(tanHalf, 1e-6f);
            int innerPrevious = innerVertex(baseX, baseY, innerSide * miterX, innerSide * miterY, innerSide * n1x,
                    innerSide * n1y, innerSide, innerLimit);
            int innerNext = innerVertex(baseX, baseY, innerSide * miterX, innerSide * miterY, innerSide * n2x,
                    innerSide * n2y, innerSide, innerLimit);
            int outerPrevious = vertex(baseX, baseY, outerSide * n1x, outerSide * n1y, outerSide,
                    StrokeGeometry.NO_LIMIT);
            int outerNext = vertex(baseX, baseY, outerSide * n2x, outerSide * n2y, outerSide,
                    StrokeGeometry.NO_LIMIT);
            int center = vertex(baseX, baseY, 0f, 0f, 0f, StrokeGeometry.NO_LIMIT);

            if (innerSide > 0) {
                b.endLeft[previous] = innerPrevious;
                b.endRight[previous] = outerPrevious;
                b.startLeft[next] = innerNext;
                b.startRight[next] = outerNext;
            } else {
                b.endLeft[previous] = outerPrevious;
                b.endRight[previous] = innerPrevious;
                b.startLeft[next] = outerNext;
                b.startRight[next] = innerNext;
            }

            // Between the ends of the two quads, down to the inner point
            b.triangle(innerPrevious, outerPrevious, center);
            b.triangle(innerNext, center, outerNext);

            EStrokeJoin used;
            if (smooth)
                used = cosHalf >= SMOOTH_MITER_COS_HALF ? EStrokeJoin.MITER : EStrokeJoin.ROUND;
            else if (join == EStrokeJoin.MITER && 1f / cosHalf > miterLimit)
                used = EStrokeJoin.BEVEL;
            else
                used = join;

            switch (used) {
                case MITER:
                    int tip = vertex(baseX, baseY, outerSide * miterX, outerSide * miterY, outerSide,
                            StrokeGeometry.NO_LIMIT);
                    b.triangle(center, outerPrevious, tip);
                    b.triangle(center, tip, outerNext);
                    break;
                case BEVEL:
                    b.triangle(center, outerPrevious, outerNext);
                    break;
                case ROUND:
                    roundJoin(baseX, baseY, center, outerPrevious, outerNext, n1x, n1y, n2x, n2y, outerSide, cross);
                    break;
                default:
                    throw new IllegalStateException("Unknown join " + used);
            }
        }

        // Fan around the point from the outer edge of the previous segment to the one of the next, the short way
        private void roundJoin(float baseX, float baseY, int center, int first, int last, float n1x, float n1y,
                               float n2x, float n2y, float outerSide, float cross) {
            double angle = Math.acos(Math.max(-1f, Math.min(1f, n1x * n2x + n1y * n2y)));
            int steps = Math.max(1, (int) Math.ceil(angle / ROUND_STEP));
            double turn = Math.signum(cross);
            float startX = outerSide * n1x;
            float startY = outerSide * n1y;

            int previous = first;
            for (int step = 1; step < steps; ++step) {
                double t = turn * angle * step / steps;
                float x = (float) (startX * Math.cos(t) - startY * Math.sin(t));
                float y = (float) (startX * Math.sin(t) + startY * Math.cos(t));
                int current = vertex(baseX, baseY, x, y, outerSide, StrokeGeometry.NO_LIMIT);
                b.triangle(center, previous, current);
                previous = current;
            }
            b.triangle(center, previous, last);
        }

        // Half disk (sweep pi) or part of a disk around base: from the direction from through toward, its own vertices
        private void fan(float baseX, float baseY, float fromX, float fromY, float towardX, float towardY,
                         double sweep, float side) {
            int steps = Math.max(1, (int) Math.ceil(sweep / ROUND_STEP));
            int center = vertex(baseX, baseY, 0f, 0f, 0f, StrokeGeometry.NO_LIMIT);
            int previous = -1;
            for (int step = 0; step <= steps; ++step) {
                double t = sweep * step / steps;
                float x = (float) (fromX * Math.cos(t) + towardX * Math.sin(t));
                float y = (float) (fromY * Math.cos(t) + towardY * Math.sin(t));
                int current = vertex(baseX, baseY, x, y, side, StrokeGeometry.NO_LIMIT);
                if (previous >= 0)
                    b.triangle(center, previous, current);
                previous = current;
            }
        }

        // The inner vertex of a segment at a join: the meeting point up to the limit, else the corner of the segment
        private int innerVertex(float baseX, float baseY, float meetingX, float meetingY, float cornerX, float cornerY,
                                float side, float limit) {
            return b.vertex(baseX, baseY, meetingX, meetingY, cornerX, cornerY, side, INTERIOR_WIDTH, INTERIOR_FRINGE,
                    -limit);
        }

        private int vertex(float baseX, float baseY, float extrusionX, float extrusionY, float side, float limit) {
            return b.vertex(baseX, baseY, extrusionX, extrusionY, 0f, 0f, side, INTERIOR_WIDTH, INTERIOR_FRINGE,
                    limit);
        }
    }
}
