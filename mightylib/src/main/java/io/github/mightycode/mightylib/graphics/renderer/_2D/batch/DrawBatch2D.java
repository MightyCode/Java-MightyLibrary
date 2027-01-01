package io.github.mightycode.mightylib.graphics.renderer._2D.batch;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchGeometry2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchSendEvent;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchStateTable;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.IBatchBackend;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.IBatchTarget;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.IBatchUploader;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.ViewCullTools;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.internal.IViewCutout;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.internal.IViewLight;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.NineSlice;
import io.github.mightycode.mightylib.graphics.renderer.internal.RendererAccess;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.EngineStats;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.scenes.camera.Camera;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EFlip;
import org.joml.Matrix4fc;
import org.joml.Vector2fc;
import org.joml.Vector4fc;
import org.json.JSONObject;
import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;


/**
 * The 2D draws of a view, sent together: each batched draw writes its vertices (already transformed) or its instances
 * in the format of the batch program of its state (BatchFormat) when it is asked, then the draws are sent at the next
 * barrier, neighbors of the same state in a single draw call. By default in the order they were asked (nothing sorted, a constant cost per draw); with a
 * sort key (setDrawSortKey), in the order of their keys inside each segment between two barriers.
 * <p>
 * Barriers (the draws asked before are sent): a renderer drawn alone, a clear of the view, a scissor, a framebuffer
 * bound, flush(), the end of the display of the view, too many draws (MAX_DRAWS), a full table of states. Code that calls OpenGL itself
 * between draws calls flush() first (like RenderState.invalidateContextState after).
 * <p>
 * Low level, for a renderer of its own: beginDraw with a state, then its values in the order of the attributes of its
 * format (put, putInt, putColor: each vertex, or each instance for a format with instances, is complete once its
 * last attribute is written; vertex writes one of BatchFormats.SPRITE, with the textureRegion and the flash of the
 * draw), the indices of its triangles (index, formats without instances), endDraw (or quad). A draw of a format of
 * shared geometry: beginShared with a range of the shared geometry (its vertices and triangles, sent once) and the
 * texels of the table of the draw it reserves, then its table (putTable) and its instances (put, putInt, putColor), endDraw.
 * <p>
 * View culling: a draw whose box is wholly outside the view of the camera of its state is not written (isCulled,
 * asked by the renderers and the drawing without renderer before they write). Main thread only.
 */
public final class DrawBatch2D {
    /**
     * Bytes of a vertex of BatchFormats.SPRITE: position (2 floats, transformed), texture coordinates, region of the
     * texture (4 floats), color, flash.
     */
    public static final int VERTEX_BYTES = BatchFormats.SPRITE.vertexBytes();
    /** Bytes of an instance of BatchFormats.SPRITE_INSTANCED (mode INSTANCED: quads of sprites as instances). */
    public static final int INSTANCE_BYTES = BatchFormats.SPRITE_INSTANCED.instanceBytes();
    /** Low bits of a sort key replaced by the index of the draw in its segment (IDrawSortKey). */
    public static final int CALL_INDEX_BITS = 24;
    public static final long CALL_INDEX_MASK = (1L << CALL_INDEX_BITS) - 1;
    /** Most draws of a segment: one more flushes the batch first (a barrier). */
    public static final int MAX_DRAWS = 1 << CALL_INDEX_BITS;
    /**
     * Texture unit of the table of the draws of a flush ({@link #beginShared}): a buffer texture GL_RGBA32UI, read in
     * GLSL by a {@code usamplerBuffer} set to this unit (the {@code "samplers"} of the entry in shaders.json) and
     * {@code texelFetch}, floats by {@code uintBitsToFloat}. Valid during the draw calls of the flush; never used by a
     * material.
     */
    public static final int TABLE_UNIT = 15;

    // Causes of the barriers that are not a renderer
    public static final String CAUSE_FLUSH = "flush";
    public static final String CAUSE_FULL = "full";
    public static final String CAUSE_SORT_KEY = "sortKey";
    public static final String CAUSE_TABLE_FULL = "tableFull";

    private static final boolean LITTLE_ENDIAN = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;
    private static final int[] QUAD_INDICES = {0, 3, 2, 0, 2, 1};

    // The mode, and the target of the context current when the batch starts
    private final IBatchBackend backend;
    // The lighting of the view of this batch, which sends its values to the programs of its lit runs (null: none)
    private IViewLight light;
    // The cutout image of the view of this batch, read by the programs of its cut runs (null: none)
    private IViewCutout cutout;
    // Set while the batch is started: from its first draw (or state) to its flush
    private IBatchTarget target;
    private BatchStateTable table;
    // Size of the viewport of the context when the batch started (margins in pixels of the view culling), and its
    // pixels per virtual pixel
    private int viewportWidth;
    private int viewportHeight;
    private int viewportScale = 1;

    // Vertices of every format: those of a draw start on a multiple of the size of its vertex (its index base)
    private ByteBuffer vertices = BufferUtils.createByteBuffer(256 * VERTEX_BYTES);
    private int vertexBytes;
    // Indices of the vertices (in the vertices of their format), in the order of the draws
    private IntBuffer indices = BufferUtils.createIntBuffer(384);
    private int indexCount;
    // Instances of the formats with instances, in the order of the draws
    private ByteBuffer instances = BufferUtils.createByteBuffer(64 * INSTANCE_BYTES);
    private int instanceBytes;
    // The buffer of the instances seen as ints (putInstances), and the buffer it was made from
    private IntBuffer instanceWords;
    private ByteBuffer instanceWordsOf;
    // The table of the draws of shared geometry: 4 ints per texel, in the order of the draws (never sorted)
    private IntBuffer tableData = BufferUtils.createIntBuffer(1024);
    private int tableValues;

    // The draw being asked
    private boolean inDraw;
    private int drawState;
    private int drawLayer;
    private float drawDepth;
    private BatchFormat drawFormat;
    private boolean drawInstanced;
    // Bytes of a vertex (or an instance) of the format, its values (kinds and offsets), the next one to write
    private int drawStride;
    private byte[] drawSlots;
    private int[] drawSlotOffsets;
    private int slot;
    // Bytes used when the draw began (before the padding of its first vertex), the vertex (or instance) written
    private int drawStartBytes;
    private int elementAt;
    // Formats without instances: its first vertex (index base), vertices and first index
    private int drawFirstVertex;
    private int drawVertexCount;
    private int drawFirstIndex;
    // Formats with instances: the byte of its first instance, its instances
    private int drawFirstInstanceByte;
    private int drawInstanceCount;
    // Formats of shared geometry: its range, the values of its table (from, written up to, reserved up to)
    private SharedRange drawRange;
    private int drawTableStart;
    private int drawTableAt;
    private int drawTableEnd;
    // beginDraw called by beginShared (a plain beginDraw of a format of shared geometry is refused)
    private boolean beginningShared;
    // The first value of the table of the last draw of shared geometry that reserved one in this flush, -1 when none
    private int previousTableStart = -1;
    // The entry of that draw (sorted segment), and whether the draw being written reads its table (a piece after it)
    private int previousTableEntry = -1;
    private boolean drawReadsPreviousTable;
    // Region of the texture written by vertex (left, right, top, bottom; no limit when right <= left), no limit at
    // each beginDraw
    private float regionLeft, regionRight, regionTop, regionBottom;
    // Flash written by vertex and triangles (RGBA in an int, the amount in the alpha), 0 at each beginDraw: no flash
    private int flash;

    // Draws of the segment
    private int drawCount;

    /*
     * Draw calls of the segment: in the order of the draws, built while they are asked; sorted, built at the flush. A
     * run of a format without instances: its first index and index count; with instances: the byte of its first
     * instance and its instance count.
     */
    private int[] runStates = new int[64];
    private int[] runFirsts = new int[64];
    private int[] runCounts = new int[64];
    // The range of the shared geometry of each run, null for the other formats
    private SharedRange[] runRanges = new SharedRange[64];
    private int runCount;

    // Sorted segment: the draws are kept, then sorted at the flush
    private IDrawSortKey sortKey;
    private int[] entryStates = new int[0];
    private int[] entryLayers = new int[0];
    private float[] entryDepths = new float[0];
    private int[] entryFirsts = new int[0];
    private int[] entryCounts = new int[0];
    private SharedRange[] entryRanges = new SharedRange[0];
    // The first entry of the pieces of one drawing (beginSharedWithPreviousTable) each piece belongs to, -1 for none:
    // regrouped by range, the pieces stay together and in their order
    private int[] entryChains = new int[0];
    private long[] keys = new long[0];
    // The keys of a group of equal keys regrouped by range (IDrawSortKey.groupsSharedRanges)
    private long[] groupKeys = new long[0];
    private IntBuffer sortedIndices;
    private ByteBuffer sortedInstances;
    private int sortedInstanceBytes;

    // Mode INSTANCED: the byte of the first instance of each run of sprite quads drawn as instances (-1: by vertices)
    private int[] runInstanceFirsts = new int[0];

    // Counters of the current frame of the view, and of the last one (rolled by endView)
    private final FrameCounters current = new FrameCounters();
    private final FrameCounters last = new FrameCounters();
    // The frame of the engine the view was last displayed in (endView), -1 before
    private long shownFrame = -1;

    // While the draws are sent: a barrier asked by what the sending does is not one
    private boolean sending;

    // The box of the draw tested by the view culling, reused
    private final ViewCullBounds cullBounds = new ViewCullBounds();

    // The other packages of the engine reach the members below through BatchAccess
    static {
        BatchAccess.setDrawBatch(new Access());
    }

    private static final class Access implements BatchAccess.IDrawBatchAccess {
        @Override
        public DrawBatch2D create(IBatchBackend backend) { return new DrawBatch2D(backend); }

        @Override
        public BatchStateTable stateTable(DrawBatch2D batch) { return batch.stateTable(); }

        @Override
        public void triangles(DrawBatch2D batch, int state, int layer, float depth, Matrix4fc model, float[] positions,
                              float[] textures, float[] colors, int vertexCount, int color, int[] triangleIndices,
                              int indexCount, Vector4fc region, int flash) {
            batch.triangles(state, layer, depth, model, positions, textures, colors, vertexCount, color,
                    triangleIndices, indexCount, region, flash);
        }

        @Override
        public boolean takesTriangles(DrawBatch2D batch, int state) { return batch.takesTriangles(state); }

        @Override
        public ViewCullBounds cullBounds(DrawBatch2D batch, int state, Matrix4fc model, Class<?> owner) {
            return batch.cullBounds(state, model, owner);
        }

        @Override
        public void barrier(DrawBatch2D batch, Object cause) { batch.barrier(cause); }

        @Override
        public void discard(DrawBatch2D batch) { batch.discard(); }

        @Override
        public void endView(DrawBatch2D batch) { batch.endView(); }

        @Override
        public JSONObject describe(DrawBatch2D batch) { return batch.describe(); }

        @Override
        public void setLight(DrawBatch2D batch, IViewLight light) {
            // The draws asked before are sent with the lighting they were asked with
            batch.flush();
            batch.light = light;
        }

        @Override
        public void setCutout(DrawBatch2D batch, IViewCutout cutout) {
            // The draws asked before are sent with the image they were asked with
            batch.flush();
            batch.cutout = cutout;
        }
    }

    /** A batch of a view (Scene, WindowView), with the mode and the targets of its engine. */
    DrawBatch2D(IBatchBackend backend) {
        this.backend = Objects.requireNonNull(backend, "backend");
    }

    /** How the draws are sent now (the mode of the engine). */
    public EBatch2DMode mode() {
        return backend.mode();
    }

    /** False in mode OFF: every renderer draws alone. */
    public boolean isEnabled() {
        return backend.mode().isBatched();
    }

    // ---- Order ----

    /**
     * The order of the draws (see IDrawSortKey), null for the order they are asked (the default). The draws waiting
     * are sent first.
     */
    public DrawBatch2D setDrawSortKey(IDrawSortKey sortKey) {
        if (sortKey != this.sortKey) {
            barrier(CAUSE_SORT_KEY);
            this.sortKey = sortKey;
        }

        return this;
    }

    public IDrawSortKey getDrawSortKey() {
        return sortKey;
    }

    // ---- Draws ----

    /**
     * The table of the states, with the batch started: the states of its draws are asked after this call (a
     * started batch keeps the ids valid until its flush). A table without room for one more state (BatchStateTable
     * .hasRoom) is emptied first: the draws waiting are sent (a barrier), then the batch starts again.
     */
    BatchStateTable stateTable() {
        start();
        if (!table.hasRoom()) {
            barrier(CAUSE_TABLE_FULL);
            start();
            if (!table.hasRoom())
                throw new IllegalStateException("The table of the 2D batch states is full and another batch has"
                        + " draws waiting: it can't be emptied");
        }

        return table;
    }

    private void start() {
        if (target != null)
            return;

        IBatchTarget newTarget = backend.target();
        // Flushes the batch that had draws waiting in this context: done before this one is started
        newTarget.begin(this);
        target = newTarget;
        table = newTarget.table();
        viewportWidth = newTarget.viewportWidth();
        viewportHeight = newTarget.viewportHeight();
        viewportScale = newTarget.viewportScale();
        table.batchStarted();
    }

    /** A draw of this state, layer 0 and depth 0: its values and indices follow, then endDraw. */
    public void beginDraw(int state) {
        beginDraw(state, 0, 0f);
    }

    /**
     * A draw of this state (asked to this batch, see stateTable): its values (in the format of the state) and indices
     * follow, then endDraw. Layer and depth are read by the sort key only.
     */
    public void beginDraw(int state, int layer, float depth) {
        if (inDraw)
            throw new IllegalStateException("beginDraw before the endDraw of the previous draw");
        if (drawCount == MAX_DRAWS) {
            // The batch stays started: the state asked by the caller stays valid
            current.countBarrier(CAUSE_FULL, sortKey != null);
            Engine.current().stats().countBatchBarrier();
            send(false);
        }

        start();
        if (!table.isCurrent(state))
            throw new IllegalArgumentException("State " + state + " unknown to the table of the batch: asked before"
                    + " a reset of the table (keep a state only until the next barrier), or not a state");

        inDraw = true;
        drawState = state;
        drawLayer = layer;
        drawDepth = depth;
        regionLeft = regionRight = regionTop = regionBottom = 0f;
        flash = 0;
        BatchFormat format = table.formatOf(state);
        if (format.hasSharedGeometry() != beginningShared) {
            inDraw = false;
            throw new IllegalArgumentException(beginningShared
                    ? "beginShared with a state of the batch format " + format.name() + ", without shared geometry"
                    : "beginDraw with a state of the batch format " + format.name()
                    + " of shared geometry: beginShared gives its range");
        }
        drawRange = null;
        drawReadsPreviousTable = false;
        if (format != drawFormat) {
            drawFormat = format;
            drawInstanced = format.hasInstances();
            drawStride = drawInstanced ? format.instanceBytes() : format.vertexBytes();
            drawSlots = format.slots(drawInstanced);
            drawSlotOffsets = format.slotOffsets(drawInstanced);
        }
        slot = 0;
        drawFirstIndex = indexCount;
        if (drawInstanced) {
            drawStartBytes = instanceBytes;
            drawFirstInstanceByte = instanceBytes;
            drawInstanceCount = 0;
        } else {
            drawStartBytes = vertexBytes;
            // The vertices of the draw start on a whole vertex of its format: their indices count in its size
            vertexBytes = (vertexBytes + drawStride - 1) / drawStride * drawStride;
            drawFirstVertex = vertexBytes / drawStride;
            drawVertexCount = 0;
        }
    }

    /**
     * A draw of instances of a range of the shared geometry, in a state whose format is the one of the range (asked to
     * this batch): reserves tableTexels texels of the table of the flush (0 for none) and returns the first one (the
     * table offset its instances usually carry in an attribute); then the table (putTable, all the texels reserved),
     * its instances (put, putInt, putColor, in the instance attributes of the format), endDraw. The draws of one state
     * are one draw call per run of instances of the same range. Layer and depth are read by the sort key only.
     *
     * @throws IllegalArgumentException a released range, a range of another format than the state, a table larger
     *                                  than a flush holds
     */
    public int beginShared(int state, int layer, float depth, SharedRange range, int tableTexels) {
        if (inDraw)
            throw new IllegalStateException("beginShared before the endDraw of the previous draw");
        Objects.requireNonNull(range, "range");
        if (range.isReleased())
            throw new IllegalArgumentException("Draw of a released shared range " + range);
        if (tableTexels < 0)
            throw new IllegalArgumentException("A table of " + tableTexels + " texels");
        start();
        int maxTexels = target.maxTableTexels();
        if (tableTexels > maxTexels)
            throw new IllegalArgumentException("A table of " + tableTexels + " texels: a flush holds " + maxTexels);
        if (tableTexels > maxTexels - tableValues / 4 && drawCount > 0) {
            // The batch stays started: the state asked by the caller stays valid
            current.countBarrier(CAUSE_FULL, sortKey != null);
            Engine.current().stats().countBatchBarrier();
            send(false);
        }

        beginningShared = true;
        try {
            beginDraw(state, layer, depth);
        } finally {
            beginningShared = false;
        }
        if (drawFormat != range.format()) {
            inDraw = false;
            throw new IllegalArgumentException("A shared range of the batch format " + range.format().name()
                    + " drawn in a state of the format " + drawFormat.name());
        }
        drawRange = range;
        drawTableStart = drawTableAt = tableValues;
        drawTableEnd = tableValues + tableTexels * 4;
        if (drawTableEnd > tableData.capacity())
            tableData = grow(tableData, tableValues, Math.max(tableData.capacity() * 2, drawTableEnd));
        tableValues = drawTableEnd;
        if (tableTexels > 0) {
            previousTableStart = drawTableStart;
            previousTableEntry = drawCount;
        }
        return drawTableStart / 4;
    }

    /**
     * A draw of instances of a range of the shared geometry that reads the table of the previous draw of shared
     * geometry which reserved one (the pieces of one drawing, such as the slices around a range of its own): no texel
     * reserved; returns the first texel of that table. Returns -1 without beginning a draw when that table can't be
     * read: none yet in the draws waiting, or the batch would be sent first (then call {@link #beginShared} and write
     * the table again). Then its instances, endDraw, as beginShared.
     *
     * @throws IllegalArgumentException a released range, a range of another format than the state
     */
    public int beginSharedWithPreviousTable(int state, int layer, float depth, SharedRange range) {
        if (inDraw)
            throw new IllegalStateException("beginSharedWithPreviousTable before the endDraw of the previous draw");
        Objects.requireNonNull(range, "range");
        if (range.isReleased())
            throw new IllegalArgumentException("Draw of a released shared range " + range);
        if (previousTableStart < 0 || target == null || drawCount == MAX_DRAWS)
            return -1;
        int tableStart = previousTableStart;
        beginningShared = true;
        try {
            beginDraw(state, layer, depth);
        } finally {
            beginningShared = false;
        }
        if (drawFormat != range.format()) {
            inDraw = false;
            throw new IllegalArgumentException("A shared range of the batch format " + range.format().name()
                    + " drawn in a state of the format " + drawFormat.name());
        }
        drawRange = range;
        drawTableStart = drawTableAt = drawTableEnd = tableValues;
        drawReadsPreviousTable = true;
        return tableStart / 4;
    }

    /** The next texel of the table of the draw (beginShared): 4 ints. */
    public void putTable(int x, int y, int z, int w) {
        if (!inDraw || drawRange == null)
            throw new IllegalStateException("putTable outside of beginShared and endDraw");
        if (drawTableAt == drawTableEnd)
            throw new IllegalStateException("putTable beyond the " + (drawTableEnd - drawTableStart) / 4
                    + " texels reserved by beginShared");
        IntBuffer out = tableData;
        int at = drawTableAt;
        out.put(at, x);
        out.put(at + 1, y);
        out.put(at + 2, z);
        out.put(at + 3, w);
        drawTableAt = at + 4;
    }

    /** The next texel of the table of the draw: 4 floats, read by uintBitsToFloat. */
    public void putTable(float x, float y, float z, float w) {
        putTable(Float.floatToRawIntBits(x), Float.floatToRawIntBits(y), Float.floatToRawIntBits(z),
                Float.floatToRawIntBits(w));
    }

    /** The next texels of the table of the draw: 4 ints each, from values[from]. */
    public void putTable(int[] values, int from, int texels) {
        if (!inDraw || drawRange == null)
            throw new IllegalStateException("putTable outside of beginShared and endDraw");
        int count = texels * 4;
        if (texels < 0 || from < 0 || from + count > values.length)
            throw new IllegalArgumentException(texels + " texels from " + from + " of " + values.length + " values");
        if (drawTableAt + count > drawTableEnd)
            throw new IllegalStateException("putTable beyond the " + (drawTableEnd - drawTableStart) / 4
                    + " texels reserved by beginShared");
        tableData.position(drawTableAt);
        tableData.put(values, from, count);
        tableData.clear();
        drawTableAt += count;
    }

    /** The format the draws of this state are written in (the one of its batch program), for a state of this batch. */
    public BatchFormat formatOf(int state) {
        start();
        return table.formatOf(state);
    }

    // The format of the draw being asked (the one of its state), null outside of a draw
    public BatchFormat drawFormat() {
        return inDraw ? drawFormat : null;
    }

    /** The next float value of the draw (an attribute FLOAT of its format, component by component). */
    public void put(float value) {
        int at = slotAt(BatchFormat.SLOT_FLOAT);
        (drawInstanced ? instances : vertices).putFloat(at, value);
        slotDone();
    }

    public void put(float first, float second) {
        put(first);
        put(second);
    }

    public void put(float first, float second, float third) {
        put(first);
        put(second);
        put(third);
    }

    public void put(float first, float second, float third, float fourth) {
        put(first);
        put(second);
        put(third);
        put(fourth);
    }

    /** The next int value of the draw (an attribute INT of its format, component by component). */
    public void putInt(int value) {
        int at = slotAt(BatchFormat.SLOT_INT);
        (drawInstanced ? instances : vertices).putInt(at, value);
        slotDone();
    }

    /**
     * The next attribute NORMALIZED_UBYTE of the draw, at once: RGBA in an int (Color4f.toIntRGBA), R in the first
     * byte read.
     */
    public void putColor(int rgba) {
        int at = slotAt(BatchFormat.SLOT_COLOR);
        // In memory R, G, B, A: read as 4 normalized bytes
        (drawInstanced ? instances : vertices).putInt(at, LITTLE_ENDIAN ? Integer.reverseBytes(rgba) : rgba);
        slotDone();
    }

    /**
     * Whole instances of the draw at once, checked once: {@code count} instances read from {@code data[from]}, one
     * int per 4 bytes of an instance of the format of the draw, in the order of its attributes (a float by
     * {@code Float.floatToRawIntBits}, an INT as it is, a NORMALIZED_UBYTE attribute as an int whose bytes are, in
     * the order of the memory, R, G, B, A: R in the low byte on a little-endian machine). Mixed freely with the
     * instances written value by value. Allocates nothing once the buffer of the batch is large enough.
     *
     * @throws IllegalStateException    outside of a draw, in a draw of a format without instances, or in the middle
     *                                  of an instance written value by value
     * @throws IllegalArgumentException when {@code data} does not hold {@code count} instances from {@code from}
     */
    public void putInstances(int[] data, int from, int count) {
        if (!inDraw)
            throw new IllegalStateException("Instances written outside of beginDraw and endDraw");
        if (!drawInstanced)
            throw new IllegalStateException("The batch format " + drawFormat.name() + " has no instances");
        if (slot != 0)
            throw new IllegalStateException("Instances written in the middle of an instance of the batch format "
                    + drawFormat.name() + " (" + drawSlots.length + " values each)");
        int words = drawStride / Integer.BYTES;
        if (from < 0 || count < 0 || (long) from + (long) count * words > data.length)
            throw new IllegalArgumentException(count + " instances of the batch format " + drawFormat.name() + " ("
                    + words + " ints each) from " + from + " do not fit in an array of " + data.length);
        if (count == 0)
            return;

        int bytes = count * drawStride;
        if (instanceBytes + bytes > instances.capacity())
            instances = grow(instances, instanceBytes, Math.max(instances.capacity() * 2, instanceBytes + bytes));
        if (instanceWordsOf != instances) {
            // The same bytes as ints of the order of the machine, made again when the buffer grows
            instanceWordsOf = instances;
            instanceWords = instances.duplicate().order(ByteOrder.nativeOrder()).clear().asIntBuffer();
        }
        instanceWords.position(instanceBytes / Integer.BYTES);
        instanceWords.put(data, from, count * words);
        instanceBytes += bytes;
        drawInstanceCount += count;
    }

    // The byte of the next value, checked against the kind of the format; room made for its vertex (or instance)
    private int slotAt(byte kind) {
        if (!inDraw)
            throw new IllegalStateException("Value written outside of beginDraw and endDraw");
        if (drawSlots[slot] != kind)
            throw new IllegalStateException("Value " + slot + " of a " + (drawInstanced ? "instance" : "vertex")
                    + " of the batch format " + drawFormat.name() + " is not a " + SlotName(kind) + " but a "
                    + SlotName(drawSlots[slot]));

        if (slot == 0) {
            if (drawInstanced) {
                if (instanceBytes + drawStride > instances.capacity())
                    instances = grow(instances, instanceBytes, Math.max(instances.capacity() * 2,
                            instanceBytes + drawStride));
                elementAt = instanceBytes;
            } else {
                if (vertexBytes + drawStride > vertices.capacity())
                    vertices = grow(vertices, vertexBytes, Math.max(vertices.capacity() * 2, vertexBytes + drawStride));
                elementAt = vertexBytes;
            }
        }

        return elementAt + drawSlotOffsets[slot];
    }

    private static String SlotName(byte kind) {
        return kind == BatchFormat.SLOT_FLOAT ? "float (put)" : kind == BatchFormat.SLOT_INT ? "int (putInt)"
                : "color (putColor)";
    }

    // The value is written: the last one of a vertex (or an instance) completes it
    private void slotDone() {
        if (++slot < drawSlots.length)
            return;

        slot = 0;
        if (drawInstanced) {
            instanceBytes += drawStride;
            ++drawInstanceCount;
        } else {
            vertexBytes += drawStride;
            ++drawVertexCount;
        }
    }

    /**
     * The region of the texture the next vertices of the draw are limited to (written by vertex), in texture
     * coordinates, min then max even for a flipped draw: the batch shader reads only inside it (the outer rows and
     * columns of the region whole, never a texel of a neighbor region). No limit when {@code right <= left}, the region of
     * each new draw (beginDraw). Several regions in one draw: each vertex has the region set before it.
     */
    public void textureRegion(float left, float right, float top, float bottom) {
        if (!inDraw)
            throw new IllegalStateException("textureRegion outside of beginDraw and endDraw");

        regionLeft = left;
        regionRight = right;
        regionTop = top;
        regionBottom = bottom;
    }

    /**
     * The flash of the next vertices of the draw (written by vertex): a color as RGBA in an int (Color4f.toIntRGBA)
     * whose alpha is the amount, from 0 (the draw unchanged, the flash of each new draw) to 255 (the color alone). The
     * batch shader mixes the textured and colored draw towards it, its alpha kept.
     */
    public void flash(int rgba) {
        if (!inDraw)
            throw new IllegalStateException("flash outside of beginDraw and endDraw");

        flash = rgba;
    }

    /**
     * A vertex of a draw in BatchFormats.SPRITE (or a format with the same values): position (transformed: world
     * units of the camera of the state), texture coordinates, and color as RGBA in an int (Color4f.toIntRGBA),
     * multiplied with the texture by the batch shader; with the textureRegion and the flash of the draw.
     */
    public void vertex(float x, float y, float u, float v, int rgba) {
        if (!inDraw)
            throw new IllegalStateException("vertex outside of beginDraw and endDraw");

        if (drawFormat == BatchFormats.SPRITE && slot == 0) {
            if (vertexBytes + VERTEX_BYTES > vertices.capacity())
                vertices = grow(vertices, vertexBytes, vertices.capacity() * 2);

            int at = vertexBytes;
            vertices.putFloat(at, x);
            vertices.putFloat(at + 4, y);
            vertices.putFloat(at + 8, u);
            vertices.putFloat(at + 12, v);
            vertices.putFloat(at + 16, regionLeft);
            vertices.putFloat(at + 20, regionRight);
            vertices.putFloat(at + 24, regionTop);
            vertices.putFloat(at + 28, regionBottom);
            // In memory R, G, B, A: read as 4 normalized bytes
            vertices.putInt(at + 32, LITTLE_ENDIAN ? Integer.reverseBytes(rgba) : rgba);
            vertices.putInt(at + 36, LITTLE_ENDIAN ? Integer.reverseBytes(flash) : flash);
            vertexBytes += VERTEX_BYTES;
            ++drawVertexCount;
        } else {
            put(x, y, u, v);
            put(regionLeft, regionRight, regionTop, regionBottom);
            putColor(rgba);
            putColor(flash);
        }
    }

    /** An index of a triangle of the draw: a vertex of this draw, 0 for its first one. */
    public void index(int vertexOfDraw) {
        if (!inDraw)
            throw new IllegalStateException("index outside of beginDraw and endDraw");
        if (drawInstanced)
            throw new IllegalStateException("index in a draw of the batch format " + drawFormat.name()
                    + ": its instances are drawn as its template");
        if (slot != 0)
            throw new IllegalStateException("index in the middle of a vertex of the batch format " + drawFormat.name());
        if (vertexOfDraw < 0 || vertexOfDraw >= drawVertexCount)
            throw new IllegalArgumentException("Index " + vertexOfDraw + " of a draw of " + drawVertexCount
                    + " vertices: the vertices come before the indices");

        putIndex(drawFirstVertex + vertexOfDraw);
    }

    private void putIndex(int vertex) {
        if (indexCount == indices.capacity())
            indices = grow(indices, indexCount, indices.capacity() * 2);

        indices.put(indexCount++, vertex);
    }

    /**
     * Ends the draw: a draw without index (without instance for a format with instances) draws nothing (its values
     * are dropped). Ended in the middle of a vertex (or an instance): dropped, IllegalStateException.
     */
    public void endDraw() {
        if (!inDraw)
            throw new IllegalStateException("endDraw without beginDraw");

        inDraw = false;
        if (slot != 0) {
            slot = 0;
            dropDraw();
            throw new IllegalStateException("endDraw in the middle of a " + (drawInstanced ? "instance" : "vertex")
                    + " of the batch format " + drawFormat.name() + " (" + drawSlots.length + " values each)");
        }

        if (drawRange != null && drawTableAt != drawTableEnd) {
            dropDraw();
            throw new IllegalStateException("endDraw with " + (drawTableEnd - drawTableAt) / 4 + " texels of the table"
                    + " reserved by beginShared not written");
        }

        int count = drawInstanced ? drawInstanceCount : indexCount - drawFirstIndex;
        if (count == 0) {
            dropDraw();
            return;
        }

        int first = drawInstanced ? drawFirstInstanceByte : drawFirstIndex;
        if (sortKey == null) {
            // Same state (and range) as the previous draw, and its data right after: the same draw call
            int last = runCount - 1;
            if (last >= 0 && runStates[last] == drawState && runRanges[last] == drawRange
                    && (!drawInstanced || runFirsts[last] + runCounts[last] * drawStride == first))
                runCounts[last] += count;
            else
                addRun(drawState, first, count, drawRange);
        } else {
            addEntry(first, count);
        }

        // What the draw wrote: its vertices and indices, or its instances (and its table)
        current.countWritten(drawFormat, drawInstanced
                ? (long) drawInstanceCount * drawStride + (long) (drawTableEnd - drawTableStart) * Integer.BYTES
                : (long) drawVertexCount * drawStride + (long) (indexCount - drawFirstIndex) * Integer.BYTES);
        ++drawCount;
        ++current.draws;
    }

    // The values and indices of the draw being ended are dropped
    private void dropDraw() {
        if (drawInstanced)
            instanceBytes = drawStartBytes;
        else
            vertexBytes = drawStartBytes;
        indexCount = drawFirstIndex;
        if (drawRange != null) {
            if (drawTableEnd > drawTableStart)
                previousTableStart = -1;
            tableValues = drawTableStart;
            drawRange = null;
        }
    }

    /**
     * A quad of this state (BatchFormats.SPRITE): its corners in order around it (triangles 0 3 2 and 0 2 1, like
     * RectangularFace), each with its texture coordinates, one color; the texture not limited to a region.
     */
    public void quad(int state, int layer, float depth,
                     float x0, float y0, float u0, float v0,
                     float x1, float y1, float u1, float v1,
                     float x2, float y2, float u2, float v2,
                     float x3, float y3, float u3, float v3,
                     int rgba) {
        quad(state, layer, depth, x0, y0, u0, v0, x1, y1, u1, v1, x2, y2, u2, v2, x3, y3, u3, v3, rgba, 0f, 0f, 0f, 0f);
    }

    /** The same quad limited to a region of the texture (textureRegion: left, right, top, bottom). */
    public void quad(int state, int layer, float depth,
                     float x0, float y0, float u0, float v0,
                     float x1, float y1, float u1, float v1,
                     float x2, float y2, float u2, float v2,
                     float x3, float y3, float u3, float v3,
                     int rgba, float regionLeft, float regionRight, float regionTop, float regionBottom) {
        beginDraw(state, layer, depth);
        textureRegion(regionLeft, regionRight, regionTop, regionBottom);
        vertex(x0, y0, u0, v0, rgba);
        vertex(x1, y1, u1, v1, rgba);
        vertex(x2, y2, u2, v2, rgba);
        vertex(x3, y3, u3, v3, rgba);
        for (int index : QUAD_INDICES)
            putIndex(drawFirstVertex + index);
        endDraw();
    }

    /**
     * One draw of triangles at once (the draws of the renderers of the engine): vertexCount vertices, their positions
     * by pairs transformed by model, their texture coordinates by pairs (null: 0, 0, the white texture), their colors
     * as RGBA floats in 0..1 by 4 (null: color, RGBA in an int, for all), then indexCount indices of these vertices;
     * the texture not limited to a region.
     * Checked once for the whole draw; in BatchFormats.SPRITE written straight in the buffers, in another format of the
     * same values (x, y, u, v, region, color, flash) value by value like vertex.
     * @throws IllegalArgumentException an index outside of the vertices, arrays too short, or a state whose format has
     * other values or instances (nothing written)
     * @throws IllegalStateException in the middle of another draw
     */
    void triangles(int state, int layer, float depth, Matrix4fc model, float[] positions, float[] textures,
                          float[] colors, int vertexCount, int color, int[] triangleIndices, int indexCount) {
        triangles(state, layer, depth, model, positions, textures, colors, vertexCount, color, triangleIndices,
                indexCount, null, 0);
    }

    // The draws of this state take the vertices of triangles and vertex: the values of SPRITE, no instance (a program
    // of another format bound to the shader of a renderer that writes them: the renderer draws alone)
    boolean takesTriangles(int state) {
        BatchFormat format = formatOf(state);
        return format == BatchFormats.SPRITE || format.hasSpriteValues();
    }

    /**
     * The same draw limited to a region of the texture: left, right, top, bottom in its x, y, z, w (textureRegion),
     * null for no limit; with a flash (as in flash, 0 for none).
     */
    void triangles(int state, int layer, float depth, Matrix4fc model, float[] positions, float[] textures,
                          float[] colors, int vertexCount, int color, int[] triangleIndices, int indexCount,
                          Vector4fc region, int flash) {
        if (vertexCount < 0 || indexCount < 0 || positions.length < 2 * vertexCount
                || (textures != null && textures.length < 2 * vertexCount)
                || (colors != null && colors.length < 4 * vertexCount) || triangleIndices.length < indexCount)
            throw new IllegalArgumentException("A draw of " + vertexCount + " vertices and " + indexCount
                    + " indices with arrays too short");

        beginDraw(state, layer, depth);
        if (drawFormat != BatchFormats.SPRITE && !drawFormat.hasSpriteValues()) {
            // Checked before any value: a value refused by put would leave the draw open
            inDraw = false;
            dropDraw();
            throw new IllegalArgumentException("A draw of triangles in the batch format " + drawFormat.name()
                    + ": its vertices are not x, y, u, v, region, color, flash, or it has instances");
        }
        float m00 = model.m00(), m10 = model.m10(), m30 = model.m30();
        float m01 = model.m01(), m11 = model.m11(), m31 = model.m31();
        float left = 0f, right = 0f, top = 0f, bottom = 0f;
        if (region != null) {
            left = region.x();
            right = region.y();
            top = region.z();
            bottom = region.w();
        }
        if (drawFormat != BatchFormats.SPRITE) {
            for (int i = 0; i < vertexCount; ++i) {
                float x = positions[2 * i], y = positions[2 * i + 1];
                put(m00 * x + m10 * y + m30, m01 * x + m11 * y + m31, textures == null ? 0f : textures[2 * i],
                        textures == null ? 0f : textures[2 * i + 1]);
                put(left, right, top, bottom);
                putColor(colors == null ? color : BatchGeometry2D.PackRGBA(colors, 4 * i));
                putColor(flash);
            }
        } else {
            int bytes = vertexCount * VERTEX_BYTES;
            if (vertexBytes + bytes > vertices.capacity())
                vertices = grow(vertices, vertexBytes, Math.max(vertices.capacity() * 2, vertexBytes + bytes));

            ByteBuffer out = vertices;
            int at = vertexBytes;
            int packed = LITTLE_ENDIAN ? Integer.reverseBytes(color) : color;
            int packedFlash = LITTLE_ENDIAN ? Integer.reverseBytes(flash) : flash;
            for (int i = 0; i < vertexCount; ++i, at += VERTEX_BYTES) {
                float x = positions[2 * i], y = positions[2 * i + 1];
                out.putFloat(at, m00 * x + m10 * y + m30);
                out.putFloat(at + 4, m01 * x + m11 * y + m31);
                out.putFloat(at + 8, textures == null ? 0f : textures[2 * i]);
                out.putFloat(at + 12, textures == null ? 0f : textures[2 * i + 1]);
                out.putFloat(at + 16, left);
                out.putFloat(at + 20, right);
                out.putFloat(at + 24, top);
                out.putFloat(at + 28, bottom);
                if (colors != null) {
                    int rgba = BatchGeometry2D.PackRGBA(colors, 4 * i);
                    packed = LITTLE_ENDIAN ? Integer.reverseBytes(rgba) : rgba;
                }
                // In memory R, G, B, A: read as 4 normalized bytes
                out.putInt(at + 32, packed);
                out.putInt(at + 36, packedFlash);
            }
            vertexBytes = at;
            drawVertexCount = vertexCount;
        }

        if (indexCount + this.indexCount > indices.capacity())
            indices = grow(indices, this.indexCount, Math.max(indices.capacity() * 2, this.indexCount + indexCount));
        IntBuffer out = indices;
        int first = drawFirstVertex, at = this.indexCount;
        // Negative when any index is outside of 0 .. vertexCount - 1
        int outside = 0;
        for (int i = 0; i < indexCount; ++i) {
            int index = triangleIndices[i];
            outside |= index | (vertexCount - 1 - index);
            out.put(at + i, first + index);
        }
        if (outside < 0) {
            inDraw = false;
            dropDraw();
            throw new IllegalArgumentException("An index of a draw of " + vertexCount + " vertices is outside of them");
        }

        this.indexCount = at + indexCount;
        endDraw();
    }

    private void addRun(int state, int first, int count, SharedRange range) {
        if (runCount == runStates.length) {
            int size = runStates.length * 2;
            runStates = Arrays.copyOf(runStates, size);
            runFirsts = Arrays.copyOf(runFirsts, size);
            runCounts = Arrays.copyOf(runCounts, size);
            runRanges = Arrays.copyOf(runRanges, size);
        }

        runStates[runCount] = state;
        runFirsts[runCount] = first;
        runCounts[runCount] = count;
        runRanges[runCount] = range;
        ++runCount;
    }

    private void addEntry(int first, int count) {
        if (drawCount == entryStates.length) {
            int size = Math.max(64, entryStates.length * 2);
            entryStates = Arrays.copyOf(entryStates, size);
            entryLayers = Arrays.copyOf(entryLayers, size);
            entryDepths = Arrays.copyOf(entryDepths, size);
            entryFirsts = Arrays.copyOf(entryFirsts, size);
            entryCounts = Arrays.copyOf(entryCounts, size);
            entryRanges = Arrays.copyOf(entryRanges, size);
            entryChains = Arrays.copyOf(entryChains, size);
            keys = Arrays.copyOf(keys, size);
        }

        // A piece after the first of a drawing: in the chain of that first piece, which becomes one
        entryChains[drawCount] = -1;
        if (drawReadsPreviousTable) {
            entryChains[previousTableEntry] = previousTableEntry;
            entryChains[drawCount] = previousTableEntry;
        }

        entryStates[drawCount] = drawState;
        entryLayers[drawCount] = drawLayer;
        entryDepths[drawCount] = drawDepth;
        entryFirsts[drawCount] = first;
        entryCounts[drawCount] = count;
        entryRanges[drawCount] = drawRange;
        // Computed when the draw is asked: the function reads values that may change before the flush
        keys[drawCount] = (sortKey.key(drawLayer, drawDepth, drawState) & ~CALL_INDEX_MASK) | drawCount;
    }

    // ---- View culling ----

    /** The view culling of the engine is on (EngineConfig.setViewCulling2D, Engine.setViewCulling2D). */
    public boolean isViewCulling() {
        return backend.viewCulling();
    }

    /**
     * The box reused by the draws of this batch, cleared for a draw of this state (asked to this batch): its model
     * matrix, the class of what draws, the size of a pixel of the camera of the state in the viewport.
     */
    ViewCullBounds cullBounds(int state, Matrix4fc model, Class<?> owner) {
        cullBounds.clear(model, owner);
        if (table == null || !table.isCurrent(state))
            return cullBounds;

        cullBounds.pixelScale(viewportScale);
        int camera = BatchStateTable.cameraOf(state);
        if (table.hasViewBox(camera) && viewportWidth > 0 && viewportHeight > 0) {
            float clipX = 2f / viewportWidth, clipY = 2f / viewportHeight;
            cullBounds.pixelToWorld(table.clipToWorld(camera, 0) * clipX, table.clipToWorld(camera, 2) * clipX,
                    table.clipToWorld(camera, 1) * clipY, table.clipToWorld(camera, 3) * clipY);
        }
        return cullBounds;
    }

    /**
     * The view culling of a draw of this state, before it is written: true when its box, margins included, is wholly
     * outside the box of the view of the camera of the state (a box that touches it is not), the draw is then not
     * written. False without box (counted as such), for a camera that is not an affine 2D transform (a perspective)
     * or a local box with such a model matrix, and when the view culling of the engine is off
     * (EngineConfig.setViewCulling2D; nothing counted then). The margin of the material part of the state
     * ("cullMargin" of its shaders) is added; margins in pixels use the viewport of the context when the batch
     * started.
     */
    public boolean isCulled(int state, ViewCullBounds bounds) {
        if (!backend.viewCulling())
            return false;

        start();
        if (!table.isCurrent(state))
            throw new IllegalArgumentException("State " + state + " unknown to the table of the batch");
        if (bounds == null || !bounds.hasBox()) {
            ++current.cullNoBounds;
            current.countNoBounds(bounds == null ? null : bounds.owner());
            return false;
        }

        ++current.cullTested;
        int camera = BatchStateTable.cameraOf(state);
        if (!table.hasViewBox(camera))
            return false;

        float minX = bounds.minX(), minY = bounds.minY(), maxX = bounds.maxX(), maxY = bounds.maxY();
        Matrix4fc model = bounds.model();
        if (bounds.isLocal() && model != null) {
            // Draws at z 0: an affine transform of the plane when w stays 1
            if (model.m03() != 0f || model.m13() != 0f || model.m33() != 1f)
                return false;

            // The box of the 4 transformed corners: center transformed, half extents by the absolute linear part
            float centerX = (minX + maxX) * 0.5f, centerY = (minY + maxY) * 0.5f;
            float halfX = (maxX - minX) * 0.5f, halfY = (maxY - minY) * 0.5f;
            float worldX = model.m00() * centerX + model.m10() * centerY + model.m30();
            float worldY = model.m01() * centerX + model.m11() * centerY + model.m31();
            float extentX = Math.abs(model.m00()) * halfX + Math.abs(model.m10()) * halfY;
            float extentY = Math.abs(model.m01()) * halfX + Math.abs(model.m11()) * halfY;
            minX = worldX - extentX;
            maxX = worldX + extentX;
            minY = worldY - extentY;
            maxY = worldY + extentY;
        }

        float marginX = bounds.worldMargin() + table.cullMarginOf(state), marginY = marginX;
        float pixels = bounds.pixelMargin();
        // World units of a pixel of the viewport along x and y (the box of a pixel, for a turned camera)
        float pixelX = 0f, pixelY = 0f;
        if (viewportWidth > 0 && viewportHeight > 0) {
            float clipX = 2f / viewportWidth, clipY = 2f / viewportHeight;
            pixelX = Math.abs(table.clipToWorld(camera, 0)) * clipX + Math.abs(table.clipToWorld(camera, 1)) * clipY;
            pixelY = Math.abs(table.clipToWorld(camera, 2)) * clipX + Math.abs(table.clipToWorld(camera, 3)) * clipY;
        } else if (pixels > 0f) {
            return false;
        }

        marginX += pixels * pixelX;
        marginY += pixels * pixelY;

        float viewMinX = table.viewMinX(camera), viewMinY = table.viewMinY(camera);
        float viewMaxX = table.viewMaxX(camera), viewMaxY = table.viewMaxY(camera);
        ViewCullTools tools = backend.cullTools();
        boolean tooled = tools != null && tools.active();
        if (tooled) {
            float[] frozen = tools.frozenBox(table.viewSourceOf(camera));
            if (frozen != null) {
                viewMinX = frozen[0];
                viewMinY = frozen[1];
                viewMaxX = frozen[2];
                viewMaxY = frozen[3];
            }
            // The test zone reduced on each side
            viewMinX += tools.inset() * pixelX;
            viewMaxX -= tools.inset() * pixelX;
            viewMinY += tools.inset() * pixelY;
            viewMaxY -= tools.inset() * pixelY;
        }

        boolean culled = maxX + marginX < viewMinX || minX - marginX > viewMaxX
                || maxY + marginY < viewMinY || minY - marginY > viewMaxY;
        if (culled)
            ++current.culled;
        if (tooled)
            reportCulling(tools, state, bounds.owner(), minX - marginX, minY - marginY, maxX + marginX,
                    maxY + marginY, culled);
        return culled;
    }

    // The tools of the culling see the draw: listed when culled, its box drawn by the debug drawings of the view
    private void reportCulling(ViewCullTools tools, int state, Class<?> owner, float minX, float minY, float maxX,
                               float maxY, boolean culled) {
        int camera = BatchStateTable.cameraOf(state);
        if (culled)
            tools.recordCulled(owner == null ? "?" : owner.getName(), minX, minY, maxX, maxY, camera);

        if (tools.isShow() && table.viewSourceOf(camera) == Views.current().camera2D().getView().getObject())
            Views.current().debugDraw().rect(minX, minY, maxX - minX, maxY - minY,
                    culled ? SHOWN_CULLED : SHOWN_DRAWN);
    }

    private static final Color4f SHOWN_DRAWN = new Color4f(0.1f, 1f, 0.2f, 1f);
    private static final Color4f SHOWN_CULLED = new Color4f(1f, 0.15f, 0.1f, 1f);

    // ---- Drawing without renderer ----

    /** The state of draws of this material with the 2D camera of the current view (see state(Material, Camera)). */
    public int state(Material material) {
        return state(material, Views.current().camera2D());
    }

    /**
     * The state of draws of this material seen through this camera, in the color mode of the material and the
     * current view, lit when the camera is the one of the 2D lighting of the view (ELightReception2D.INHERIT): see
     * state(Material, Camera, ELightReception2D).
     */
    public int state(Material material, Camera camera) {
        return state(material, camera, ELightReception2D.INHERIT);
    }

    /**
     * The state of draws of this material seen through this camera, in the color mode of the material and the
     * current view, receiving the 2D lighting of the view as asked: -1 when the material can't be batched now (its
     * shader, its texture or the batch shader still loading, or a shader without batch equivalent, "batch" in
     * shaders.json). Valid until the next barrier: asked again after.
     */
    public int state(Material material, Camera camera, ELightReception2D reception) {
        Objects.requireNonNull(material, "material");
        Objects.requireNonNull(reception, "reception");
        BatchStateTable stateTable = stateTable();
        int part = RendererAccess.material().batchPart(material, stateTable);
        if (part < 0)
            return -1;

        // The values of the matrices of the camera themselves (the getters of matrices give copies), tracked
        IView current = Views.current();
        boolean linear = current.engine().colors().resolve(material.getColorSpace(), current.colorSpace()).isLinear();
        int state = stateTable.state(part, stateTable.camera(camera.getProjection(), camera.getView()), linear);
        return light == null ? state : BatchStateTable.withLight(state,
                light.mode(reception, camera.getProjection(), camera.getView()));
    }

    /**
     * A rectangle of the main texture of the material (the texture a texture shader reads; colorShape2D reads
     * none: a colored rectangle), like a RectangleRenderer: size in world units, its reference point (0 to 1 of its
     * size, 0 0 for the top left corner) placed at position, turned by rotation (radians) around it, the part of
     * the texture region (u0, v0, u1, v1 in its x, y, z, w, read only inside it like
     * RectangleRenderer.setTextureRegion; null for the whole texture, without limit), flipped like
     * RectangleRenderer.setTextureFlip, multiplied by color (null for white). False when the material can't be
     * batched now (nothing drawn); true when drawn, or culled (outside the view: nothing written).
     */
    public boolean drawRegion(Material material, Vector2fc position, Vector2fc size, Vector2fc reference,
                              float rotation, Vector4fc region, EFlip flip, Color4f color) {
        return drawRegion(material, position, size, reference, rotation, region, flip, color, 0, 0f);
    }

    // The same with the layer and the depth of the draw, for the sort key of the view
    public boolean drawRegion(Material material, Vector2fc position, Vector2fc size, Vector2fc reference,
                              float rotation, Vector4fc region, EFlip flip, Color4f color, int layer, float depth) {
        int state = state(material);
        if (state < 0)
            return false;

        float width = size.x(), height = size.y();
        float left = -(reference == null ? 0 : reference.x()) * width;
        float top = -(reference == null ? 0 : reference.y()) * height;
        float cos = (float) Math.cos(rotation), sin = (float) Math.sin(rotation);
        float px = position.x(), py = position.y();

        float u0 = region == null ? 0 : region.x(), v0 = region == null ? 0 : region.y();
        float u1 = region == null ? 1 : region.z(), v1 = region == null ? 1 : region.w();
        // Read only inside the region (the whole texture: no limit, a repeated texture stays possible)
        float limitLeft = region == null ? 0 : Math.min(u0, u1), limitRight = region == null ? 0 : Math.max(u0, u1);
        float limitTop = Math.min(v0, v1), limitBottom = Math.max(v0, v1);
        // Like RectangularFace: a flip is named by its axis, Horizontal mirrors the rows (v), Vertical the columns (u)
        if (flip == EFlip.Horizontal || flip == EFlip.HorizontalVertical) {
            float v = v0;
            v0 = v1;
            v1 = v;
        }
        if (flip == EFlip.Vertical || flip == EFlip.HorizontalVertical) {
            float u = u0;
            u0 = u1;
            u1 = u;
        }

        // Corners in the order of RectangleRenderer: (0, h), (0, 0), (w, 0), (w, h)
        float x0 = left, y0 = top + height, x1 = left, y1 = top;
        float x2 = left + width, y2 = top, x3 = left + width, y3 = top + height;
        float wx0 = px + cos * x0 - sin * y0, wy0 = py + sin * x0 + cos * y0;
        float wx1 = px + cos * x1 - sin * y1, wy1 = py + sin * x1 + cos * y1;
        float wx2 = px + cos * x2 - sin * y2, wy2 = py + sin * x2 + cos * y2;
        float wx3 = px + cos * x3 - sin * y3, wy3 = py + sin * x3 + cos * y3;
        if (cornersCulled(state, wx0, wy0, wx1, wy1, wx2, wy2, wx3, wy3))
            return true;

        quad(state, layer, depth,
                wx0, wy0, u0, v1,
                wx1, wy1, u0, v0,
                wx2, wy2, u1, v0,
                wx3, wy3, u1, v1,
                color == null ? -1 : color.toIntRGBA(), limitLeft, limitRight, limitTop, limitBottom);
        drawnOutsideRenderer();
        return true;
    }

    /** A rectangle of the whole texture of the material (or of its color), its top left corner at position. */
    public boolean drawRectangle(Material material, Vector2fc position, Vector2fc size, Color4f color) {
        return drawRegion(material, position, size, null, 0f, null, EFlip.None, color, 0, 0f);
    }

    /**
     * Any quad of the material: its 4 corners (x, y pairs, in order around it: triangles 0 3 2 and 0 2 1), their
     * texture coordinates (u, v pairs), one color (null for white). False when the material can't be batched now,
     * true when drawn or culled.
     */
    public boolean drawQuad(Material material, float[] corners, float[] textureCoordinates, Color4f color,
                            int layer, float depth) {
        if (corners.length != 8 || textureCoordinates.length != 8)
            throw new IllegalArgumentException("A quad has 4 corners and 4 texture coordinates (8 floats each)");

        int state = state(material);
        if (state < 0)
            return false;
        if (cornersCulled(state, corners[0], corners[1], corners[2], corners[3], corners[4], corners[5], corners[6],
                corners[7]))
            return true;

        quad(state, layer, depth,
                corners[0], corners[1], textureCoordinates[0], textureCoordinates[1],
                corners[2], corners[3], textureCoordinates[2], textureCoordinates[3],
                corners[4], corners[5], textureCoordinates[4], textureCoordinates[5],
                corners[6], corners[7], textureCoordinates[6], textureCoordinates[7],
                color == null ? -1 : color.toIntRGBA());
        drawnOutsideRenderer();
        return true;
    }

    /**
     * The parts of a nine-slice of the main texture of the material seen through this camera (its destination in
     * world units of the camera), in one draw, multiplied by color (null for white). False when the material can't
     * be batched now (nothing drawn); true when drawn, culled or empty.
     */
    public boolean drawNineSlice(Material material, Camera camera, NineSlice slice, Color4f color,
                                 int layer, float depth) {
        int state = state(material, camera);
        if (state < 0)
            return false;
        if (slice.count() == 0)
            return true;

        float left = slice.destinationLeft(), top = slice.destinationTop();
        float right = slice.destinationRight(), bottom = slice.destinationBottom();
        if (cornersCulled(state, left, bottom, left, top, right, top, right, bottom))
            return true;

        nineSlice(state, layer, depth, slice, color == null ? -1 : color.toIntRGBA());
        drawnOutsideRenderer();
        return true;
    }

    /**
     * The parts of a nine-slice in one draw of this state (BatchFormats.SPRITE): each a quad like quad, its
     * destination in world units of the camera of the state, one color (RGBA in an int), the texture read only inside
     * the source region of the slice. Nothing drawn for an empty slice.
     */
    public void nineSlice(int state, int layer, float depth, NineSlice slice, int rgba) {
        int parts = slice.count();
        if (parts == 0)
            return;

        beginDraw(state, layer, depth);
        textureRegion(slice.regionLeft(), slice.regionRight(), slice.regionTop(), slice.regionBottom());
        for (int part = 0; part < parts; ++part) {
            float left = slice.left(part), top = slice.top(part), right = slice.right(part);
            float bottom = slice.bottom(part);
            float uLeft = slice.uLeft(part), vTop = slice.vTop(part), uRight = slice.uRight(part);
            float vBottom = slice.vBottom(part);
            // The corners in the order of quad: (left, bottom), (left, top), (right, top), (right, bottom)
            vertex(left, bottom, uLeft, vBottom, rgba);
            vertex(left, top, uLeft, vTop, rgba);
            vertex(right, top, uRight, vTop, rgba);
            vertex(right, bottom, uRight, vBottom, rgba);
            int first = drawFirstVertex + part * 4;
            for (int index : QUAD_INDICES)
                putIndex(first + index);
        }
        endDraw();
    }

    // A quad of this API outside the view: not written (batched draws only, like those of the renderers)
    private boolean cornersCulled(int state, float x0, float y0, float x1, float y1, float x2, float y2, float x3,
                                  float y3) {
        if (!isEnabled() || !backend.viewCulling())
            return false;

        cullBounds.clear(null, DrawBatch2D.class).world(Math.min(Math.min(x0, x1), Math.min(x2, x3)),
                Math.min(Math.min(y0, y1), Math.min(y2, y3)), Math.max(Math.max(x0, x1), Math.max(x2, x3)),
                Math.max(Math.max(y0, y1), Math.max(y2, y3)));
        return isCulled(state, cullBounds);
    }

    // Mode OFF: a draw of this API is sent at once (one draw call, like a renderer drawn alone)
    private void drawnOutsideRenderer() {
        if (!isEnabled())
            send(true);
    }

    // ---- Barriers ----

    /**
     * Sends the draws asked so far: before OpenGL calls of the caller, or to keep them under what follows whatever
     * the sort key. A barrier (see IDrawSortKey).
     */
    public void flush() {
        barrier(CAUSE_FLUSH);
    }

    /**
     * Sends the draws asked so far because of cause (the class of a renderer drawn alone, or a name): counted as a
     * barrier of the frame when draws were waiting.
     */
    void barrier(Object cause) {
        if (target == null || sending)
            return;

        if (drawCount > 0) {
            current.countBarrier(cause, sortKey != null);
            Engine.current().stats().countBatchBarrier();
        }
        send(true);
    }

    /** The context of the waiting draws is destroyed: they are dropped, the batch is no longer started. */
    void discard() {
        if (target == null)
            return;

        inDraw = false;
        // The ranges of the draws dropped are not kept alive (send only clears those of the draws it sends)
        Arrays.fill(entryRanges, 0, Math.min(drawCount, entryRanges.length), null);
        drawCount = 0;
        send(true);
    }

    /** End of the display of the view: the draws are sent, the counters of the frame kept as the last frame's. */
    void endView() {
        send(true);

        Engine.current().stats().countViewCull(current.cullTested, current.culled, current.cullNoBounds);
        last.copyFrom(current);
        current.clear();
        shownFrame = backend.frame();
    }

    /** The view of this batch was displayed in the last frame of the engine (its counters are not old ones). */
    public boolean shownLastFrame() {
        return shownFrame == backend.frame();
    }

    // Sends the waiting draws; end: the batch is no longer started (the ids of the table may change)
    private void send(boolean end) {
        if (inDraw)
            throw new IllegalStateException("Flush of a batch during a draw: endDraw first");
        if (target == null || sending)
            return;

        sending = true;
        try {
            if (drawCount > 0) {
                BatchSendEvent sendEvent = new BatchSendEvent();
                sendEvent.begin();
                long sentBytes = drawRuns();
                if (sendEvent.shouldCommit()) {
                    sendEvent.setSent(drawCount, runCount, sentBytes);
                    sendEvent.commit();
                }
            }
        } finally {
            sending = false;
            vertexBytes = 0;
            indexCount = 0;
            instanceBytes = 0;
            tableValues = 0;
            previousTableStart = -1;
            // The ranges drawn are not kept alive by the batch (the entries are only written when sorted)
            Arrays.fill(entryRanges, 0, Math.min(drawCount, entryRanges.length), null);
            Arrays.fill(runRanges, 0, Math.min(runCount, runRanges.length), null);
            drawCount = 0;
            runCount = 0;

            if (end) {
                IBatchTarget ended = target;
                BatchStateTable endedTable = table;
                target = null;
                table = null;
                ended.ended(this);
                endedTable.batchEnded();
            }
        }
    }

    // Returns the bytes sent
    private long drawRuns() {
        IntBuffer drawnIndices = indices;
        int drawnInstanceBytes = instanceBytes;
        boolean sorted = sortKey != null;
        if (sorted) {
            sortRuns();
            drawnIndices = sortedIndices;
            drawnInstanceBytes = sortedInstanceBytes;
            ++current.sorts;
        }

        // Mode INSTANCED: the runs of sprite quads become instances, after those of the formats with instances
        int convertedFrom = drawnInstanceBytes;
        if (backend.mode() == EBatch2DMode.INSTANCED)
            drawnInstanceBytes = buildInstances(drawnIndices, sorted, drawnInstanceBytes);
        boolean converted = drawnInstanceBytes > convertedFrom;
        ByteBuffer drawnInstances = sorted ? sortedInstances : instances;

        // Every run of vertices drawn by instances: the vertices are not sent
        boolean regularRuns = !converted || hasRegularRun();
        IBatchUploader uploader = target.uploader();
        vertices.position(0).limit(regularRuns ? vertexBytes : 0);
        drawnIndices.position(0).limit(regularRuns ? indexCount : 0);
        drawnInstances.position(0).limit(drawnInstanceBytes);
        long sentBytes = vertices.limit() + (long) drawnIndices.limit() * Integer.BYTES + drawnInstanceBytes
                + (long) tableValues * Integer.BYTES;
        current.bytesSent += sentBytes;
        Engine.current().stats().countBatchBytes(sentBytes);
        try {
            uploader.upload(vertices, drawnIndices, drawnInstances);
            if (tableValues > 0) {
                tableData.position(0).limit(tableValues);
                target.uploadTable(tableData);
            }
        } finally {
            vertices.clear();
            drawnIndices.clear();
            drawnInstances.clear();
            tableData.clear();
        }

        // The state applied by the previous run (-1: none, or another program): runs of the same state one after the
        // other (ranges of the shared geometry) apply it once
        int applied = -1;
        for (int run = 0; run < runCount; ++run) {
            int state = runStates[run];
            BatchFormat format = table.formatOf(state);
            if (converted && runInstanceFirsts[run] >= 0) {
                table.applyInstanced(state, light, cutout);
                applied = -1;
                uploader.drawInstances(BatchFormats.SPRITE_INSTANCED, runInstanceFirsts[run], runCounts[run] / 6);
                ++current.instancedDrawCalls;
                current.countFormat(BatchFormats.SPRITE_INSTANCED);
                continue;
            }
            if (state != applied) {
                table.apply(state, light, cutout);
                applied = state;
            }
            SharedRange range = runRanges[run];
            if (range != null) {
                uploader.drawShared(range.geometry(), range.firstVertex(), range.firstIndex(), range.indexCount(),
                        runFirsts[run], runCounts[run]);
                ++current.instancedDrawCalls;
            } else if (format.hasInstances()) {
                uploader.drawInstances(format, runFirsts[run], runCounts[run]);
                ++current.instancedDrawCalls;
            } else {
                uploader.draw(format, runFirsts[run], runCounts[run]);
            }
            current.countFormat(format);
        }
        uploader.flushEnded();

        current.drawCalls += runCount;
        ++current.flushes;
        EngineStats stats = Engine.current().stats();
        stats.countBatchFlushes(runCount);
        stats.countBatchedDraws(drawCount);
        return sentBytes;
    }

    private boolean hasRegularRun() {
        for (int run = 0; run < runCount; ++run) {
            if (runInstanceFirsts[run] < 0 && !table.formatOf(runStates[run]).hasInstances())
                return true;
        }
        return false;
    }

    /*
     * Mode INSTANCED: the runs of BatchFormats.SPRITE whose state has an instanced program of
     * BatchFormats.SPRITE_INSTANCED and whose triangles are all quads (groups of 6 indices b+0 3 2 0 2 1, like quad:
     * whatever draws they come from, they draw the quad of the vertices b to b+3) that are parallelograms of one color,
     * one flash and one region of the texture get their instances, written from byte at of the drawn instances
     * (runInstanceFirsts, -1 for the others).
     * Returns the bytes of the drawn instances after them.
     */
    private int buildInstances(IntBuffer drawn, boolean sorted, int at) {
        if (runInstanceFirsts.length < runCount)
            runInstanceFirsts = new int[runStates.length];

        for (int run = 0; run < runCount; ++run) {
            runInstanceFirsts[run] = -1;
            int state = runStates[run];
            int indexTotal = runCounts[run];
            if (indexTotal % 6 != 0 || table.formatOf(state) != BatchFormats.SPRITE || !table.hasInstanced(state)
                    || table.instancedFormatOf(state) != BatchFormats.SPRITE_INSTANCED)
                continue;

            int quads = indexTotal / 6;
            ByteBuffer target = drawnInstances(sorted, at, at + quads * INSTANCE_BYTES);

            boolean all = true;
            int first = runFirsts[run];
            for (int quad = 0; quad < quads && all; ++quad)
                all = writeInstance(drawn, first + quad * 6, target, at + quad * INSTANCE_BYTES);

            if (all) {
                runInstanceFirsts[run] = at;
                at += quads * INSTANCE_BYTES;
            }
        }

        return at;
    }

    // The instances drawn by this flush (used bytes written), with room for bytes
    private ByteBuffer drawnInstances(boolean sorted, int used, int bytes) {
        if (sorted) {
            if (sortedInstances.capacity() < bytes)
                sortedInstances = grow(sortedInstances, used, Math.max(sortedInstances.capacity() * 2, bytes));
            return sortedInstances;
        }

        if (instances.capacity() < bytes)
            instances = grow(instances, used, Math.max(instances.capacity() * 2, bytes));
        return instances;
    }

    // The quad of the 6 indices at index as an instance at byte at (affine position, affine texture coordinates,
    // region, color, flash)
    private boolean writeInstance(IntBuffer drawn, int index, ByteBuffer target, int at) {
        int base = drawn.get(index);
        for (int i = 0; i < 6; ++i) {
            if (drawn.get(index + i) != base + QUAD_INDICES[i])
                return false;
        }

        int a0 = base * VERTEX_BYTES, a1 = a0 + VERTEX_BYTES, a2 = a1 + VERTEX_BYTES, a3 = a2 + VERTEX_BYTES;
        int color = vertices.getInt(a1 + 32);
        if (vertices.getInt(a0 + 32) != color || vertices.getInt(a2 + 32) != color
                || vertices.getInt(a3 + 32) != color)
            return false;
        int flash = vertices.getInt(a1 + 36);
        if (vertices.getInt(a0 + 36) != flash || vertices.getInt(a2 + 36) != flash
                || vertices.getInt(a3 + 36) != flash)
            return false;
        // One region for the 4 corners (the same bits): an instance has one
        for (int offset = 16; offset < 32; offset += 4) {
            int region = vertices.getInt(a1 + offset);
            if (vertices.getInt(a0 + offset) != region || vertices.getInt(a2 + offset) != region
                    || vertices.getInt(a3 + offset) != region)
                return false;
        }

        // Corner (0, 0) of the unit quad is vertex 1, its axes go to vertex 2 (x) and vertex 0 (y)
        float x1 = vertices.getFloat(a1), y1 = vertices.getFloat(a1 + 4);
        float xx = vertices.getFloat(a2) - x1, xy = vertices.getFloat(a2 + 4) - y1;
        float yx = vertices.getFloat(a0) - x1, yy = vertices.getFloat(a0 + 4) - y1;
        float u1 = vertices.getFloat(a1 + 8), v1 = vertices.getFloat(a1 + 12);
        float ux = vertices.getFloat(a2 + 8) - u1, vx = vertices.getFloat(a2 + 12) - v1;
        float uy = vertices.getFloat(a0 + 8) - u1, vy = vertices.getFloat(a0 + 12) - v1;

        // Vertex 3 is the fourth corner of the parallelogram (an affine shape), within the rounding of floats
        float positionTolerance = 1e-4f * (1 + Math.abs(xx) + Math.abs(xy) + Math.abs(yx) + Math.abs(yy)
                + Math.abs(x1) + Math.abs(y1));
        float textureTolerance = 1e-5f * (1 + Math.abs(ux) + Math.abs(vx) + Math.abs(uy) + Math.abs(vy)
                + Math.abs(u1) + Math.abs(v1));
        if (Math.abs(vertices.getFloat(a3) - (x1 + xx + yx)) > positionTolerance
                || Math.abs(vertices.getFloat(a3 + 4) - (y1 + xy + yy)) > positionTolerance
                || Math.abs(vertices.getFloat(a3 + 8) - (u1 + ux + uy)) > textureTolerance
                || Math.abs(vertices.getFloat(a3 + 12) - (v1 + vx + vy)) > textureTolerance)
            return false;

        target.putFloat(at, xx).putFloat(at + 4, yx).putFloat(at + 8, x1);
        target.putFloat(at + 12, xy).putFloat(at + 16, yy).putFloat(at + 20, y1);
        target.putFloat(at + 24, u1).putFloat(at + 28, v1);
        target.putFloat(at + 32, ux).putFloat(at + 36, vx).putFloat(at + 40, uy).putFloat(at + 44, vy);
        target.putInt(at + 48, vertices.getInt(a1 + 16)).putInt(at + 52, vertices.getInt(a1 + 20))
                .putInt(at + 56, vertices.getInt(a1 + 24)).putInt(at + 60, vertices.getInt(a1 + 28));
        target.putInt(at + 64, color).putInt(at + 68, flash);
        return true;
    }

    // The indices and the instances in the order of the keys, the runs of the same state in it
    private void sortRuns() {
        Arrays.sort(keys, 0, drawCount);
        if (sortKey.groupsSharedRanges())
            groupSharedRanges();

        if (sortedIndices == null || sortedIndices.capacity() < indexCount)
            sortedIndices = BufferUtils.createIntBuffer(Math.max(indexCount, indices.capacity()));
        if (sortedInstances == null || sortedInstances.capacity() < instanceBytes)
            sortedInstances = BufferUtils.createByteBuffer(Math.max(instanceBytes, instances.capacity()));

        runCount = 0;
        int out = 0;
        int outBytes = 0;
        for (int k = 0; k < drawCount; ++k) {
            int entry = (int) (keys[k] & CALL_INDEX_MASK);
            int first = entryFirsts[entry];
            int count = entryCounts[entry];
            int state = entryStates[entry];
            BatchFormat format = table.formatOf(state);
            int last = runCount - 1;
            if (format.hasInstances()) {
                int bytes = count * format.instanceBytes();
                instances.position(first).limit(first + bytes);
                sortedInstances.position(outBytes);
                sortedInstances.put(instances);
                instances.clear();
                sortedInstances.clear();

                SharedRange range = entryRanges[entry];
                if (last >= 0 && runStates[last] == state && runRanges[last] == range)
                    runCounts[last] += count;
                else
                    addRun(state, outBytes, count, range);
                outBytes += bytes;
            } else {
                for (int i = 0; i < count; ++i)
                    sortedIndices.put(out + i, indices.get(first + i));

                if (last >= 0 && runStates[last] == state)
                    runCounts[last] += count;
                else
                    addRun(state, out, count, null);
                out += count;
            }
        }
        sortedInstanceBytes = outBytes;
    }

    /*
     * The sorted keys: in each group of equal keys (the call index aside), the draws of the shared geometry regrouped
     * by range, the other draws first, each in the order of the draws. The pieces of one drawing
     * (beginSharedWithPreviousTable) are regrouped by the range of their first piece, after the draws of that range
     * whole: their entries follow each other, so they stay together and in their order.
     */
    private void groupSharedRanges() {
        int start = 0;
        while (start < drawCount) {
            long high = keys[start] & ~CALL_INDEX_MASK;
            int end = start + 1;
            boolean shared = entryRanges[(int) (keys[start] & CALL_INDEX_MASK)] != null;
            while (end < drawCount && (keys[end] & ~CALL_INDEX_MASK) == high) {
                shared |= entryRanges[(int) (keys[end] & CALL_INDEX_MASK)] != null;
                ++end;
            }
            if (shared && end - start > 1) {
                if (groupKeys.length < end - start)
                    groupKeys = new long[Math.max(end - start, groupKeys.length * 2)];
                for (int k = start; k < end; ++k) {
                    int entry = (int) (keys[k] & CALL_INDEX_MASK);
                    SharedRange range = entryRanges[entry];
                    int chain = entryChains[entry];
                    if (chain >= 0)
                        range = entryRanges[chain];
                    // The handle (31 bits), then 1 for a chain of pieces: under the call index, inside 63 bits
                    long rangeKey = range == null ? 0 : (range.handle() + 1L) << 1 | (chain >= 0 ? 1 : 0);
                    groupKeys[k - start] = rangeKey << CALL_INDEX_BITS | entry;
                }
                Arrays.sort(groupKeys, 0, end - start);
                for (int k = start; k < end; ++k)
                    keys[k] = high | (groupKeys[k - start] & CALL_INDEX_MASK);
            }
            start = end;
        }
    }

    // used may go past the buffer: the padding before the first vertex of a draw (nothing written there yet)
    private static ByteBuffer grow(ByteBuffer buffer, int used, int capacity) {
        ByteBuffer grown = BufferUtils.createByteBuffer(capacity);
        buffer.position(0).limit(Math.min(used, buffer.capacity()));
        grown.put(buffer);
        buffer.clear();
        grown.clear();
        return grown;
    }

    private static IntBuffer grow(IntBuffer buffer, int used, int capacity) {
        IntBuffer grown = BufferUtils.createIntBuffer(capacity);
        buffer.position(0).limit(used);
        grown.put(buffer);
        buffer.clear();
        grown.clear();
        return grown;
    }

    // ---- State of the batch ----

    // True from the first draw (or state) since the last flush to the next flush
    public boolean isStarted() {
        return target != null;
    }

    // Draws waiting to be sent
    public int pendingDraws() {
        return drawCount;
    }

    /** Batched draws of the last frame of the view. */
    public int lastFrameDraws() {
        return last.draws;
    }

    /** Draw calls sent by the batch in the last frame of the view. */
    public int lastFrameDrawCalls() {
        return last.drawCalls;
    }

    /** Flushes of the last frame of the view that sent draws (barriers and end of the view). */
    public int lastFrameFlushes() {
        return last.flushes;
    }

    /** Barriers of the last frame that sent waiting draws. */
    public int lastFrameBarriers() {
        return last.barriers;
    }

    /** Barriers of the last frame that cut a sorted segment (a sort key was set). */
    public int lastFrameBarriersWhileSorted() {
        return last.barriersWhileSorted;
    }

    /** Draw calls of the last frame that drew instances (formats with instances, sprite quads in mode INSTANCED). */
    public int lastFrameInstancedDrawCalls() {
        return last.instancedDrawCalls;
    }

    /** Draws of the last frame whose box was tested by the view culling (isCulled). */
    public int lastFrameCullTested() {
        return last.cullTested;
    }

    /** Draws of the last frame culled (outside the view: not written). */
    public int lastFrameCulled() {
        return last.culled;
    }

    /** Draws of the last frame asked to the view culling without box (never culled). */
    public int lastFrameCullNoBounds() {
        return last.cullNoBounds;
    }

    /** Bytes of vertices, indices and instances sent to the GPU in the last frame of the view. */
    public long lastFrameBytes() {
        return last.bytesSent;
    }

    /** Draws gathered by each draw call of the last frame (0 without draw call). */
    public double lastFrameDrawsPerCall() {
        return last.drawCalls == 0 ? 0 : (double) last.draws / last.drawCalls;
    }

    /** Bytes sent by each draw call of the last frame (0 without draw call). */
    public double lastFrameBytesPerCall() {
        return last.drawCalls == 0 ? 0 : (double) last.bytesSent / last.drawCalls;
    }

    /**
     * Bytes the draws of the last frame wrote, by the name of their batch format (a draw culled wrote none; the
     * quads drawn by instances in mode INSTANCED are counted as written, not as sent). A new map.
     */
    public Map<String, Long> lastFrameFormatBytes() {
        Map<String, Long> bytes = new LinkedHashMap<>();
        for (int i = 0; i < last.writtenCount; ++i)
            bytes.merge(last.writtenFormats[i].name(), last.writtenBytes[i], Long::sum);

        return bytes;
    }

    /** Draws without box of the last frame by the name of the class that drew them (the 10 most). A new map. */
    public Map<String, Integer> lastFrameNoBoundsClasses() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        int[] order = new int[last.noBoundsCount];
        int ordered = 0;
        for (int i = 0; i < last.noBoundsCount; ++i) {
            int at = ordered++;
            while (at > 0 && last.noBoundsCounts[order[at - 1]] < last.noBoundsCounts[i]) {
                order[at] = order[at - 1];
                --at;
            }
            order[at] = i;
        }

        for (int i = 0; i < Math.min(10, ordered); ++i) {
            Class<?> owner = last.noBoundsClasses[order[i]];
            counts.put(owner == null ? "?" : owner.getName(), last.noBoundsCounts[order[i]]);
        }
        return counts;
    }

    /** Segments sorted in the last frame. */
    public int lastFrameSorts() {
        return last.sorts;
    }

    /**
     * Causes of the barriers of the last frame (class of a renderer drawn alone, or a name) with their count, and
     * the count of those in a sorted segment: {count, countWhileSorted}. A new map.
     */
    public Map<String, int[]> lastFrameBarrierCauses() {
        Map<String, int[]> causes = new LinkedHashMap<>();
        for (int i = 0; i < last.causeCount; ++i) {
            Object cause = last.causes[i];
            String name = cause instanceof Class ? ((Class<?>) cause).getName() : String.valueOf(cause);
            causes.put(name, new int[]{last.causeCounts[i], last.causeSortedCounts[i]});
        }

        return causes;
    }

    /** Draw calls of the last frame of the view by the name of their batch format. A new map. */
    public Map<String, Integer> lastFrameFormatCalls() {
        Map<String, Integer> calls = new LinkedHashMap<>();
        for (int i = 0; i < last.formatCount; ++i)
            calls.merge(last.formats[i].name(), last.formatCalls[i], Integer::sum);

        return calls;
    }

    /**
     * The batch for the command batch: started or not, its sort key (its toString, null for the order of the calls),
     * the counters of the last frame of its view, the causes of its barriers and its draw calls by format.
     */
    JSONObject describe() {
        JSONObject causes = new JSONObject();
        for (Map.Entry<String, int[]> cause : lastFrameBarrierCauses().entrySet())
            causes.put(cause.getKey(), new JSONObject().put("count", cause.getValue()[0])
                    .put("whileSorted", cause.getValue()[1]));

        return new JSONObject()
                .put("sortKey", sortKey == null ? JSONObject.NULL : sortKey.toString())
                .put("started", isStarted())
                .put("shownLastFrame", shownLastFrame())
                .put("draws", last.draws)
                .put("drawCalls", last.drawCalls)
                .put("flushes", last.flushes)
                .put("barriers", last.barriers)
                .put("barriersWhileSorted", last.barriersWhileSorted)
                .put("sorts", last.sorts)
                .put("instancedDrawCalls", last.instancedDrawCalls)
                .put("barrierCauses", causes)
                .put("formats", new JSONObject(lastFrameFormatCalls()))
                .put("formatBytes", new JSONObject(lastFrameFormatBytes()))
                .put("bytes", last.bytesSent)
                .put("drawsPerCall", lastFrameDrawsPerCall())
                .put("bytesPerCall", lastFrameBytesPerCall())
                .put("viewCull", new JSONObject().put("tested", last.cullTested).put("culled", last.culled)
                        .put("noBounds", last.cullNoBounds)
                        .put("noBoundsClasses", new JSONObject(lastFrameNoBoundsClasses())));
    }

    // Capacities of the arrays (tests: nothing grows once the frames are stable)
    int vertexCapacity() { return vertices.capacity() / VERTEX_BYTES; }
    int instanceCapacity() { return instances.capacity(); }
    int indexCapacity() { return indices.capacity(); }
    int entryCapacity() { return entryStates.length; }
    int runCapacity() { return runStates.length; }
    int sortedIndexCapacity() { return sortedIndices == null ? 0 : sortedIndices.capacity(); }
    int sortedInstanceCapacity() { return sortedInstances == null ? 0 : sortedInstances.capacity(); }

    // Counters of a frame of the view
    private static final class FrameCounters {
        int draws;
        int drawCalls;
        int flushes;
        int barriers;
        int barriersWhileSorted;
        int sorts;
        int instancedDrawCalls;
        // View culling: draws tested, culled, without box
        int cullTested;
        int culled;
        int cullNoBounds;
        // Draws without box by class
        Class<?>[] noBoundsClasses = new Class<?>[4];
        int[] noBoundsCounts = new int[4];
        int noBoundsCount;
        // Bytes sent to the GPU, and bytes written by the draws by format
        long bytesSent;
        BatchFormat[] writtenFormats = new BatchFormat[4];
        long[] writtenBytes = new long[4];
        int writtenCount;
        // Draw calls by format
        BatchFormat[] formats = new BatchFormat[4];
        int[] formatCalls = new int[4];
        int formatCount;
        Object[] causes = new Object[4];
        int[] causeCounts = new int[4];
        int[] causeSortedCounts = new int[4];
        int causeCount;

        void countBarrier(Object cause, boolean sorted) {
            ++barriers;
            if (sorted)
                ++barriersWhileSorted;

            int i = 0;
            while (i < causeCount && !causes[i].equals(cause))
                ++i;
            if (i == causeCount) {
                if (causeCount == causes.length) {
                    causes = Arrays.copyOf(causes, causeCount * 2);
                    causeCounts = Arrays.copyOf(causeCounts, causeCount * 2);
                    causeSortedCounts = Arrays.copyOf(causeSortedCounts, causeCount * 2);
                }
                causes[i] = cause;
                causeCounts[i] = 0;
                causeSortedCounts[i] = 0;
                ++causeCount;
            }

            ++causeCounts[i];
            if (sorted)
                ++causeSortedCounts[i];
        }

        void countNoBounds(Class<?> owner) {
            int i = 0;
            while (i < noBoundsCount && noBoundsClasses[i] != owner)
                ++i;
            if (i == noBoundsCount) {
                if (noBoundsCount == noBoundsClasses.length) {
                    noBoundsClasses = Arrays.copyOf(noBoundsClasses, noBoundsCount * 2);
                    noBoundsCounts = Arrays.copyOf(noBoundsCounts, noBoundsCount * 2);
                }
                noBoundsClasses[i] = owner;
                noBoundsCounts[i] = 0;
                ++noBoundsCount;
            }

            ++noBoundsCounts[i];
        }

        void countWritten(BatchFormat format, long bytes) {
            int i = 0;
            while (i < writtenCount && writtenFormats[i] != format)
                ++i;
            if (i == writtenCount) {
                if (writtenCount == writtenFormats.length) {
                    writtenFormats = Arrays.copyOf(writtenFormats, writtenCount * 2);
                    writtenBytes = Arrays.copyOf(writtenBytes, writtenCount * 2);
                }
                writtenFormats[i] = format;
                writtenBytes[i] = 0;
                ++writtenCount;
            }

            writtenBytes[i] += bytes;
        }

        void countFormat(BatchFormat format) {
            int i = 0;
            while (i < formatCount && formats[i] != format)
                ++i;
            if (i == formatCount) {
                if (formatCount == formats.length) {
                    formats = Arrays.copyOf(formats, formatCount * 2);
                    formatCalls = Arrays.copyOf(formatCalls, formatCount * 2);
                }
                formats[i] = format;
                formatCalls[i] = 0;
                ++formatCount;
            }

            ++formatCalls[i];
        }

        void copyFrom(FrameCounters other) {
            draws = other.draws;
            drawCalls = other.drawCalls;
            flushes = other.flushes;
            barriers = other.barriers;
            barriersWhileSorted = other.barriersWhileSorted;
            sorts = other.sorts;
            instancedDrawCalls = other.instancedDrawCalls;
            cullTested = other.cullTested;
            culled = other.culled;
            cullNoBounds = other.cullNoBounds;
            bytesSent = other.bytesSent;
            if (noBoundsClasses.length < other.noBoundsCount) {
                noBoundsClasses = new Class<?>[other.noBoundsClasses.length];
                noBoundsCounts = new int[other.noBoundsClasses.length];
            }
            System.arraycopy(other.noBoundsClasses, 0, noBoundsClasses, 0, other.noBoundsCount);
            System.arraycopy(other.noBoundsCounts, 0, noBoundsCounts, 0, other.noBoundsCount);
            Arrays.fill(noBoundsClasses, other.noBoundsCount, noBoundsClasses.length, null);
            noBoundsCount = other.noBoundsCount;
            if (writtenFormats.length < other.writtenCount) {
                writtenFormats = new BatchFormat[other.writtenFormats.length];
                writtenBytes = new long[other.writtenFormats.length];
            }
            System.arraycopy(other.writtenFormats, 0, writtenFormats, 0, other.writtenCount);
            System.arraycopy(other.writtenBytes, 0, writtenBytes, 0, other.writtenCount);
            writtenCount = other.writtenCount;
            if (causes.length < other.causeCount) {
                causes = new Object[other.causes.length];
                causeCounts = new int[other.causes.length];
                causeSortedCounts = new int[other.causes.length];
            }
            System.arraycopy(other.causes, 0, causes, 0, other.causeCount);
            System.arraycopy(other.causeCounts, 0, causeCounts, 0, other.causeCount);
            System.arraycopy(other.causeSortedCounts, 0, causeSortedCounts, 0, other.causeCount);
            Arrays.fill(causes, other.causeCount, causes.length, null);
            causeCount = other.causeCount;

            if (formats.length < other.formatCount) {
                formats = new BatchFormat[other.formats.length];
                formatCalls = new int[other.formats.length];
            }
            System.arraycopy(other.formats, 0, formats, 0, other.formatCount);
            System.arraycopy(other.formatCalls, 0, formatCalls, 0, other.formatCount);
            formatCount = other.formatCount;
        }

        void clear() {
            draws = drawCalls = flushes = barriers = barriersWhileSorted = sorts = instancedDrawCalls = 0;
            cullTested = culled = cullNoBounds = 0;
            bytesSent = 0;
            Arrays.fill(noBoundsClasses, 0, noBoundsCount, null);
            noBoundsCount = 0;
            writtenCount = 0;
            Arrays.fill(causes, 0, causeCount, null);
            causeCount = 0;
            formatCount = 0;
        }
    }
}
