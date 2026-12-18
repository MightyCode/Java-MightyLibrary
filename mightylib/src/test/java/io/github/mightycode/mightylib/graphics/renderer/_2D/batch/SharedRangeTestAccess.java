package io.github.mightycode.mightylib.graphics.renderer._2D.batch;

/** Ranges of the shared geometry without buffers, for the tests of other packages (the SVG cache). */
public final class SharedRangeTestAccess {
    private SharedRangeTestAccess() {}

    // A range of this format without buffers: its vertices and indices from 0
    public static SharedRange range(BatchFormat format, int handle, int vertexCount, int indexCount) {
        return new SharedRange(format, handle, 0, vertexCount, 0, indexCount);
    }

    // The range given back, as SharedGeometry2D.release does
    public static void release(SharedRange range) {
        range.markReleased();
    }
}
