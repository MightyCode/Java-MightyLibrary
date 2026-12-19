package io.github.mightycode.mightylib.graphics.path;

import java.util.Arrays;

/**
 * Polylines of a flattened path (or written point by point): subpaths of points, each open or closed, each point
 * smooth or not (inside a curve, where the line does not really turn) and with its distance along its subpath.
 * Reusable: {@link #clear()} keeps the arrays, so filling it again at the same size allocates nothing. Mutable and
 * not thread-safe; read it from the thread that fills it.
 * <p>
 * Written by {@link #beginSubpath()}, {@link #addPoint(float, float, boolean)} then {@link #endSubpath(boolean)}. A
 * point equal to the previous one of its subpath is dropped, and so are the last points of a closed subpath equal to
 * its first one (the closing segment joins them); a subpath without any point is dropped.
 */
public final class Polylines {
    private float[] coordinates = new float[64];
    private boolean[] smooth = new boolean[32];
    private float[] distances = new float[32];
    private int pointCount;

    // Index of the first point of each subpath, and one more entry: the end of the last one
    private int[] starts = new int[9];
    private boolean[] closed = new boolean[8];
    private float[] lengths = new float[8];
    private int subpathCount;

    private boolean open;
    private double startDistance;
    private double distance;
    // A point of the open subpath was put farther than its straight distance (addPoint with a length): its length is
    // then the distance reached, at the last point given, plus the closing segment
    private boolean farther;
    private float lastX, lastY;

    /** Removes every subpath; keeps the arrays. */
    public void clear() {
        pointCount = 0;
        subpathCount = 0;
        open = false;
    }

    /**
     * Starts a subpath whose distances start at 0; its points follow.
     *
     * @throws IllegalStateException when a subpath is already open
     */
    public void beginSubpath() {
        beginSubpath(0);
    }

    /**
     * Starts a subpath whose first point is at {@code startDistance}, its other points farther by their distance
     * along the subpath (a piece of a longer line, such as a dash, keeps the distances of that line).
     *
     * @throws IllegalStateException when a subpath is already open
     */
    public void beginSubpath(float startDistance) {
        if (open)
            throw new IllegalStateException("A subpath is already open: end it first");
        open = true;
        this.startDistance = startDistance;
        distance = startDistance;
        farther = false;
        starts[subpathCount] = pointCount;
    }

    /**
     * Adds a point to the open subpath; dropped when equal to the previous one (which then stays smooth only if both
     * are).
     *
     * @param smooth true inside a curve, where a stroke needs no real join
     * @throws IllegalStateException when no subpath is open
     */
    public void addPoint(float x, float y, boolean smooth) {
        addPoint(x, y, smooth, Double.NaN);
    }

    // The distance along the subpaths reached by the last point added (PathFlattener: a piece of a curve ended at the
    // true length of the curve)
    double distance() {
        return distance;
    }

    /**
     * Adds a point to the open subpath at {@code length} farther along it than the previous point, or at their
     * straight distance when that is longer: a curve replaced by its chord keeps its true length, so that the dashes
     * and the trims after it stay where they are on the curve ({@link PathDasher} walks such a segment at its length).
     * A point equal to the previous one is dropped but its length still counts.
     *
     * @param smooth true inside a curve, where a stroke needs no real join
     * @param length the distance along the subpath from the previous point, ignored for the first point
     * @throws IllegalStateException when no subpath is open
     */
    public void addPoint(float x, float y, boolean smooth, double length) {
        if (!open)
            throw new IllegalStateException("No open subpath: begin one first");
        int first = starts[subpathCount];
        if (pointCount > first) {
            float previousX = coordinates[pointCount * 2 - 2];
            float previousY = coordinates[pointCount * 2 - 1];
            double straight = Math.hypot(x - previousX, y - previousY);
            if (length > straight) {
                farther = true;
                straight = length;
            }
            distance += straight;
            lastX = x;
            lastY = y;
            if (previousX == x && previousY == y) {
                this.smooth[pointCount - 1] &= smooth;
                return;
            }
        } else {
            lastX = x;
            lastY = y;
        }
        ensurePoints(pointCount + 1);
        coordinates[pointCount * 2] = x;
        coordinates[pointCount * 2 + 1] = y;
        this.smooth[pointCount] = smooth;
        distances[pointCount] = (float) distance;
        pointCount++;
    }

    /**
     * Ends the open subpath.
     *
     * @param closed true when its last point joins its first one
     * @throws IllegalStateException when no subpath is open
     */
    public void endSubpath(boolean closed) {
        if (!open)
            throw new IllegalStateException("No open subpath to end");
        open = false;
        int first = starts[subpathCount];
        if (pointCount == first)
            return;
        double length = distance - startDistance;
        if (closed) {
            float firstX = coordinates[first * 2];
            float firstY = coordinates[first * 2 + 1];
            while (pointCount - first > 1 && coordinates[pointCount * 2 - 2] == firstX
                    && coordinates[pointCount * 2 - 1] == firstY) {
                smooth[first] &= smooth[pointCount - 1];
                pointCount--;
            }
            int last = pointCount - 1;
            if (farther)
                length = distance - startDistance + Math.hypot(firstX - lastX, firstY - lastY);
            else
                length = distances[last] - startDistance
                        + Math.hypot(firstX - coordinates[last * 2], firstY - coordinates[last * 2 + 1]);
        }
        ensureSubpaths(subpathCount + 1);
        this.closed[subpathCount] = closed;
        lengths[subpathCount] = (float) length;
        subpathCount++;
        starts[subpathCount] = pointCount;
    }

    /** True between {@link #beginSubpath()} and {@link #endSubpath(boolean)}. */
    public boolean isSubpathOpen() {
        return open;
    }

    /** Number of ended subpaths. */
    public int subpathCount() {
        return subpathCount;
    }

    /** Number of points of every ended subpath. */
    public int pointCount() {
        return open ? starts[subpathCount] : pointCount;
    }

    /** Index of the first point of the subpath. */
    public int start(int subpath) {
        checkSubpath(subpath);
        return starts[subpath];
    }

    /** Number of points of the subpath. */
    public int pointCount(int subpath) {
        checkSubpath(subpath);
        return starts[subpath + 1] - starts[subpath];
    }

    /** True when the last point of the subpath joins its first one. */
    public boolean isClosed(int subpath) {
        checkSubpath(subpath);
        return closed[subpath];
    }

    /** Length of the subpath, its closing segment included. */
    public float length(int subpath) {
        checkSubpath(subpath);
        return lengths[subpath];
    }

    /** Length of every subpath, closing segments included. */
    public float totalLength() {
        double total = 0;
        for (int i = 0; i < subpathCount; i++)
            total += lengths[i];
        return (float) total;
    }

    public float x(int point) {
        return coordinates[point * 2];
    }

    public float y(int point) {
        return coordinates[point * 2 + 1];
    }

    /** True for a point inside a curve, where the line does not really turn. */
    public boolean isSmooth(int point) {
        return smooth[point];
    }

    /**
     * Distance along its subpath from the first point of the subpath to this one, plus the start distance of the
     * subpath ({@link #beginSubpath(float)}).
     */
    public float distance(int point) {
        return distances[point];
    }

    /** Copies every ended subpath of {@code other} into this one, after its own subpaths. */
    public void addAll(Polylines other) {
        if (open)
            throw new IllegalStateException("A subpath is open: end it first");
        for (int s = 0; s < other.subpathCount; s++) {
            int from = other.starts[s];
            int to = other.starts[s + 1];
            ensurePoints(pointCount + to - from);
            ensureSubpaths(subpathCount + 1);
            System.arraycopy(other.coordinates, from * 2, coordinates, pointCount * 2, (to - from) * 2);
            System.arraycopy(other.smooth, from, smooth, pointCount, to - from);
            System.arraycopy(other.distances, from, distances, pointCount, to - from);
            starts[subpathCount] = pointCount;
            pointCount += to - from;
            closed[subpathCount] = other.closed[s];
            lengths[subpathCount] = other.lengths[s];
            subpathCount++;
            starts[subpathCount] = pointCount;
        }
    }

    private void checkSubpath(int subpath) {
        if (subpath < 0 || subpath >= subpathCount)
            throw new IndexOutOfBoundsException("Subpath " + subpath + " of " + subpathCount);
    }

    private void ensurePoints(int count) {
        if (count <= smooth.length)
            return;
        int capacity = Math.max(count, smooth.length * 2);
        coordinates = Arrays.copyOf(coordinates, capacity * 2);
        smooth = Arrays.copyOf(smooth, capacity);
        distances = Arrays.copyOf(distances, capacity);
    }

    private void ensureSubpaths(int count) {
        if (count <= closed.length)
            return;
        int capacity = Math.max(count, closed.length * 2);
        starts = Arrays.copyOf(starts, capacity + 1);
        closed = Arrays.copyOf(closed, capacity);
        lengths = Arrays.copyOf(lengths, capacity);
    }

    @Override
    public String toString() {
        StringBuilder builder = new StringBuilder("Polylines[");
        for (int s = 0; s < subpathCount; s++) {
            if (s > 0)
                builder.append(", ");
            builder.append(pointCount(s)).append(closed[s] ? " closed" : " open");
        }
        return builder.append(']').toString();
    }
}
