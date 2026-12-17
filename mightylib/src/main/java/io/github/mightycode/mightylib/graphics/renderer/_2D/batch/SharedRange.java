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
    private final int handle;
    // Where it is in the shared buffers: never moved (the buffers grow by copy)
    private final int firstVertex;
    private final int vertexCount;
    private final int firstIndex;
    private final int indexCount;
    private boolean released;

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

    /** Released ({@link SharedGeometry2D#release}), or its geometry deleted with its format: no longer drawn. */
    public boolean isReleased() {
        return released || (geometry != null && geometry.isDeleted());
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
                + (released ? ", released" : "") + "]";
    }
}
