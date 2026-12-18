package io.github.mightycode.mightylib.graphics.renderer._2D.batch;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.Batches2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.SharedGeometryBuffers;
import io.github.mightycode.mightylib.main.Engine;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.Objects;

/**
 * The shared geometry of the 2D batch of an engine: the vertices and triangles of the formats of shared geometry
 * ({@link BatchFormat.Builder#sharedGeometry()}), sent once to the GPU in one vertex buffer and one index buffer per
 * format (shared by the windows of the engine), each piece a {@link SharedRange}. A draw of a range writes only its
 * instances ({@link DrawBatch2D#beginShared}); the draws of the ranges of one state are sent with one bound vertex
 * array and one draw call per run of instances of the same range. The buffers grow by doubling (the ranges keep their
 * place), are never made smaller, and a released range is reused a few frames later (once the GPU is done with it).
 * Main thread, with an OpenGL context of the engine current.
 */
public final class SharedGeometry2D {
    private final Engine engine;
    private final SharedGeometryBuffers buffers;
    // Read at the first draw alone: the batches of the engine exist from its start
    private Batches2D batches;

    static {
        // A range of the engine rewritten in place (the instance geometry of an SVG renderer) through BatchAccess
        BatchAccess.setSharedRanges(new BatchAccess.ISharedRangeAccess() {
            @Override
            public void rewrite(SharedGeometry2D shared, SharedRange range, ByteBuffer vertices, IntBuffer indices) {
                shared.rewrite(range, vertices, indices);
            }

            @Override
            public void recut(SharedRange slice, int firstIndex, int indexCount) {
                slice.recut(firstIndex, indexCount);
            }
        });
    }

    private SharedGeometry2D(Engine engine) {
        this.engine = engine;
        buffers = SharedGeometryBuffers.of(engine.glResources());
    }

    /** The shared geometry of this engine (a light object: keep it rather than asking again at each frame). */
    public static SharedGeometry2D of(Engine engine) {
        Objects.requireNonNull(engine, "engine");
        if (engine.glResources() == null)
            throw new IllegalStateException("The shared geometry of the 2D batch needs an engine with OpenGL");
        return new SharedGeometry2D(engine);
    }

    /**
     * A new range of this format holding these vertices (from position to limit: whole vertices of the vertex
     * attributes of the format, in their order) and these indices (from position to limit: triangles, each index a
     * vertex of the range, 0 for its first one), sent to the GPU now. The buffers are read, not kept.
     *
     * @throws IllegalArgumentException a format without shared geometry, no vertex, indices not whole triangles or
     *                                  outside of the vertices
     */
    public SharedRange add(BatchFormat format, ByteBuffer vertices, IntBuffer indices) {
        check(format, vertices, indices);
        SharedGeometryBuffers.Geometry geometry = buffers.geometry(format);
        return new SharedRange(geometry, geometry.allocate(vertices, indices));
    }

    // The range moved to a new place holding these vertices and indices, its old place given back as by release: the
    // draws sent after draw the new one (those of this frame asked before too); its slices are cut again by the caller
    private void rewrite(SharedRange range, ByteBuffer vertices, IntBuffer indices) {
        if (range.isSlice() || range.isReleased() || range.geometry() == null)
            throw new IllegalArgumentException("Only a held range of its own is rewritten: " + range);
        check(range.format(), vertices, indices);
        int handle = range.geometry().allocate(vertices, indices);
        if (range.geometry().isHeld(range.handle()))
            range.geometry().release(range.handle());
        range.moveTo(handle);
    }

    private static void check(BatchFormat format, ByteBuffer vertices, IntBuffer indices) {
        Objects.requireNonNull(format, "format");
        if (!format.hasSharedGeometry())
            throw new IllegalArgumentException("Batch format " + format.name() + " has no shared geometry");
        int vertexCount = vertices.remaining() / format.vertexBytes();
        if (vertexCount == 0 || vertices.remaining() % format.vertexBytes() != 0)
            throw new IllegalArgumentException(vertices.remaining() + " bytes of vertices of the format "
                    + format.name() + " (" + format.vertexBytes() + " bytes each)");
        int indexCount = indices.remaining();
        if (indexCount == 0 || indexCount % 3 != 0)
            throw new IllegalArgumentException(indexCount + " indices: not whole triangles");
        for (int i = indices.position(); i < indices.limit(); ++i) {
            int index = indices.get(i);
            if (index < 0 || index >= vertexCount)
                throw new IllegalArgumentException("Index " + index + " outside of the " + vertexCount
                        + " vertices of the range");
        }
    }

    /**
     * The range is no longer drawn: its place is reused once the GPU is done with the frames that drew it, its slices
     * with it. Drawing it after is an error; releasing it twice does nothing.
     *
     * @throws IllegalArgumentException a slice ({@link SharedRange#slice}): released with its range
     */
    public void release(SharedRange range) {
        if (range.isSlice())
            throw new IllegalArgumentException("A slice is released with the range it is cut from: " + range);
        if (range.isReleased())
            return;
        range.markReleased();
        if (range.geometry().isHeld(range.handle()))
            range.geometry().release(range.handle());
    }

    /**
     * Draws instanceCount instances of the range now, outside of the batch (a renderer drawn alone: the batch off, a
     * depth test), with the program in use (its camera and values sent by the caller): the instances (from position to
     * limit, in the instance attributes of the format) and the table of the draw (texels 4 ints each, the instances
     * reading their table from texel 0; tableTexels 0 for none) on unit {@link DrawBatch2D#TABLE_UNIT}. Like a renderer
     * drawn alone, send the draws of the batch waiting in this context before using the program: draws still waiting
     * here are sent first, with their own states.
     *
     * @throws IllegalArgumentException a released range, instances of another size than the count, a table too short
     *                                  or beyond the texels of a buffer texture of this GL
     */
    public void drawAlone(SharedRange range, ByteBuffer instances, int instanceCount, int[] table, int tableTexels) {
        if (range.isReleased())
            throw new IllegalArgumentException("Draw of a released shared range " + range);
        if (instanceCount < 1 || instances.remaining() != instanceCount * range.format().instanceBytes())
            throw new IllegalArgumentException(instances.remaining() + " bytes for " + instanceCount
                    + " instances of the format " + range.format().name());
        if (tableTexels < 0 || (tableTexels > 0 && (table == null || table.length < tableTexels * 4)))
            throw new IllegalArgumentException("A table of " + tableTexels + " texels too short");
        int maxTexels = maxTableTexels();
        if (tableTexels > maxTexels)
            throw new IllegalArgumentException("A table of " + tableTexels + " texels: a draw holds " + maxTexels);

        GLContext.FlushCurrentDraws(Batches2D.CAUSE_ALONE);
        IntBuffer values = tableTexels == 0 ? null : drawnTable(table, tableTexels);
        batches().target().drawAlone(range.geometry(), range.firstVertex(), range.firstIndex(),
                range.indexCount(), instances, instanceCount, values);
    }

    // The table copied in a buffer of the engine reused from one draw to the next
    private IntBuffer drawnTable(int[] table, int texels) {
        IntBuffer values = batches().aloneTable(texels * 4);
        values.put(table, 0, texels * 4).flip();
        return values;
    }

    /**
     * The most texels the table of one draw holds ({@link DrawBatch2D#beginShared}, {@link #drawAlone}): the texels
     * of a buffer texture of the OpenGL context current (at least 65 536 in OpenGL 3.3). A drawing whose table would
     * be larger cannot be drawn.
     */
    public int maxTableTexels() {
        return batches().target().maxTableTexels();
    }

    private Batches2D batches() {
        if (batches == null)
            batches = Batches2D.of(engine);
        return batches;
    }

    /** Ranges held in every format. */
    public int rangeCount() {
        return buffers.rangeCount();
    }

    /** Bytes of the vertices and indices of the ranges (held, or waiting to be reused). */
    public long usedBytes() {
        return buffers.usedBytes();
    }

    /** Bytes of the buffers on the GPU. */
    public long capacityBytes() {
        return buffers.capacityBytes();
    }
}
