package io.github.mightycode.mightylib.graphics.path;

/**
 * The rectangle a path is cropped to when flattened ({@link PathFlattener}), in the units of the path: the part seen,
 * widened by the reach of a stroke. Mutable and reused (nothing allocated); not thread-safe. A curve is replaced by
 * its chord only when its box is out of the rectangle on one side ({@link #excludes}); its bounds are expected in
 * order (each minimum at most its maximum).
 */
public final class PathCrop {
    private float minX, minY, maxX, maxY;

    /** A rectangle of no area at the origin; {@link #set} gives it its bounds. */
    public PathCrop() {}

    /** A rectangle of these bounds. */
    public PathCrop(float minX, float minY, float maxX, float maxY) {
        set(minX, minY, maxX, maxY);
    }

    /** Sets its bounds; returns this rectangle. */
    public PathCrop set(float minX, float minY, float maxX, float maxY) {
        this.minX = minX;
        this.minY = minY;
        this.maxX = maxX;
        this.maxY = maxY;
        return this;
    }

    /** Sets the bounds of another rectangle; returns this rectangle. */
    public PathCrop set(PathCrop other) {
        return set(other.minX, other.minY, other.maxX, other.maxY);
    }

    /** Widens it by {@code amount} on every side (the reach of a stroke, in the units of the path); returns it. */
    public PathCrop widen(float amount) {
        return set(minX - amount, minY - amount, maxX + amount, maxY + amount);
    }

    /** Its left bound, in the units of the path. */
    public float minX() {
        return minX;
    }

    /** Its top bound (smallest y), in the units of the path. */
    public float minY() {
        return minY;
    }

    /** Its right bound, in the units of the path. */
    public float maxX() {
        return maxX;
    }

    /** Its bottom bound (largest y), in the units of the path. */
    public float maxY() {
        return maxY;
    }

    /** True when the box of these bounds has no point in the rectangle (it is out of it on one side). */
    public boolean excludes(double boxMinX, double boxMinY, double boxMaxX, double boxMaxY) {
        return boxMaxX < minX || boxMinX > maxX || boxMaxY < minY || boxMinY > maxY;
    }

    @Override
    public String toString() {
        return "PathCrop[" + minX + ", " + minY + " .. " + maxX + ", " + maxY + "]";
    }
}
