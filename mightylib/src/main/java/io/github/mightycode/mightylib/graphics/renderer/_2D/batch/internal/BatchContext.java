package io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.IPendingDraws;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormat;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/**
 * The 2D batches in one OpenGL context: the batch whose draws wait in it (one at a time: a view that starts a batch
 * sends the draws of the previous one first), and the buffers they are sent with, created at the first flush of
 * each mode. The pending draws of the context (GLContext.flushDraws): sent before a draw alone, a clear, a
 * framebuffer, another context made current. Main thread only.
 */
public final class BatchContext implements IBatchTarget, IPendingDraws {
    // Cause of the barrier when the batch of another view of the context starts
    public static final String CAUSE_VIEW = "view";

    private final GLContext context;
    private final Batches2D owner;
    private DrawBatch2D active;

    // Modes ORPHAN and INSTANCED
    private OrphanUploader orphan;
    private RingUploader ring;
    // The table of the draws of a flush, and the ranges of the shared geometry drawn alone (made by prepareShared)
    private BatchTableBuffer tableBuffer;
    private SharedAloneDrawer aloneDrawer;

    BatchContext(GLContext context, Batches2D owner) {
        this.context = context;
        this.owner = owner;
    }

    GLContext context() {
        return context;
    }

    // The batch whose draws wait in this context, null when none
    public DrawBatch2D active() {
        return active;
    }

    @Override
    public void begin(DrawBatch2D batch) {
        if (active != null && active != batch)
            BatchAccess.drawBatch().barrier(active, CAUSE_VIEW);
        active = batch;
    }

    @Override
    public void ended(DrawBatch2D batch) {
        if (active == batch)
            active = null;
    }

    @Override
    public IBatchUploader uploader() {
        if (owner.mode() == EBatch2DMode.RING) {
            if (ring == null) {
                ring = new RingUploader();
                ring.prepare(owner.formats());
            }
            return ring;
        }

        if (orphan == null) {
            orphan = new OrphanUploader();
            orphan.prepare(owner.formats());
        }
        return orphan;
    }

    // The table and the drawing alone of the shared geometry made now (at the start of the engine, at the opening
    // of a context): a draw later creates no GL object
    void prepareShared() {
        if (tableBuffer == null)
            tableBuffer = new BatchTableBuffer();
        if (aloneDrawer == null) {
            aloneDrawer = new SharedAloneDrawer();
            aloneDrawer.prepare(owner.formats());
        }
    }

    @Override
    public void uploadTable(IntBuffer values) {
        prepareShared();
        tableBuffer.upload(values);
    }

    @Override
    public int maxTableTexels() {
        prepareShared();
        return tableBuffer.maxTexels();
    }

    /*
     * count instances (from position to limit) of a range (its first vertex, its indices) drawn now with the program
     * in use, the table (from position to limit, null or empty: none) on its unit
     */
    public void drawAlone(SharedGeometryBuffers.Geometry geometry, int firstVertex, int firstIndex, int indexCount,
                          ByteBuffer instances, int count, IntBuffer table) {
        prepareShared();
        if (table != null && table.hasRemaining())
            tableBuffer.upload(table);
        aloneDrawer.draw(geometry, firstVertex, firstIndex, indexCount, instances, count);
    }

    @Override
    public BatchStateTable table() {
        return owner.table();
    }

    @Override
    public int viewportWidth() {
        return context.viewportWidth();
    }

    @Override
    public int viewportHeight() {
        return context.viewportHeight();
    }

    @Override
    public int viewportScale() {
        return context.viewportScale();
    }

    @Override
    public void flush(Object cause) {
        if (active != null)
            BatchAccess.drawBatch().barrier(active, cause);
    }

    // The draws waiting are dropped, the vertex arrays died with the context: the buffers wait for another context
    @Override
    public void contextDestroyed() {
        if (active != null)
            BatchAccess.drawBatch().discard(active);
        owner.contextDestroyed(this);
    }

    // The mode changed: the buffers of the other modes are deleted (a context of the engine is current)
    void keepUploaderOf(EBatch2DMode mode) {
        if (mode != EBatch2DMode.RING && ring != null) {
            ring.delete();
            ring = null;
        }

        if ((mode == EBatch2DMode.RING || mode == EBatch2DMode.OFF) && orphan != null) {
            orphan.delete();
            orphan = null;
        }
    }

    // The vertex arrays of the format deleted in every uploader of this context
    void forget(BatchFormat format) {
        if (orphan != null)
            orphan.forget(format);
        if (ring != null)
            ring.forget(format);
        if (aloneDrawer != null)
            aloneDrawer.forget(format);
    }

    // With a context of the engine current: the buffers; the vertex arrays too when their context is alive
    void delete(boolean contextAlive) {
        if (tableBuffer != null) {
            tableBuffer.delete();
            tableBuffer = null;
        }
        if (aloneDrawer != null) {
            aloneDrawer.delete(contextAlive);
            aloneDrawer = null;
        }

        if (orphan != null) {
            if (contextAlive)
                orphan.delete();
            else
                orphan.deleteBuffers();
            orphan = null;
        }

        if (ring != null) {
            if (contextAlive)
                ring.delete();
            else
                ring.deleteBuffers();
            ring = null;
        }
    }

    // Blocks of the ring waiting for the GPU (command batch, tests)
    public int pendingRingBlocks() {
        return ring == null ? 0 : ring.pendingBlocks();
    }
}
