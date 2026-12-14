package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.utils.Logger;

import java.util.Arrays;

/*
 * The rows of the gradient table of an engine, without GL: which rows are used, and their content mirrored on the CPU
 * (a ramp of SVGGradientMath.RAMP_BYTES bytes and SVGGradientMath.PARAM_FLOATS parameters each), which
 * SVGGradientTable sends to its two textures. The rows of a level of a document are allocated together when the level
 * is published, and given back when the cache drops it: free again only from the next frame (beginFrame), so that a
 * row drawn during a frame never changes before its end. The capacity doubles when needed, up to maxRows(); beyond,
 * allocate gives null (the gradients of that level are drawn in their average color) with one WARNING per engine.
 * Main thread only.
 */
public final class SVGGradientRows {
    // The most rows, whatever the GL allows
    public static final int MAX_ROWS = 16384;
    private static final int FIRST_CAPACITY = 16;
    public static final long ROW_BYTES = SVGGradientMath.RAMP_BYTES + 4L * SVGGradientMath.PARAM_FLOATS;

    private int maxRows = MAX_ROWS;
    private int capacity;
    private byte[] ramps = new byte[0];
    private float[] params = new float[0];
    // Rows never used yet start at next; the rows given back are free, or pending until the next frame
    private int next;
    private int[] free = new int[16];
    private int freeCount;
    private int[] pending = new int[16];
    private int pendingCount;
    private int used;
    // Rows changed since the last send (sent by runs of contiguous rows, never the rows between two of them); the
    // version changes with the capacity
    private boolean[] dirty = new boolean[0];
    private boolean anyDirty;
    private int version;
    private boolean warned;

    /*
     * Rows for every gradient of the geometry, in the order of their local index, their content copied: null when it
     * has none, or when the table can't hold them all (one WARNING per engine, naming the file)
     */
    public int[] allocate(SVGGeometry geometry, String name) {
        int count = geometry.gradientCount();
        if (count == 0)
            return null;
        int fromFree = Math.min(count, freeCount);
        int fresh = count - fromFree;
        if (next + fresh > capacity && !grow(next + fresh)) {
            if (!warned) {
                warned = true;
                Logger.Warn(Logger.CATEGORY_RESOURCES, "SVG file " + name + ": the gradient table is full ("
                        + capacity + " rows); its gradients and those of the next files are drawn in their "
                        + "average color");
            }
            return null;
        }

        int[] rows = new int[count];
        for (int i = 0; i < count; ++i) {
            int row = freeCount > 0 ? free[--freeCount] : next++;
            rows[i] = row;
            System.arraycopy(geometry.gradientRamps(), i * SVGGradientMath.RAMP_BYTES, ramps,
                    row * SVGGradientMath.RAMP_BYTES, SVGGradientMath.RAMP_BYTES);
            System.arraycopy(geometry.gradientParams(), i * SVGGradientMath.PARAM_FLOATS, params,
                    row * SVGGradientMath.PARAM_FLOATS, SVGGradientMath.PARAM_FLOATS);
            dirty[row] = true;
        }
        used += count;
        anyDirty = true;
        return rows;
    }

    // The rows of a level dropped: free from the next frame on (null: nothing)
    public void release(int[] rows) {
        if (rows == null)
            return;
        if (pendingCount + rows.length > pending.length)
            pending = Arrays.copyOf(pending, Math.max(pendingCount + rows.length, pending.length * 2));
        System.arraycopy(rows, 0, pending, pendingCount, rows.length);
        pendingCount += rows.length;
        used -= rows.length;
    }

    // A new frame: the rows given back during the last one are free
    public void beginFrame() {
        if (pendingCount == 0)
            return;
        if (freeCount + pendingCount > free.length)
            free = Arrays.copyOf(free, Math.max(freeCount + pendingCount, free.length * 2));
        System.arraycopy(pending, 0, free, freeCount, pendingCount);
        freeCount += pendingCount;
        pendingCount = 0;
    }

    private boolean grow(int needed) {
        if (needed > maxRows)
            return false;
        int grown = Math.max(capacity, FIRST_CAPACITY);
        while (grown < needed)
            grown *= 2;
        grown = Math.min(grown, maxRows);
        ramps = Arrays.copyOf(ramps, grown * SVGGradientMath.RAMP_BYTES);
        params = Arrays.copyOf(params, grown * SVGGradientMath.PARAM_FLOATS);
        dirty = Arrays.copyOf(dirty, grown);
        capacity = grown;
        ++version;
        return true;
    }

    // At the start of the GL: the largest texture it allows, at most MAX_ROWS (the capacity reached stays)
    public void setMaxRows(int maxRows) {
        if (maxRows <= 0)
            throw new IllegalArgumentException("The gradient table needs at least one row, not " + maxRows);
        this.maxRows = Math.min(maxRows, MAX_ROWS);
    }

    public int maxRows() {
        return maxRows;
    }

    // Rows held by the levels of the cache (pending ones excluded)
    public int rowCount() {
        return used;
    }

    public int capacity() {
        return capacity;
    }

    // The memory of the mirror, as much as its two textures on the GPU
    public long bytes() {
        return capacity * ROW_BYTES;
    }

    // Changes with the capacity: the textures are made again at that size
    public int version() {
        return version;
    }

    // The mirror, never written outside (capacity rows)
    public byte[] ramps() {
        return ramps;
    }

    public float[] params() {
        return params;
    }

    // The first row changed since clearDirty from row from on, -1 when none
    public int dirtyRunStart(int from) {
        if (!anyDirty)
            return -1;
        for (int row = Math.max(from, 0); row < capacity; ++row) {
            if (dirty[row])
                return row;
        }
        return -1;
    }

    // The row just after the run of changed rows that starts at start
    public int dirtyRunEnd(int start) {
        int row = start;
        while (row < capacity && dirty[row])
            ++row;
        return row;
    }

    public void clearDirty() {
        if (anyDirty)
            Arrays.fill(dirty, false);
        anyDirty = false;
    }
}
