package io.github.mightycode.mightylib.graphics.renderer._2D.batch;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.SharedGeometryBuffers;

/**
 * A range of the shared geometry of the 2D batch ({@link SharedGeometry2D#add}): vertices and triangles of a format of
 * shared geometry, sent once to the GPU, drawn by instances ({@link DrawBatch2D#beginShared},
 * {@link SharedGeometry2D#drawAlone}) until it is released. Main thread only.
 */
public final class SharedRange {
    private final BatchFormat format;
    // Null for a range of the tests without GL
    private final SharedGeometryBuffers.Geometry geometry;
    // Where it is in the shared buffers: never moved by the buffers (they grow by copy); only the engine gives one of
    // its own ranges a new place (SharedGeometry2D.rewrite) and cuts its slices again (recut)
    private int handle;
    private int firstVertex;
    private int vertexCount;
    private int firstIndex;
    private int indexCount;
    private boolean released;
    // The range a slice is cut from, null for a range of its own
    private final SharedRange parent;

    SharedRange(SharedGeometryBuffers.Geometry geometry, int handle) {
        this(geometry.format(), geometry, handle, geometry.firstVertex(handle), geometry.vertexCount(handle),
                geometry.firstIndex(handle), geometry.indexCount(handle));
    }

    // A range without buffers (tests of the batch without GL)
    SharedRange(BatchFormat format, int handle, int firstVertex, int vertexCount, int firstIndex, int indexCount) {
        this(format, null, handle, firstVertex, vertexCount, firstIndex, indexCount);
    }

    private SharedRange(BatchFormat format, SharedGeometryBuffers.Geometry geometry, int handle, int firstVertex,
                        int vertexCount, int firstIndex, int indexCount) {
        this(format, geometry, handle, firstVertex, vertexCount, firstIndex, indexCount, null);
    }

    private SharedRange(BatchFormat format, SharedGeometryBuffers.Geometry geometry, int handle, int firstVertex,
                        int vertexCount, int firstIndex, int indexCount, SharedRange parent) {
        this.parent = parent;
        this.format = format;
        this.geometry = geometry;
        this.handle = handle;
        this.firstVertex = firstVertex;
        this.vertexCount = vertexCount;
        this.firstIndex = firstIndex;
        this.indexCount = indexCount;
    }

    /** The format of its vertices, and of the instances drawn from it. */
    public BatchFormat format() {
        return format;
    }

    public int vertexCount() {
        return vertexCount;
    }

    /** Indices of its triangles (3 per triangle). */
    public int indexCount() {
        return indexCount;
    }

    /**
     * Released ({@link SharedGeometry2D#release}), or its geometry deleted with its format: no longer drawn. A slice
     * is released with the range it is cut from.
     */
    public boolean isReleased() {
        if (parent != null)
            return parent.isReleased();
        return released || (geometry != null && geometry.isDeleted());
    }

    /**
     * The indices [firstIndex, firstIndex + indexCount) of this range (counted from its first index), drawn as a
     * range ({@link DrawBatch2D#beginShared}, {@link SharedGeometry2D#drawAlone}) with the same vertices: the pieces
     * of a drawing cut around triangles of its own. Never released alone: it is released with this range. A new
     * object at each call (the draws of one slice object make one draw call): keep it while drawing it.
     *
     * @throws IllegalArgumentException indices outside of this range, none, or not whole triangles
     */
    public SharedRange slice(int firstIndex, int indexCount) {
        if (firstIndex < 0 || indexCount <= 0 || indexCount % 3 != 0 || firstIndex % 3 != 0
                || firstIndex + indexCount > this.indexCount)
            throw new IllegalArgumentException("A slice of " + indexCount + " indices from " + firstIndex
                    + " of a range of " + this.indexCount + " indices (whole triangles)");
        SharedRange root = parent != null ? parent : this;
        return new SharedRange(format, geometry, handle, this.firstVertex, vertexCount, this.firstIndex + firstIndex,
                indexCount, root);
    }

    // A range of its own moved to the place of this handle of its geometry (its old place given back by the caller)
    void moveTo(int newHandle) {
        handle = newHandle;
        firstVertex = geometry.firstVertex(newHandle);
        vertexCount = geometry.vertexCount(newHandle);
        firstIndex = geometry.firstIndex(newHandle);
        indexCount = geometry.indexCount(newHandle);
    }

    // A slice cut again from its range as it is now: indexCount indices from its index first (as slice checks)
    void recut(int first, int count) {
        if (parent == null)
            throw new IllegalArgumentException("Only a slice is cut again: " + this);
        if (first < 0 || count <= 0 || count % 3 != 0 || first % 3 != 0 || first + count > parent.indexCount)
            throw new IllegalArgumentException("A slice of " + count + " indices from " + first + " of a range of "
                    + parent.indexCount + " indices (whole triangles)");
        handle = parent.handle;
        firstVertex = parent.firstVertex;
        vertexCount = parent.vertexCount;
        firstIndex = parent.firstIndex + first;
        indexCount = count;
    }

    /** True for a slice of another range ({@link #slice}). */
    public boolean isSlice() {
        return parent != null;
    }

    SharedGeometryBuffers.Geometry geometry() {
        return geometry;
    }

    int handle() {
        return handle;
    }

    int firstVertex() {
        return firstVertex;
    }

    int firstIndex() {
        return firstIndex;
    }

    void markReleased() {
        released = true;
    }

    @Override
    public String toString() {
        return "SharedRange[" + format().name() + ", " + vertexCount + " vertices, " + indexCount + " indices"
                + (parent != null ? ", slice" : "") + (isReleased() ? ", released" : "") + "]";
    }
}
