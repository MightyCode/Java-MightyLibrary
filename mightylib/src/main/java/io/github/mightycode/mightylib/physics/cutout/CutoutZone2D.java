package io.github.mightycode.mightylib.physics.cutout;

import java.util.Objects;

/**
 * A cutout zone: a shape ({@link ICutoutShape2D}) at a position in whole physics pixels, lit or not. It acts once in
 * a {@link CutoutSet2D}, read by the cut grids of the collisions and of the shadows and by the cutout image of the
 * drawing: moving it between two steps moves its hole at the next one. Not thread-safe: the thread of the scene.
 */
public final class CutoutZone2D {
    private final int[] span = new int[2];
    private final int[] bounds = new int[4];
    private ICutoutShape2D shape;
    private int x;
    private int y;
    private boolean enabled = true;
    // The set holding the zone, null for none
    CutoutSet2D set;

    /** A zone of this shape at the pixel (0, 0), enabled. */
    public CutoutZone2D(ICutoutShape2D shape) {
        this.shape = Objects.requireNonNull(shape, "shape");
    }

    /** Left pixel of the position (the center of the shapes of {@link CutoutShapes}), in physics pixels. */
    public int x() {
        return x;
    }

    /** Top pixel of the position, in physics pixels. */
    public int y() {
        return y;
    }

    /** Places the zone, in physics pixels. */
    public CutoutZone2D setPosition(int x, int y) {
        if (x != this.x || y != this.y) {
            this.x = x;
            this.y = y;
            changed();
        }
        return this;
    }

    public ICutoutShape2D shape() {
        return shape;
    }

    public CutoutZone2D setShape(ICutoutShape2D shape) {
        this.shape = Objects.requireNonNull(shape, "shape");
        changed();
        return this;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** A disabled zone contains no pixel: its set reads as without it. */
    public CutoutZone2D setEnabled(boolean enabled) {
        if (enabled != this.enabled) {
            this.enabled = enabled;
            changed();
        }
        return this;
    }

    private void changed() {
        if (set != null)
            set.changed();
    }

    /** The set holding the zone, {@code null} for none. */
    public CutoutSet2D set() {
        return set;
    }

    /**
     * Writes the box of the zone into {@code out}: left, top, width, height, in physics pixels (also when it is
     * disabled).
     */
    public void bounds(int[] out) {
        shape.bounds(out);
        out[0] += x;
        out[1] += y;
    }

    /**
     * Writes the run of pixels of a row of the zone into {@code out}: first and last physics pixel, both included.
     * @param pixelRow row in physics pixels
     * @param inset    pixels removed from the edge of the shape (0 or more)
     * @return false (out unchanged) when the row has no pixel, or the zone is disabled
     */
    public boolean rowSpan(int pixelRow, int inset, int[] out) {
        if (!enabled || !shape.rowSpan(pixelRow - y, inset, out))
            return false;
        out[0] += x;
        out[1] += x;
        return true;
    }

    /** Whether the physics pixel {@code (px, py)} is in the zone (false while it is disabled). */
    public boolean contains(int px, int py) {
        return rowSpan(py, 0, span) && px >= span[0] && px <= span[1];
    }

    /**
     * Whether at least one pixel of a box (physics pixels, width and height more than 0) is in the zone; false
     * while it is disabled.
     */
    public boolean overlaps(int left, int top, int width, int height) {
        if (!enabled || width <= 0 || height <= 0)
            return false;

        bounds(bounds);
        long right = (long) left + width - 1;
        long first = Math.max(top, bounds[1]);
        long last = Math.min((long) top + height - 1, (long) bounds[1] + bounds[3] - 1);
        for (long row = first; row <= last; ++row) {
            if (rowSpan((int) row, 0, span) && span[0] <= right && span[1] >= left)
                return true;
        }
        return false;
    }

    /**
     * Whether every pixel of a box (physics pixels, width and height more than 0) is in the zone; false while it is
     * disabled.
     */
    public boolean covers(int left, int top, int width, int height) {
        if (!enabled || width <= 0 || height <= 0)
            return false;

        long right = (long) left + width - 1;
        for (long row = top; row < (long) top + height; ++row) {
            if (!rowSpan((int) row, 0, span) || span[0] > left || span[1] < right)
                return false;
        }
        return true;
    }

    @Override
    public String toString() {
        return "CutoutZone2D(" + shape + " at " + x + ", " + y + (enabled ? "" : ", disabled") + ")";
    }
}
