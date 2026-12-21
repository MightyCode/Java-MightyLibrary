package io.github.mightycode.mightylib.physics.route;

import java.util.Arrays;

/**
 * A path through points, in units of the game, followed by a {@link RouteFollower}. Immutable: built once by
 * {@link #builder()} or {@link #of(float...)}, then shared by any number of followers.
 *
 * <p>Each point may carry its own pause and its own speed up to the next point ({@code NaN}: the value of the
 * follower). A closed route goes back from its last point to its first by one more segment. A
 * {@link ERouteShape#SMOOTH} route is cut into a fine polyline when built; its points keep their index, so pauses and
 * arrivals stay on them.
 */
public final class Route {
    // Largest number of pieces of one segment of a smooth route
    private static final int MAX_PIECES = 256;
    // Default tolerance of a smooth route, as a fraction of the largest side of its bounding box
    private static final double DEFAULT_TOLERANCE = 0.001;

    private final float[] pointX;
    private final float[] pointY;
    private final float[] pointWait;
    private final float[] pointSpeed;
    private final boolean closed;
    private final ERouteShape shape;

    // The polyline followed: its vertices, the distance of each from the start, the vertex of each point
    private final float[] vertexX;
    private final float[] vertexY;
    private final double[] vertexDistance;
    private final int[] pointVertex;
    // Length of the straight segment from the last vertex back to the first (0 for a closed route)
    private final double closingLength;

    private Route(Builder builder) {
        int count = builder.count;
        pointX = Arrays.copyOf(builder.x, count);
        pointY = Arrays.copyOf(builder.y, count);
        pointWait = Arrays.copyOf(builder.wait, count);
        pointSpeed = Arrays.copyOf(builder.speed, count);
        closed = builder.closed && count > 1;
        shape = builder.shape;

        Polyline line = new Polyline(count * 2 + 1);
        pointVertex = new int[count];
        if (shape == ERouteShape.SMOOTH && count > 2) {
            double tolerance = builder.tolerance;
            if (Double.isNaN(tolerance))
                tolerance = defaultTolerance();
            buildSmooth(line, tolerance);
        } else {
            for (int i = 0; i < count; ++i) {
                pointVertex[i] = line.count;
                line.add(pointX[i], pointY[i]);
            }
            if (closed)
                line.add(pointX[0], pointY[0]);
        }
        vertexX = Arrays.copyOf(line.x, line.count);
        vertexY = Arrays.copyOf(line.y, line.count);
        vertexDistance = new double[line.count];
        for (int i = 1; i < line.count; ++i)
            vertexDistance[i] = vertexDistance[i - 1]
                    + Math.hypot(vertexX[i] - vertexX[i - 1], vertexY[i] - vertexY[i - 1]);
        int last = line.count - 1;
        closingLength = closed ? 0 : Math.hypot(vertexX[0] - vertexX[last], vertexY[0] - vertexY[last]);
    }

    /**
     * A linear open route through the points given as {@code x0, y0, x1, y1, ...}, in units.
     *
     * @throws IllegalArgumentException with no point or an odd number of values
     */
    public static Route of(float... xy) {
        if (xy.length == 0 || xy.length % 2 != 0)
            throw new IllegalArgumentException("A route needs pairs of coordinates, got " + xy.length + " values");
        Builder builder = builder();
        for (int i = 0; i < xy.length; i += 2)
            builder.point(xy[i], xy[i + 1]);
        return builder.build();
    }

    /** A builder of a linear open route, with no point yet. */
    public static Builder builder() {
        return new Builder();
    }

    /** Number of points given to the route (not the vertices of a smooth route). */
    public int pointCount() {
        return pointX.length;
    }

    /** X of the point {@code index} (from 0), in units. */
    public float pointX(int index) {
        return pointX[index];
    }

    /** Y of the point {@code index} (from 0), in units. */
    public float pointY(int index) {
        return pointY[index];
    }

    /** Pause at the point, in seconds; {@code NaN} = the pause of the follower. */
    public float pointWait(int index) {
        return pointWait[index];
    }

    /**
     * Speed from the point to the next one it goes to, in units per second; {@code NaN} = the speed of the follower.
     */
    public float pointSpeed(int index) {
        return pointSpeed[index];
    }

    /** Distance of the point from the start along the route, in units. */
    public float pointDistance(int index) {
        return (float) vertexDistance[pointVertex[index]];
    }

    /** Length of the route, in units (the closing segment of a closed route included). */
    public float length() {
        return (float) vertexDistance[vertexDistance.length - 1];
    }

    /** Whether the route goes back from its last point to its first. */
    public boolean isClosed() {
        return closed;
    }

    /** How the route links its points. */
    public ERouteShape shape() {
        return shape;
    }

    /**
     * Number of vertices of the polyline followed, to draw the route: the points of a linear route (the first again at
     * the end of a closed one), the fine cut of a smooth one.
     */
    public int vertexCount() {
        return vertexX.length;
    }

    /** X of a vertex of the polyline followed, in units. */
    public float vertexX(int index) {
        return vertexX[index];
    }

    /** Y of a vertex of the polyline followed, in units. */
    public float vertexY(int index) {
        return vertexY[index];
    }

    // Length of the path followed in a mode: an open route in a loop goes back to its first point by a straight segment
    double trackLength(boolean loop) {
        return vertexDistance[vertexDistance.length - 1] + (loop ? closingLength : 0);
    }

    double pointDistanceExact(int index) {
        return vertexDistance[pointVertex[index]];
    }

    // The segment of the distance followed in the way (index of its first vertex; vertexCount - 1 = the closing
    // segment of an open route in a loop): on a vertex, the segment just behind it in the way, -1 with one vertex
    int segmentAt(double distance, int way, boolean closing) {
        int last = vertexDistance.length - 1;
        int maxSegment = closing && closingLength > 0 ? last : last - 1;
        if (maxSegment < 0)
            return -1;
        int low = 0;
        int high = maxSegment;
        if (way > 0) {
            // The first segment whose end is at or after the distance
            while (low < high) {
                int middle = (low + high) >>> 1;
                if (segmentEnd(middle) >= distance)
                    high = middle;
                else
                    low = middle + 1;
            }
        } else {
            // The last segment whose start is at or before the distance
            while (low < high) {
                int middle = (low + high + 1) >>> 1;
                if (vertexDistance[middle] <= distance)
                    low = middle;
                else
                    high = middle - 1;
            }
        }
        return low;
    }

    private double segmentEnd(int segment) {
        int last = vertexDistance.length - 1;
        return segment >= last ? vertexDistance[last] + closingLength : vertexDistance[segment + 1];
    }

    // Writes the position at the distance (on the closing segment past the end of an open route in a loop) and the unit
    // direction of its segment in the way (see segmentAt) into out = {x, y, directionX, directionY}; the direction is
    // left as it is on a segment of length 0
    void sample(double distance, int way, boolean closing, float[] out) {
        int last = vertexDistance.length - 1;
        int segment = segmentAt(distance, way, closing);
        if (segment < 0) {
            out[0] = vertexX[0];
            out[1] = vertexY[0];
            return;
        }
        int end = segment >= last ? 0 : segment + 1;
        double startX = vertexX[segment];
        double startY = vertexY[segment];
        double endX = vertexX[end];
        double endY = vertexY[end];
        double length = segmentEnd(segment) - vertexDistance[segment];
        if (length <= 0) {
            out[0] = (float) startX;
            out[1] = (float) startY;
            return;
        }
        double t = Math.min(1, Math.max(0, (distance - vertexDistance[segment]) / length));
        out[0] = (float) (startX + (endX - startX) * t);
        out[1] = (float) (startY + (endY - startY) * t);
        out[2] = (float) ((endX - startX) / length);
        out[3] = (float) ((endY - startY) / length);
    }

    private double defaultTolerance() {
        float minX = pointX[0];
        float maxX = minX;
        float minY = pointY[0];
        float maxY = minY;
        for (int i = 1; i < pointX.length; ++i) {
            minX = Math.min(minX, pointX[i]);
            maxX = Math.max(maxX, pointX[i]);
            minY = Math.min(minY, pointY[i]);
            maxY = Math.max(maxY, pointY[i]);
        }
        return Math.max(1e-6, Math.max(maxX - minX, maxY - minY) * DEFAULT_TOLERANCE);
    }

    // Centripetal Catmull-Rom through the points, each segment cut until every piece is within the tolerance of the
    // curve at its middle
    private void buildSmooth(Polyline line, double tolerance) {
        int count = pointX.length;
        int segments = closed ? count : count - 1;
        double[] p = new double[8];
        double[] middle = new double[2];
        double[] point = new double[2];
        for (int s = 0; s < segments; ++s) {
            pointVertex[s] = line.count;
            line.add(pointX[s], pointY[s]);
            controlPoints(s, p);
            if (Math.hypot(p[4] - p[2], p[5] - p[3]) < 1e-9)
                continue;
            int pieces = 1;
            while (pieces < MAX_PIECES && !withinTolerance(p, pieces, tolerance, middle, point))
                pieces *= 2;
            for (int k = 1; k < pieces; ++k) {
                evaluate(p, (double) k / pieces, point);
                line.add((float) point[0], (float) point[1]);
            }
        }
        if (closed) {
            line.add(pointX[0], pointY[0]);
        } else {
            pointVertex[count - 1] = line.count;
            line.add(pointX[count - 1], pointY[count - 1]);
        }
    }

    // The four control points of the segment s to s + 1: wrapped on a closed route, mirrored at the ends of an open
    // one
    private void controlPoints(int s, double[] p) {
        int count = pointX.length;
        for (int k = 0; k < 4; ++k) {
            int index = s - 1 + k;
            double x;
            double y;
            if (closed) {
                int wrapped = ((index % count) + count) % count;
                x = pointX[wrapped];
                y = pointY[wrapped];
            } else if (index < 0) {
                x = 2.0 * pointX[0] - pointX[1];
                y = 2.0 * pointY[0] - pointY[1];
            } else if (index >= count) {
                x = 2.0 * pointX[count - 1] - pointX[count - 2];
                y = 2.0 * pointY[count - 1] - pointY[count - 2];
            } else {
                x = pointX[index];
                y = pointY[index];
            }
            p[k * 2] = x;
            p[k * 2 + 1] = y;
        }
    }

    private static boolean withinTolerance(double[] p, int pieces, double tolerance, double[] middle, double[] point) {
        double previousX = p[2];
        double previousY = p[3];
        for (int k = 1; k <= pieces; ++k) {
            evaluate(p, (double) k / pieces, point);
            evaluate(p, (k - 0.5) / pieces, middle);
            if (distanceToSegment(middle[0], middle[1], previousX, previousY, point[0], point[1]) > tolerance)
                return false;
            previousX = point[0];
            previousY = point[1];
        }
        return true;
    }

    private static double distanceToSegment(double x, double y, double ax, double ay, double bx, double by) {
        double dx = bx - ax;
        double dy = by - ay;
        double lengthSquared = dx * dx + dy * dy;
        double t = lengthSquared <= 0 ? 0 : Math.min(1, Math.max(0, ((x - ax) * dx + (y - ay) * dy) / lengthSquared));
        return Math.hypot(x - (ax + dx * t), y - (ay + dy * t));
    }

    // The curve between p1 and p2 at u in [0, 1] (Barry and Goldman form, alpha 0.5)
    private static void evaluate(double[] p, double u, double[] out) {
        double t0 = 0;
        double t1 = t0 + knot(p[0], p[1], p[2], p[3]);
        double t2 = t1 + knot(p[2], p[3], p[4], p[5]);
        double t3 = t2 + knot(p[4], p[5], p[6], p[7]);
        double t = t1 + (t2 - t1) * u;
        for (int axis = 0; axis < 2; ++axis) {
            double p0 = p[axis];
            double p1 = p[2 + axis];
            double p2 = p[4 + axis];
            double p3 = p[6 + axis];
            double a1 = ((t1 - t) * p0 + (t - t0) * p1) / (t1 - t0);
            double a2 = ((t2 - t) * p1 + (t - t1) * p2) / (t2 - t1);
            double a3 = ((t3 - t) * p2 + (t - t2) * p3) / (t3 - t2);
            double b1 = ((t2 - t) * a1 + (t - t0) * a2) / (t2 - t0);
            double b2 = ((t3 - t) * a2 + (t - t1) * a3) / (t3 - t1);
            out[axis] = ((t2 - t) * b1 + (t - t1) * b2) / (t2 - t1);
        }
    }

    // Square root of the distance, kept above 0 so that a point repeated does not divide by zero
    private static double knot(double ax, double ay, double bx, double by) {
        return Math.max(1e-6, Math.sqrt(Math.hypot(bx - ax, by - ay)));
    }

    private static final class Polyline {
        float[] x;
        float[] y;
        int count;

        Polyline(int capacity) {
            x = new float[Math.max(2, capacity)];
            y = new float[x.length];
        }

        void add(float px, float py) {
            if (count == x.length) {
                x = Arrays.copyOf(x, count * 2);
                y = Arrays.copyOf(y, count * 2);
            }
            x[count] = px;
            y[count] = py;
            ++count;
        }
    }

    /**
     * Builds a {@link Route}: its points in order, whether it is closed, its shape. Not thread-safe.
     */
    public static final class Builder {
        private float[] x = new float[8];
        private float[] y = new float[8];
        private float[] wait = new float[8];
        private float[] speed = new float[8];
        private int count;
        private boolean closed;
        private ERouteShape shape = ERouteShape.LINEAR;
        private double tolerance = Double.NaN;

        private Builder() {
        }

        /** Adds a point, in units, with the pause and the speed of the follower. */
        public Builder point(float px, float py) {
            return point(px, py, Float.NaN, Float.NaN);
        }

        /**
         * Adds a point, in units, with its own pause (seconds) and its own speed up to the next point it goes to
         * (units per second); {@code NaN} = the value of the follower.
         *
         * @throws IllegalArgumentException for a coordinate not finite, a negative pause or a speed not above 0
         */
        public Builder point(float px, float py, float pointWait, float pointSpeed) {
            if (!Float.isFinite(px) || !Float.isFinite(py))
                throw new IllegalArgumentException("A point of a route needs finite coordinates: " + px + ", " + py);
            if (pointWait < 0 || Float.isInfinite(pointWait))
                throw new IllegalArgumentException("The pause of a point of a route is from 0 seconds: " + pointWait);
            if (pointSpeed <= 0 || Float.isInfinite(pointSpeed))
                throw new IllegalArgumentException("The speed of a point of a route is above 0: " + pointSpeed);
            if (count == x.length) {
                x = Arrays.copyOf(x, count * 2);
                y = Arrays.copyOf(y, count * 2);
                wait = Arrays.copyOf(wait, count * 2);
                speed = Arrays.copyOf(speed, count * 2);
            }
            x[count] = px;
            y[count] = py;
            wait[count] = pointWait;
            speed[count] = pointSpeed;
            ++count;
            return this;
        }

        /** Whether the route goes back from its last point to its first by one more segment (false by default). */
        public Builder closed(boolean value) {
            closed = value;
            return this;
        }

        /** How the route links its points ({@link ERouteShape#LINEAR} by default). */
        public Builder shape(ERouteShape value) {
            if (value == null)
                throw new IllegalArgumentException("The shape of a route cannot be null");
            shape = value;
            return this;
        }

        /**
         * Largest distance, in units, between a smooth route and its curve at the middle of each piece of its cut
         * (by default a thousandth of the largest side of the box of its points).
         *
         * @throws IllegalArgumentException for a tolerance not above 0
         */
        public Builder tolerance(float units) {
            if (!(units > 0) || Float.isInfinite(units))
                throw new IllegalArgumentException("The tolerance of a route is above 0: " + units);
            tolerance = units;
            return this;
        }

        /**
         * The route.
         *
         * @throws IllegalStateException with no point
         */
        public Route build() {
            if (count == 0)
                throw new IllegalStateException("A route needs at least one point");
            return new Route(this);
        }
    }
}
