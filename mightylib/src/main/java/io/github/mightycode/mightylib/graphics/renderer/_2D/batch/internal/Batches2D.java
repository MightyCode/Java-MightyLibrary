package io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal;

import io.github.mightycode.mightylib.graphics.GLResources;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.GraphicsAccess;
import io.github.mightycode.mightylib.graphics.internal.IGLSharedState;
import io.github.mightycode.mightylib.graphics.internal.IPendingDraws;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormat;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.shader.Shader;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.texture.Texture;
import io.github.mightycode.mightylib.resources.texture.TextureData;

import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONArray;
import org.json.JSONObject;
import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;

/**
 * The 2D batches of one engine: the mode, the table of the states, and the batch context of each OpenGL context
 * (created when a batch first starts in it). Lives in the GLResources of the engine. Main thread only.
 */
public final class Batches2D implements IBatchBackend, IGLSharedState {
    // Cause of the barrier when the mode changes
    public static final String CAUSE_MODE = "mode";
    // Cause of the barrier before a range of the shared geometry drawn alone (SharedGeometry2D.drawAlone)
    public static final String CAUSE_ALONE = "sharedAlone";
    // Cause of the barrier before the vertex arrays of a format are deleted
    public static final String CAUSE_FORGET = "formatForgotten";

    private final BatchStateTable table = new BatchStateTable();
    private final ViewCullTools cullTools = new ViewCullTools();
    private EBatch2DMode mode;
    private boolean viewCulling;
    // Frames of the engine (frameStarted): the views displayed in the last one
    private long frame;
    // Its references are dropped with the GL elements when GLResources is released
    private Texture whiteTexture;

    private final List<BatchContext> contexts = new ArrayList<>();
    private BatchContext last;
    // Of destroyed contexts: their buffers are deleted once another context is current
    private final List<BatchContext> orphaned = new ArrayList<>();
    // The batches of the views and their names (weak: a view no longer used takes its batch with it)
    private final Map<DrawBatch2D, String> views = new WeakHashMap<>();
    // The batch programs checked against their format: the program stamp checked, and whether it reads it
    private final Map<Shader, FormatCheck> formatChecks = new WeakHashMap<>();

    // The formats of the batch programs registered: their vertex arrays are made with the buffers of a mode
    private final List<BatchFormat> formats;
    // The GL resources of the engine (its shared geometry)
    private final GLResources glResources;
    // The table of a range drawn alone, reused
    private IntBuffer aloneTable = BufferUtils.createIntBuffer(1024);
    // The instances of a range drawn alone, reused
    private ByteBuffer aloneInstances = BufferUtils.createByteBuffer(256);

    private Batches2D(EBatch2DMode mode, boolean viewCulling, Collection<BatchFormat> formats,
                      GLResources glResources) {
        this.mode = Objects.requireNonNull(mode, "mode");
        this.viewCulling = viewCulling;
        this.formats = new ArrayList<>(new LinkedHashSet<>(formats));
        this.glResources = glResources;
    }

    /**
     * The batches of this engine, created with the mode and the view culling of its configuration and the batch
     * formats of its registry at the first call.
     */
    public static Batches2D of(Engine engine) {
        return GraphicsAccess.glResources().shared(engine.glResources(), Batches2D.class,
                () -> new Batches2D(engine.config().getBatch2DMode(), engine.config().isViewCulling2D(),
                        engine.registrations() == null ? List.of() : engine.registrations().batchFormats().values(),
                        engine.glResources()));
    }

    // The formats whose vertex arrays are made with the buffers of each mode (the others at their first draw)
    List<BatchFormat> formats() {
        return formats;
    }

    // The batches of the engine of these GL resources, created at its start
    public static Batches2D of(GLResources glResources) {
        return GraphicsAccess.glResources().shared(glResources, Batches2D.class, () -> {
            throw new IllegalStateException("The 2D batches are created at the start of the engine");
        });
    }

    /**
     * The white texture of the engine (EngineResources.WHITE_TEXTURE), referenced from the start of the engine to
     * its end: unit 0 of a batched draw whose program reads no texture, or whose material has none.
     */
    public Texture whiteTexture() {
        if (whiteTexture == null)
            throw new IllegalStateException("The white texture is taken once the resources of the engine are loaded");
        return whiteTexture;
    }

    // Once the batch of the engine is loaded (its white texture), before any scene draws
    public void acquireWhiteTexture(GLResources glResources, Resources resources) {
        if (whiteTexture == null)
            whiteTexture = (Texture) glResources.acquire(
                    resources.getResourceOrFallback(TextureData.class, EngineResources.WHITE_TEXTURE), true);
    }

    public BatchStateTable table() {
        return table;
    }

    /**
     * The current program of this batch program reads this format (BatchFormat.check), checked once per program
     * (a hot reload is checked again): otherwise one error line, and the draws of its shaders are drawn alone.
     */
    public boolean readsFormat(Shader program, BatchFormat format) {
        FormatCheck check = formatChecks.get(program);
        if (check == null || check.stamp != program.programStamp() || check.format != format) {
            String error = format.check(program.attributes());
            if (error != null)
                Logger.Error(Logger.CATEGORY_SHADERS, "Batch program " + program.getName() + ": " + error
                        + ", the shaders linked to it are drawn alone");
            check = new FormatCheck(program.programStamp(), format, error == null);
            formatChecks.put(program, check);
        }

        return check.reads;
    }

    private static final class FormatCheck {
        final long stamp;
        final BatchFormat format;
        final boolean reads;

        FormatCheck(long stamp, BatchFormat format, boolean reads) {
            this.stamp = stamp;
            this.format = format;
            this.reads = reads;
        }
    }

    // A frame of the engine starts, before its windows are displayed
    public void frameStarted() {
        ++frame;
        table.frameStarted();
        cullTools.frameStarted();
    }

    @Override
    public long frame() {
        return frame;
    }

    @Override
    public EBatch2DMode mode() {
        return mode;
    }

    @Override
    public ViewCullTools cullTools() {
        return cullTools;
    }

    @Override
    public boolean viewCulling() {
        return viewCulling;
    }

    // Takes effect at the next draw (a draw already written stays)
    public void setViewCulling(boolean viewCulling) {
        this.viewCulling = viewCulling;
    }

    /**
     * Takes effect at once: the draws waiting in the current context are sent first, the others at their flush with
     * the new mode. The buffers of the previous mode are deleted, those of the new one created in the current context
     * (the GL objects of the engine stay the same whatever the modes it went through).
     */
    public void setMode(EBatch2DMode mode) {
        Objects.requireNonNull(mode, "mode");
        if (mode == this.mode)
            return;

        GLContext.FlushCurrentDraws(CAUSE_MODE);
        this.mode = mode;
        if (GLContext.currentOrNull() == null)
            return;

        for (BatchContext batchContext : contexts)
            batchContext.keepUploaderOf(mode);
        prepare();
    }

    /**
     * The batch context of the current OpenGL context and the buffers of the mode, created now (at the start of the
     * engine, at the opening of a context): what a game draws later creates no GL object.
     */
    public void prepare() {
        BatchContext batchContext = target();
        if (mode.isBatched())
            batchContext.uploader();
        batchContext.prepareShared();
        List<BatchFormat> shared = new ArrayList<>();
        for (BatchFormat format : formats) {
            if (format.hasSharedGeometry())
                shared.add(format);
        }
        SharedGeometryBuffers.of(glResources).prepare(shared);
    }

    @Override
    public BatchContext target() {
        if (!orphaned.isEmpty())
            deleteOrphaned();

        GLContext context = GLContext.current();
        if (last != null && last.context() == context)
            return last;

        for (BatchContext batchContext : contexts) {
            if (batchContext.context() == context) {
                last = batchContext;
                return batchContext;
            }
        }

        IPendingDraws other = context.pendingDraws();
        if (other != null)
            throw new IllegalStateException("The OpenGL context " + context.getName()
                    + " already has draws of another engine");

        BatchContext created = new BatchContext(context, this);
        context.setPendingDraws(created);
        contexts.add(created);
        last = created;
        return created;
    }

    // A buffer of at least ints values for the table of a range drawn alone, cleared (reused by each draw)
    public IntBuffer aloneTable(int ints) {
        if (aloneTable.capacity() < ints)
            aloneTable = BufferUtils.createIntBuffer(Math.max(ints, aloneTable.capacity() * 2));
        aloneTable.clear();
        return aloneTable;
    }

    // A buffer of at least bytes bytes for the instances of a range drawn alone, cleared (reused by each draw)
    public ByteBuffer aloneInstances(int bytes) {
        if (aloneInstances.capacity() < bytes)
            aloneInstances = BufferUtils.createByteBuffer(Math.max(bytes, aloneInstances.capacity() * 2));
        aloneInstances.clear();
        return aloneInstances;
    }

    // The vertex arrays of the format deleted in every context (its shared geometry deleted)
    void forget(BatchFormat format) {
        GLContext.FlushCurrentDraws(CAUSE_FORGET);
        for (BatchContext batchContext : contexts)
            batchContext.forget(format);
    }

    // The batch contexts alive (command batch)
    public List<BatchContext> contexts() {
        return new ArrayList<>(contexts);
    }

    /** A batch of a view of this engine, named for the command batch (forgotten with its view). */
    public DrawBatch2D createBatch(String viewName) {
        DrawBatch2D batch = BatchAccess.drawBatch().create(this);
        views.put(batch, viewName);
        return batch;
    }

    /**
     * For the command batch: the mode, the table of the states, the contexts, the shared geometry of each format, and
     * each view with a batch (the counters of its last frame).
     */
    public JSONObject describe() {
        JSONArray viewArray = new JSONArray();
        for (Map.Entry<DrawBatch2D, String> view : views.entrySet())
            viewArray.put(BatchAccess.drawBatch().describe(view.getKey()).put("view", view.getValue()));

        JSONArray contextArray = new JSONArray();
        for (BatchContext batchContext : contexts)
            contextArray.put(new JSONObject().put("context", batchContext.context().getName())
                    .put("waitingView", batchContext.active() == null ? JSONObject.NULL
                            : views.getOrDefault(batchContext.active(), "?"))
                    .put("ringBlocks", batchContext.pendingRingBlocks()));

        return new JSONObject()
                .put("mode", mode.optionName())
                .put("viewCulling", viewCulling)
                .put("table", new JSONObject().put("materialParts", table.materialParts())
                        .put("materialPartsThreshold", table.materialPartsThreshold())
                        .put("cameras", table.cameras()).put("generation", table.generation())
                        .put("partsGeneration", table.partsGeneration()).put("resets", table.resets()))
                .put("contexts", contextArray)
                .put("sharedGeometry", SharedGeometryBuffers.of(glResources).describe())
                .put("views", viewArray);
    }

    void contextDestroyed(BatchContext batchContext) {
        contexts.remove(batchContext);
        if (last == batchContext)
            last = null;
        orphaned.add(batchContext);
    }

    private void deleteOrphaned() {
        for (BatchContext batchContext : orphaned)
            batchContext.delete(false);
        orphaned.clear();
    }

    // Called at the frames where nothing is sent (main window current): the buffers of the closed contexts go then
    @Override
    public void loadingIdle() {
        if (!orphaned.isEmpty() && GLContext.currentOrNull() != null)
            deleteOrphaned();
    }

    // GLResources released: the GL objects of every context (none when no context is current: freed with them)
    @Override
    public void delete() {
        boolean canDelete = GLContext.currentOrNull() != null;
        if (canDelete)
            deleteOrphaned();

        for (BatchContext batchContext : contexts) {
            if (batchContext.active() != null)
                BatchAccess.drawBatch().discard(batchContext.active());
            if (canDelete)
                batchContext.delete(!batchContext.context().isDestroyed());
            if (batchContext.context().pendingDraws() == batchContext)
                batchContext.context().setPendingDraws(null);
        }

        contexts.clear();
        orphaned.clear();
        last = null;
        whiteTexture = null;
        formatChecks.clear();
        table.delete();
    }
}
