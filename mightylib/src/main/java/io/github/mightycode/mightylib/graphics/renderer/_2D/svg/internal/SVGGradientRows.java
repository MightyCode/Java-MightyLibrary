package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.utils.Logger;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/*
 * The rows of the gradient table of an engine, without GL: which rows are used, and their content mirrored on the CPU
 * (a ramp of SVGGradientMath.RAMP_BYTES bytes and SVGGradientMath.PARAM_FLOATS parameters each), which
 * SVGGradientTable sends to its two textures. The rows of a level of a document are allocated together when the level
 * is published, and given back when the cache drops it: free again only from the next frame (beginFrame), so that a
 * row drawn during a frame never changes before its end. The capacity doubles when needed, up to maxRows(); beyond,
 * allocate gives null (the gradients of that level are drawn in their average color) with one WARNING per engine.
 *
 * A renderer whose file animates gradients has rows of its own for them (allocateOwn: it writes their content at each
 * change of its animation, markDirty), counted like the others and given back by releaseOwn, or at the first frame
 * after the collection of a renderer that was forgotten without being unloaded (free at once: it drew nothing since).
 * A renderer refused rows of its own asks again once rows have become free (freedVersion). Main thread only.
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
    // Changes at each frame that makes rows free again
    private int freedVersion;
    // Rows changed since the last send (sent by runs of contiguous rows, never the rows between two of them); the
    // version changes with the capacity
    private boolean[] dirty = new boolean[0];
    private boolean anyDirty;
    private int version;
    private boolean warned;
    // The rows of their own held by renderers: kept here so that those of a collected renderer are given back
    private final Set<Owned> owned = new HashSet<>();
    private final ReferenceQueue<Object> forgotten = new ReferenceQueue<>();

    // Rows of its own held by a renderer (never by its level): given back by releaseOwn, or once it is collected
    public static final class Owned extends WeakReference<Object> {
        private final int[] rows;
        private boolean released;

        private Owned(Object owner, int[] rows, ReferenceQueue<Object> queue) {
            super(owner, queue);
            this.rows = rows;
        }

        public int count() {
            return rows.length;
        }

        public int row(int index) {
            return rows[index];
        }
    }

    /*
     * Rows for every gradient of the geometry, in the order of their local index, their content copied: null when it
     * has none, or when the table can't hold them all (one WARNING per engine, naming the file)
     */
    public int[] allocate(SVGGeometry geometry, String name) {
        int count = geometry.gradientCount();
        if (count == 0)
            return null;
        int[] rows = take(count, name);
        if (rows == null)
            return null;
        for (int i = 0; i < count; ++i) {
            int row = rows[i];
            System.arraycopy(geometry.gradientRamps(), i * SVGGradientMath.RAMP_BYTES, ramps,
                    row * SVGGradientMath.RAMP_BYTES, SVGGradientMath.RAMP_BYTES);
            System.arraycopy(geometry.gradientParams(), i * SVGGradientMath.PARAM_FLOATS, params,
                    row * SVGGradientMath.PARAM_FLOATS, SVGGradientMath.PARAM_FLOATS);
            dirty[row] = true;
        }
        anyDirty = true;
        return rows;
    }

    // count rows taken from the free ones, then from those never used; null when the table can't hold them (one
    // WARNING per engine)
    private int[] take(int count, String name) {
        int fromFree = Math.min(count, freeCount);
        int fresh = count - fromFree;
        if (next + fresh > capacity && !grow(next + fresh)) {
            if (!warned) {
                warned = true;
                Logger.Warn(Logger.CATEGORY_RESOURCES, "SVG file " + name + ": the gradient table is full ("
                        + capacity + " rows); its gradients and those of the next files are drawn in their "
                        + "average color, animated gradients as their file writes them");
            }
            return null;
        }
        int[] rows = new int[count];
        for (int i = 0; i < count; ++i)
            rows[i] = freeCount > 0 ? free[--freeCount] : next++;
        used += count;
        return rows;
    }

    /*
     * count rows of its own for owner (a renderer and its animated gradients), their content to write (ramps(),
     * params(), then markDirty); null when the table can't hold them (the same WARNING, once per engine): its
     * gradients stay those of the rows of its level. Given back by releaseOwn, or after owner is collected.
     */
    public Owned allocateOwn(Object owner, int count, String name) {
        if (count <= 0)
            return null;
        int[] rows = take(count, name);
        if (rows == null)
            return null;
        Owned held = new Owned(owner, rows, forgotten);
        owned.add(held);
        return held;
    }

    // Rows of its own given back: free from the next frame on (null, or given back already: nothing)
    public void releaseOwn(Owned held) {
        if (held == null || held.released)
            return;
        held.released = true;
        owned.remove(held);
        release(held.rows);
    }

    // The content of a row was written in the mirror: sent at the next sync
    public void markDirty(int row) {
        dirty[row] = true;
        anyDirty = true;
    }

    // Rows of their own held by renderers (for the tests)
    public int ownedRowCount() {
        int count = 0;
        for (Owned held : owned)
            count += held.rows.length;
        return count;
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
        // The rows of the renderers collected since the last frame: given back, and free at once below (a collected
        // renderer drew nothing during the last frame)
        for (Object reference = forgotten.poll(); reference != null; reference = forgotten.poll())
            releaseOwn((Owned) reference);
        if (pendingCount == 0)
            return;
        if (freeCount + pendingCount > free.length)
            free = Arrays.copyOf(free, Math.max(freeCount + pendingCount, free.length * 2));
        System.arraycopy(pending, 0, free, freeCount, pendingCount);
        freeCount += pendingCount;
        pendingCount = 0;
        ++freedVersion;
    }

    // Changes at each frame that makes rows free again: a renderer refused rows of its own asks again only then
    public int freedVersion() {
        return freedVersion;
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

    // Rows held by the levels of the cache and by the renderers of their own (pending ones excluded)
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
