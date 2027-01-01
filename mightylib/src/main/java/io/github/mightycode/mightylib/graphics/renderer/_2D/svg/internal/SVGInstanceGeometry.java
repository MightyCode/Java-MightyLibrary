package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.Arrays;

/*
 * The instance geometry of one renderer (SVGGeometryBuilder.buildInstance): its own parts of the elements its handles
 * change (SVGInstanceOverrides), in the format of the static vertices of the level (BatchFormats.SVG, the same element
 * numbers: drawn with the same table), and the runs of consecutive elements it replaces. A run hides the indices
 * [sharedFirstIndex, sharedEndIndex) of the range of the level and draws [firstIndex, endIndex) of its own indices
 * instead, in the order of the document. Its box is in the user units of the root once the handles applied (the
 * composed transformation of each element), its margin in pixels like the one of the level, for the same pixels per
 * virtual pixel.
 * Reused by its renderer from one build to the next: allocates only when its buffers grow. Main thread.
 */
public final class SVGInstanceGeometry {
    public static final int RUN_STRIDE = 6;
    public static final int RUN_FIRST_ELEMENT = 0;
    public static final int RUN_END_ELEMENT = 1;
    public static final int RUN_SHARED_FIRST_INDEX = 2;
    public static final int RUN_SHARED_END_INDEX = 3;
    public static final int RUN_FIRST_INDEX = 4;
    public static final int RUN_END_INDEX = 5;

    private ByteBuffer vertices = BufferUtils.createByteBuffer(64 * SVGGeometry.STATIC_VERTEX_BYTES);
    private IntBuffer indices = BufferUtils.createIntBuffer(192);
    private int vertexCount;
    private int indexCount;
    private int[] runs = new int[RUN_STRIDE * 4];
    private int runCount;
    final float[] box = new float[4];
    float pixelMargin;
    // Why the last build was not sent to the GPU (SVGGeometryCache.buildInstance), null when sent or not asked to
    private String sendFailure;
    // Why a fill of the last build was dropped beyond a bound of the tessellator (PathTessellator.lastRefusal), null
    // when every fill was made
    private String fillFailure;

    // The root lengths of the elements of the geometry measured last (NaN: not measured), for the trims in sequence
    private SVGGeometry measured;
    private float[] rootLengths = new float[0];
    // By element: the animated width of its stroke at the last build (NaN: the file's)
    private float[] strokeWidths = new float[0];

    void clear() {
        vertexCount = indexCount = runCount = 0;
        box[0] = box[1] = Float.POSITIVE_INFINITY;
        box[2] = box[3] = Float.NEGATIVE_INFINITY;
        pixelMargin = 0f;
        sendFailure = null;
        fillFailure = null;
    }

    // The widths of the build that starts, all NaN, for count elements
    float[] strokeWidths(int count) {
        if (strokeWidths.length < count)
            strokeWidths = new float[Math.max(count, strokeWidths.length * 2)];
        Arrays.fill(strokeWidths, 0, count, Float.NaN);
        return strokeWidths;
    }

    void failSending(String reason) {
        sendFailure = reason;
    }

    void failFilling(String reason) {
        fillFailure = reason;
    }

    /*
     * Why a fill of the last build was dropped (too many points or crossings at its level: PathTessellator), null when
     * every fill was made: its renderer takes the level as its ceiling
     */
    public String fillFailure() {
        return fillFailure;
    }

    // Why the last build is not on the GPU (no memory for the shared geometry): its renderer draws the level whole
    public String sendFailure() {
        return sendFailure;
    }

    // The parts built (vertices from 0, indices relative to the first vertex of their part) written as static vertices
    void write(float[] bases, float[] extrusions, float[] coverages, int[] partIndices, int[] parts, int partCount,
               SVGGeometry.Element[] elements, float[] widths, int vertexTotal, int indexTotal) {
        int vertexBytes = vertexTotal * SVGGeometry.STATIC_VERTEX_BYTES;
        if (vertexBytes > vertices.capacity())
            vertices = BufferUtils.createByteBuffer(Math.max(vertexBytes, vertices.capacity() * 2));
        if (indexTotal > indices.capacity())
            indices = BufferUtils.createIntBuffer(Math.max(indexTotal, indices.capacity() * 2));
        vertices.clear();
        indices.clear();
        SVGGeometry.WriteStatic(bases, extrusions, coverages, partIndices, parts, partCount, elements, widths, vertices,
                indices);
        vertexCount = vertexTotal;
        indexCount = indexTotal;
    }

    void addRun(int firstElement, int endElement, int sharedFirstIndex, int sharedEndIndex, int firstIndex,
                int endIndex) {
        if ((runCount + 1) * RUN_STRIDE > runs.length)
            runs = Arrays.copyOf(runs, runs.length * 2);
        int at = runCount * RUN_STRIDE;
        runs[at + RUN_FIRST_ELEMENT] = firstElement;
        runs[at + RUN_END_ELEMENT] = endElement;
        runs[at + RUN_SHARED_FIRST_INDEX] = sharedFirstIndex;
        runs[at + RUN_SHARED_END_INDEX] = sharedEndIndex;
        runs[at + RUN_FIRST_INDEX] = firstIndex;
        runs[at + RUN_END_INDEX] = endIndex;
        ++runCount;
    }

    // The root lengths of the elements of a geometry, measured on demand (NaN until then)
    float[] rootLengths(SVGGeometry geometry) {
        if (measured != geometry) {
            measured = geometry;
            if (rootLengths.length < geometry.elementCount())
                rootLengths = new float[Math.max(geometry.elementCount(), rootLengths.length * 2)];
            Arrays.fill(rootLengths, 0, geometry.elementCount(), Float.NaN);
        }
        return rootLengths;
    }

    // Forgets the geometry measured last (its renderer needs no instance geometry): not kept alive by it
    public void forget() {
        measured = null;
    }

    /*
     * The gradient rows of the level put in the vertices (aGradient: row + 1 of each local gradient + 1; null: the
     * average colors), once after each build, before sending
     */
    public void putGradientRows(int[] rows) {
        SVGGeometry.PutGradientRows(vertices, vertexCount, rows);
    }

    public int vertexCount() {
        return vertexCount;
    }

    public int indexCount() {
        return indexCount;
    }

    public boolean isEmpty() {
        return indexCount == 0;
    }

    // The vertices from 0 to their end and the indices (relative to its first vertex), for sending
    public ByteBuffer vertices() {
        vertices.clear().limit(vertexCount * SVGGeometry.STATIC_VERTEX_BYTES);
        return vertices;
    }

    public IntBuffer indices() {
        indices.clear().limit(indexCount);
        return indices;
    }

    public int runCount() {
        return runCount;
    }

    public int run(int run, int field) {
        return runs[run * RUN_STRIDE + field];
    }

    // The box of its vertices in the user units of the root, the handles applied; false without vertex
    public boolean hasBox() {
        return box[0] <= box[2];
    }

    public float minX() {
        return box[0];
    }

    public float minY() {
        return box[1];
    }

    public float maxX() {
        return box[2];
    }

    public float maxY() {
        return box[3];
    }

    // How far beyond the box a vertex may go, in pixels (SVGGeometry.pixelMargin)
    public float pixelMargin() {
        return pixelMargin;
    }

    // Bytes of its vertices and indices (on the GPU once sent, and kept on the CPU)
    public long bytes() {
        return (long) vertexCount * SVGGeometry.STATIC_VERTEX_BYTES + 4L * indexCount;
    }

    @Override
    public String toString() {
        return "SVGInstanceGeometry(" + runCount + " runs, " + vertexCount + " vertices, " + indexCount / 3
                + " triangles)";
    }
}
