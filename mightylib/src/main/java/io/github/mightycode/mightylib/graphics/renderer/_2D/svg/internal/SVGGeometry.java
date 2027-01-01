package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.graphics.path.PathCrop;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.SharedRange;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.StrokeGeometry;
import io.github.mightycode.mightylib.resources.svg.SVGGradient;
import io.github.mightycode.mightylib.resources.svg.ESVGPaintType;
import io.github.mightycode.mightylib.resources.svg.SVGClipPath;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;
import io.github.mightycode.mightylib.resources.svg.SVGNode;
import io.github.mightycode.mightylib.resources.svg.SVGShape;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.Map;

/*
 * The geometry of a whole SVG document at one level of detail, for utils/stroke2DVertex.glsl: immutable once built
 * (SVGGeometryBuilder), without GL, read by any thread, shared by every renderer of the document at that level; only
 * its gradient ramps are given up once copied into the gradient table.
 *
 * Each drawn shape (an Element: its transformation from its own space to the user units of the root, its paints and
 * opacities, its stroke width) gives up to four parts, in drawing order: its fill (triangles fully covered), the
 * fringe of anti-aliasing of the fill, its stroke turned into a fill and the fringe of that fill (covered once where
 * the stroke overlaps itself, right at any opacity of the renderer) or, for a non-scaling stroke, its stroke extruded
 * by the shader (its width in pixels exact at any zoom); paint-order may put the stroke first. The vertices of a part
 * are in the space of its shape (bases), with, for a fringe or a stroke, their extrusions and coverage (4 floats each,
 * as StrokeGeometry packs them); the indices of a part start at 0 on its first vertex. The colors are not in the
 * vertices: they are read from the elements when a renderer writes them, so a tint or an opacity costs no new
 * geometry.
 *
 * Each gradient painted (a gradient on the fill or the stroke of an element: objectBoundingBox depends on the box of
 * the shape) has its ramp and its parameters here (SVGGradientMath), at its local index; the gradient table gives it a
 * row once the geometry is published, and the ramps are then dropped from here (releaseGradientRamps: the table
 * keeps the only copy).
 *
 * The static vertices of the GPU (BatchFormats.SVG, 60 bytes each: base, extrusion, coverage, kind and paint, stroke
 * width, element, local gradient + 1) and the indices of the whole level (relative to its first vertex) are written
 * here on the worker. When the level is published, the rows of its gradients are put in the vertices
 * (putGradientRows), the vertices sent to the shared geometry of the 2D batch (sent: its range), then the arrays of
 * vertices and indices are dropped (the parts, the elements, the nodes, the box and the margin stay). Without GL they
 * are kept.
 *
 * The nodes a handle reaches (each node with an id among SVGDocument.findAll: originals and copies by <use>, groups and
 * shapes) are in a table (Node), in the order of the document: the contiguous range of their elements (nested like
 * the tree), the transformation from the space of their parent to the root and its inverse, the box of their elements
 * in the space of their parent, their visibility in the file and whether a group above is clipped. After them come
 * the clip paths (every <clipPath> used, then its shapes that hold an id): no element, their box in the space of their
 * parent (the space of the clipped node, or of its box, for a clip path; the one of the clip path for a shape). The
 * clip uses (ClipUse) tell which node each clip path cuts, with the range of its elements. The table is the same at
 * every level of a document.
 */
public final class SVGGeometry {
    // The kinds of the parts: those of strokeKind of utils/stroke2DVertex.glsl, then a stroke turned into a fill and its
    // fringe, drawn as KIND_FILL and SHADER_STROKE_FRINGE in the paint of the stroke (ShaderKind, PaintsStroke)
    public static final int KIND_FILL = 0;
    public static final int KIND_FRINGE = 1;
    public static final int KIND_STROKE = 2;
    public static final int KIND_STROKE_FILL = 3;
    public static final int KIND_STROKE_FRINGE = 4;
    // The strokeKind of the shader for the fringe of a stroke turned into a fill (drawn full over the half pixel its
    // outline was built in when the antialiasing is off)
    public static final int SHADER_STROKE_FRINGE = 3;
    // Texels (4 ints each) of an element in the table of a draw: its model, its colors and flags (svg2DV.glsl)
    public static final int TABLE_TEXELS = 3;

    // Ints of a part: element, kind, first vertex, vertex count, first extra (extrusion, coverage; -1 for a fill),
    // first index, index count
    public static final int PART_STRIDE = 7;
    public static final int PART_ELEMENT = 0;
    public static final int PART_KIND = 1;
    public static final int PART_FIRST_VERTEX = 2;
    public static final int PART_VERTEX_COUNT = 3;
    public static final int PART_FIRST_EXTRA = 4;
    public static final int PART_FIRST_INDEX = 5;
    public static final int PART_INDEX_COUNT = 6;

    // Bytes of a static vertex (BatchFormats.SVG) and offsets of its values
    public static final int STATIC_VERTEX_BYTES = 60;
    static final int STATIC_PAINT = 40;
    static final int STATIC_ELEMENT = 52;
    static final int STATIC_GRADIENT = 56;
    // aPaint.y of a static vertex: the fill paint, the stroke paint with a width in the units of the shape, in pixels
    public static final float PAINT_FILL = 0f;
    public static final float PAINT_STROKE = 1f;
    public static final float PAINT_STROKE_PIXELS = 2f;

    // Rough size of an Element and its matrix (headers, fields, references)
    private static final long ELEMENT_BYTES = 160;
    private static final long OBJECT_BYTES = 96;
    // Rough size of a Node, its two matrices, its box and its index entry
    private static final long NODE_BYTES = 240;
    // Rough size of a ClipUse and its matrix
    private static final long CLIP_USE_BYTES = 112;
    // Rough size of a Layer and its reference
    private static final long LAYER_BYTES = 40;
    private static final int[] NO_NODES = new int[0];

    private final SVGDocument document;
    private final int level;
    private final int pixelScale;
    // Dropped (empty) once sent
    private float[] bases;
    private float[] extrusions;
    private float[] coverages;
    private int[] indices;
    private final int vertexCount;
    private final int indexCount;
    // The vertices and indices of the GPU, null once sent; then its range of the shared geometry (main thread)
    private ByteBuffer staticVertices;
    private IntBuffer staticIndices;
    private SharedRange range;
    private boolean sent;
    private final int[] parts;
    private final Element[] elements;
    private final Node[] nodes;
    private final int[] innermostNodes;
    private final Map<String, int[]> nodesById;
    private final ClipUse[] clipUses;
    // The first index of the parts of each element, and one more entry: the index count (an element without part: the
    // first index of the next one)
    private final int[] elementIndexStarts;
    private final Layer[] layers;
    private final float[] box;
    private final float pixelMargin;
    // Main thread only once published (releaseGradientRamps)
    private byte[] gradientRamps;
    private final float[] gradientParams;
    // By painted gradient: the gradient of the file and the box of the fill it is placed on (4 floats, in the space
    // of its shape), from which an animated gradient is computed again
    private final SVGGradient[] gradientSources;
    private final float[] gradientBoxes;
    // The region it is cropped to, in user units of the root (its own copy); null for the whole document
    private final PathCrop crop;
    private long bytes;

    SVGGeometry(SVGDocument document, int level, int pixelScale, float[] bases, float[] extrusions, float[] coverages,
                int[] indices, int[] parts, Element[] elements, Node[] nodes, int[] innermostNodes,
                Map<String, int[]> nodesById, ClipUse[] clipUses, Layer[] layers, float[] box, float pixelMargin,
                byte[] gradientRamps, float[] gradientParams, SVGGradient[] gradientSources, float[] gradientBoxes,
                PathCrop crop) {
        this.layers = layers;
        this.crop = crop == null ? null : new PathCrop().set(crop);
        this.document = document;
        this.level = level;
        this.pixelScale = pixelScale;
        this.bases = bases;
        this.extrusions = extrusions;
        this.coverages = coverages;
        this.indices = indices;
        this.parts = parts;
        this.elements = elements;
        this.nodes = nodes;
        this.innermostNodes = innermostNodes;
        this.nodesById = nodesById;
        this.clipUses = clipUses;
        this.box = box;
        this.pixelMargin = pixelMargin;
        this.gradientRamps = gradientRamps;
        this.gradientParams = gradientParams;
        this.gradientSources = gradientSources;
        this.gradientBoxes = gradientBoxes;
        vertexCount = bases.length / 2;
        indexCount = indices.length;
        elementIndexStarts = new int[elements.length + 1];
        elementIndexStarts[elements.length] = indexCount;
        for (int part = partCount() - 1, e = elements.length - 1; e >= 0; --e) {
            elementIndexStarts[e] = elementIndexStarts[e + 1];
            for (; part >= 0 && parts[part * PART_STRIDE + PART_ELEMENT] == e; --part)
                elementIndexStarts[e] = parts[part * PART_STRIDE + PART_FIRST_INDEX];
        }
        if (indexCount > 0) {
            staticVertices = BufferUtils.createByteBuffer(vertexCount * STATIC_VERTEX_BYTES);
            staticIndices = BufferUtils.createIntBuffer(indexCount);
            WriteStatic(bases, extrusions, coverages, indices, parts, partCount(), elements, null,
                    staticVertices, staticIndices);
        }
        this.bytes = OBJECT_BYTES + 4L * (bases.length + extrusions.length + coverages.length + indices.length
                + parts.length + box.length + gradientParams.length + gradientBoxes.length)
                + 8L * gradientSources.length + gradientRamps.length
                + 8L * elements.length + ELEMENT_BYTES * elements.length + 4L * innermostNodes.length
                + NODE_BYTES * nodes.length + 64L * nodesById.size() + CLIP_USE_BYTES * clipUses.length
                + 4L * elementIndexStarts.length + LAYER_BYTES * layers.length + gpuBytes();
    }

    /*
     * The static vertices and the indices of parts (vertices from 0, indices relative to the first vertex of their
     * part), written from position 0 of out and outIndices (large enough): the vertex attributes of the shader, the
     * local gradient + 1 of the element (putGradientRows gives the rows). strokeWidths: by element, the width of its
     * extruded stroke when it is not the one of the file (NaN: the file's); null for none
     */
    static void WriteStatic(float[] bases, float[] extrusions, float[] coverages, int[] indices, int[] parts,
                            int partCount, Element[] elements, float[] strokeWidths, ByteBuffer out,
                            IntBuffer outIndices) {
        for (int part = 0; part < partCount; ++part) {
            int at0 = part * PART_STRIDE;
            int kind = parts[at0 + PART_KIND];
            int element = parts[at0 + PART_ELEMENT];
            Element shape = elements[element];
            float shaderKind = ShaderKind(kind);
            float paint = !PaintsStroke(kind) ? PAINT_FILL
                    : kind == KIND_STROKE && shape.nonScalingStroke() ? PAINT_STROKE_PIXELS : PAINT_STROKE;
            float width = kind != KIND_STROKE ? 0f
                    : strokeWidths != null && !Float.isNaN(strokeWidths[element]) ? strokeWidths[element]
                    : shape.strokeWidth();
            int gradient = shape.gradient(kind) + 1;
            int first = parts[at0 + PART_FIRST_VERTEX];
            int count = parts[at0 + PART_VERTEX_COUNT];
            int extra = parts[at0 + PART_FIRST_EXTRA];
            for (int v = 0; v < count; ++v) {
                int at = (first + v) * STATIC_VERTEX_BYTES;
                out.putFloat(at, bases[(first + v) * 2]);
                out.putFloat(at + 4, bases[(first + v) * 2 + 1]);
                for (int k = 0; k < 4; ++k) {
                    // A fill: no extrusion, inside along, no limit
                    out.putFloat(at + 8 + 4 * k, extra < 0 ? 0f : extrusions[(extra + v) * 4 + k]);
                    out.putFloat(at + 24 + 4 * k, extra < 0 ? FillCoverage(k) : coverages[(extra + v) * 4 + k]);
                }
                out.putFloat(at + STATIC_PAINT, shaderKind);
                out.putFloat(at + STATIC_PAINT + 4, paint);
                out.putFloat(at + 48, width);
                out.putInt(at + STATIC_ELEMENT, element);
                out.putInt(at + STATIC_GRADIENT, gradient);
            }
            int firstIndex = parts[at0 + PART_FIRST_INDEX];
            int partIndices = parts[at0 + PART_INDEX_COUNT];
            for (int i = firstIndex; i < firstIndex + partIndices; ++i)
                outIndices.put(i, first + indices[i]);
        }
    }

    // Replaces the local gradient + 1 of count static vertices by the row + 1 of the gradient table (0: none, or the
    // average color when rows is null)
    static void PutGradientRows(ByteBuffer vertices, int count, int[] rows) {
        for (int v = 0; v < count; ++v) {
            int at = v * STATIC_VERTEX_BYTES + STATIC_GRADIENT;
            int local = vertices.getInt(at);
            if (local > 0)
                vertices.putInt(at, rows == null ? 0 : rows[local - 1] + 1);
        }
    }

    // The coverage of a vertex of a fill: inside along, no limit
    private static float FillCoverage(int component) {
        return component == 2 ? -1f : component == 3 ? StrokeGeometry.NO_LIMIT : 0f;
    }

    // The bytes of the static vertices and indices (on the CPU until sent, then on the GPU)
    private long gpuBytes() {
        return (long) vertexCount * STATIC_VERTEX_BYTES + 4L * indexCount;
    }

    public SVGDocument document() {
        return document;
    }

    public int level() {
        return level;
    }

    // The pixels per virtual pixel its non-scaling strokes are made for (SVGGeometryBuilder.build)
    public int pixelScale() {
        return pixelScale;
    }

    // True for a geometry cropped to a region of the root (its curves out of it replaced by their chords)
    public boolean isCropped() {
        return crop != null;
    }

    // The region of a cropped geometry in user units of the root, null for the whole document; never changed
    public PathCrop crop() {
        return crop;
    }

    // The table of the nodes, the same object for the region built with this geometry as its reference
    Node[] nodeArray() {
        return nodes;
    }

    // A copy of its box (min x, min y, max x, max y)
    float[] boxCopy() {
        return box.clone();
    }

    public int vertexCount() {
        return vertexCount;
    }

    public int indexCount() {
        return indexCount;
    }

    public int partCount() {
        return parts.length / PART_STRIDE;
    }

    public int elementCount() {
        return elements.length;
    }

    public boolean isEmpty() {
        return indexCount == 0;
    }

    /*
     * The static vertices of the GPU (STATIC_VERTEX_BYTES each, from 0 to the capacity) and the indices of the level
     * (relative to its first vertex); null when empty, and once sent. Main thread once published.
     */
    public ByteBuffer staticVertices() {
        return staticVertices;
    }

    public IntBuffer staticIndices() {
        return staticIndices;
    }

    /*
     * The rows of the gradient table of the level put in its static vertices (aGradient: the row + 1), by local index
     * of its gradients; null: the gradients in their average color (aGradient 0). Main thread, before sending.
     */
    void putGradientRows(int[] rows) {
        if (staticVertices != null)
            PutGradientRows(staticVertices, vertexCount, rows);
    }

    /*
     * The static vertices and indices sent in this range of the shared geometry: the arrays of vertices and indices
     * dropped, the bytes of the GPU counted instead. Main thread, before the cache counts the geometry.
     */
    void sent(SharedRange sentRange) {
        range = sentRange;
        sent = true;
        bytes -= 4L * (bases.length + extrusions.length + coverages.length + indices.length);
        bases = extrusions = coverages = new float[0];
        indices = new int[0];
        staticVertices = null;
        staticIndices = null;
    }

    // Sent to the GPU (sent called). Main thread
    public boolean isSent() {
        return sent;
    }

    // Its range of the shared geometry, null when not sent (no GL, empty). Main thread
    public SharedRange range() {
        return range;
    }

    // The arrays themselves, never written (read by the worker that builds, then the main thread); replaced by empty
    // arrays once sent (main thread)
    public float[] bases() {
        return bases;
    }

    public float[] extrusions() {
        return extrusions;
    }

    public float[] coverages() {
        return coverages;
    }

    public int[] indices() {
        return indices;
    }

    public int[] parts() {
        return parts;
    }

    public int part(int part, int field) {
        return parts[part * PART_STRIDE + field];
    }

    public Element element(int index) {
        return elements[index];
    }

    // The nodes reached by a handle, in the order of the document
    public int nodeCount() {
        return nodes.length;
    }

    public Node node(int index) {
        return nodes[index];
    }

    // The indices of the nodes of an id in the table, in the order of the document (never written); empty when none
    public int[] nodesOf(String id) {
        int[] found = nodesById.get(id);
        return found == null ? NO_NODES : found;
    }

    // The clipped nodes, in the order of the document (an ancestor before its descendants)
    public int clipUseCount() {
        return clipUses.length;
    }

    public ClipUse clipUse(int index) {
        return clipUses[index];
    }

    // The first index of the parts of the element in the indices of the level; elementCount gives the index count.
    // The indices of an element, and those of a range of elements, are contiguous
    public int elementIndexStart(int element) {
        return elementIndexStarts[element];
    }

    // The elements themselves (never written), for the instance geometry of the same package
    Element[] elements() {
        return elements;
    }

    // The innermost node of the table whose range holds the element, -1 when none
    public int innermostNode(int element) {
        return innermostNodes[element];
    }

    // The layers of opacity (Layer), in the order of the document
    public int layerCount() {
        return layers.length;
    }

    public Layer layer(int index) {
        return layers[index];
    }

    /*
     * The box of every vertex in the user units of the root (min x, min y, max x, max y), widened by the strokes whose
     * width is in user units (their longest extrusion); false when there is no vertex
     */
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

    /*
     * How far beyond the box a vertex may go, in pixels of the screen, for a space of the root that keeps its
     * proportions: the fringes of one pixel and the strokes of vector-effect: non-scaling-stroke (their width in
     * virtual pixels, times pixelScale), multiplied by how much each element stretches one axis more than the other
     */
    public float pixelMargin() {
        return pixelMargin;
    }

    // The number of gradients painted
    public int gradientCount() {
        return gradientParams.length / SVGGradientMath.PARAM_FLOATS;
    }

    // SVGGradientMath.RAMP_BYTES bytes by gradient, in the order of their local index (never written); empty once
    // released
    public byte[] gradientRamps() {
        return gradientRamps;
    }

    // The ramps copied into the gradient table: dropped from here and from bytes(). Main thread, before the cache
    // counts the geometry
    void releaseGradientRamps() {
        bytes -= gradientRamps.length;
        gradientRamps = new byte[0];
    }

    // The gradient of the file a painted gradient (local index) comes from
    public SVGGradient gradientSource(int gradient) {
        return gradientSources[gradient];
    }

    // The box of the fill a painted gradient is placed on: 4 floats from gradient * 4 (min x, min y, max x, max y),
    // never written
    public float[] gradientBoxes() {
        return gradientBoxes;
    }

    // SVGGradientMath.PARAM_FLOATS floats by gradient, in the order of their local index (never written)
    public float[] gradientParams() {
        return gradientParams;
    }

    /* An estimate of the memory held: the arrays, the elements */
    public long bytes() {
        return bytes;
    }

    // The strokeKind of the shader for a kind of part: a stroke turned into a fill is drawn as a fill and the fringe
    // of a stroke turned into a fill
    public static int ShaderKind(int kind) {
        return kind == KIND_STROKE_FILL ? KIND_FILL : kind == KIND_STROKE_FRINGE ? SHADER_STROKE_FRINGE : kind;
    }

    // True for the parts in the paint of the stroke: the stroke extruded by the shader or turned into a fill
    public static boolean PaintsStroke(int kind) {
        return kind == KIND_STROKE || kind == KIND_STROKE_FILL || kind == KIND_STROKE_FRINGE;
    }

    @Override
    public String toString() {
        return "SVGGeometry(level " + level + ", " + elements.length + " elements, " + vertexCount() + " vertices, "
                + indices.length / 3 + " triangles, " + gradientCount() + " gradients, " + bytes + " bytes)";
    }

    /*
     * A drawn shape: its transformation into the user units of the root (those of its groups and its own), its paints
     * (a color, a gradient with its local index and its average color, or the current color, given by the renderer or
     * else the color property of the shape) and their opacities (fill-opacity or stroke-opacity times the opacity of
     * the shape and of each of its groups: in vector a group with an opacity is not drawn apart, its opacity is
     * multiplied into each shape; drawn into a texture, its layer is: opacityInLayer, Layer)
     */
    public static final class Element {
        private final SVGShape shape;
        private final Matrix3x2f transform;
        private final ESVGPaintType fillType;
        private final int fillColor;
        private final int fillGradient;
        private final float fillOpacity;
        private final ESVGPaintType strokeType;
        private final int strokeColor;
        private final int strokeGradient;
        private final float strokeOpacity;
        private final float strokeWidth;
        private final boolean nonScalingStroke;
        private final boolean visibleInFile;
        private final int visibilityNode;
        private final float fillOpacityInLayer;
        private final float strokeOpacityInLayer;
        private final int layer;

        Element(SVGShape shape, Matrix3x2f transform, ESVGPaintType fillType, int fillColor, int fillGradient,
                float fillOpacity, ESVGPaintType strokeType, int strokeColor, int strokeGradient, float strokeOpacity,
                float strokeWidth, boolean nonScalingStroke, boolean visibleInFile, int visibilityNode,
                float fillOpacityInLayer, float strokeOpacityInLayer, int layer) {
            this.fillOpacityInLayer = fillOpacityInLayer;
            this.strokeOpacityInLayer = strokeOpacityInLayer;
            this.layer = layer;
            this.shape = shape;
            this.transform = transform;
            this.fillType = fillType;
            this.fillColor = fillColor;
            this.fillGradient = fillGradient;
            this.fillOpacity = fillOpacity;
            this.strokeType = strokeType;
            this.strokeColor = strokeColor;
            this.strokeGradient = strokeGradient;
            this.strokeOpacity = strokeOpacity;
            this.strokeWidth = strokeWidth;
            this.nonScalingStroke = nonScalingStroke;
            this.visibleInFile = visibleInFile;
            this.visibilityNode = visibilityNode;
        }

        public SVGShape shape() {
            return shape;
        }

        // From the space of the shape to the user units of the root (read only)
        public Matrix3x2fc transform() {
            return transform;
        }

        // NONE, COLOR, CURRENT_COLOR or GRADIENT
        public ESVGPaintType fillType() {
            return fillType;
        }

        // 0xRRGGBBAA: the color, the average of a gradient, or the color property for CURRENT_COLOR
        public int fillColor() {
            return fillColor;
        }

        // Multiplied into the alpha of the fill color: fill-opacity, opacity of the shape and of its groups
        public float fillOpacity() {
            return fillOpacity;
        }

        public ESVGPaintType strokeType() {
            return strokeType;
        }

        public int strokeColor() {
            return strokeColor;
        }

        public float strokeOpacity() {
            return strokeOpacity;
        }

        // In the units of the shape, or in pixels for a non-scaling stroke
        public float strokeWidth() {
            return strokeWidth;
        }

        public boolean nonScalingStroke() {
            return nonScalingStroke;
        }

        // False for a shape hidden by the file (built because a handle may show it): display: none of a node above,
        // or its visibility
        public boolean visibleInFile() {
            return visibleInFile;
        }

        // For a shape hidden by its visibility: the node of the table that shows it (the highest reached among the
        // shape and the groups it inherits visibility: hidden from, else the nearest reached above them); -1 otherwise
        public int visibilityNode() {
            return visibilityNode;
        }

        // The paint of a kind of part: the one of the stroke for its parts (PaintsStroke), else the one of the fill
        public ESVGPaintType type(int kind) {
            return PaintsStroke(kind) ? strokeType : fillType;
        }

        public int color(int kind) {
            return PaintsStroke(kind) ? strokeColor : fillColor;
        }

        // The local index of the gradient of the fill (fringe included) or of the stroke, -1 without
        public int gradient(int kind) {
            return PaintsStroke(kind) ? strokeGradient : fillGradient;
        }

        public float opacity(int kind) {
            return PaintsStroke(kind) ? strokeOpacity : fillOpacity;
        }

        // The opacity of a kind of part without the opacities of its layers (drawn into its layer): fill-opacity or
        // stroke-opacity, times the opacity of the shape when the shape is not a layer itself
        public float opacityInLayer(int kind) {
            return PaintsStroke(kind) ? strokeOpacityInLayer : fillOpacityInLayer;
        }

        // The innermost layer whose range holds the element, -1 when none
        public int layer() {
            return layer;
        }
    }

    /*
     * A layer of opacity: a group or a <use> of opacity under 1, or a shape of opacity under 1 with both a fill and a
     * stroke, with at least one element. Drawn into a texture, its elements are drawn apart then laid with its
     * opacity (exact where its shapes overlap); in vector the opacity is multiplied into each shape instead
     * (Element.opacity). Its range of elements is contiguous; the layers are in the order of the document (a layer
     * before the layers inside it), nested like the tree.
     */
    public static final class Layer {
        private final int firstElement, endElement;
        private final float opacity;
        private final int parent;

        Layer(int firstElement, int endElement, float opacity, int parent) {
            this.firstElement = firstElement;
            this.endElement = endElement;
            this.opacity = opacity;
            this.parent = parent;
        }

        public int firstElement() {
            return firstElement;
        }

        // Exclusive
        public int endElement() {
            return endElement;
        }

        // The opacity of the node, in [0, 1[
        public float opacity() {
            return opacity;
        }

        // The nearest layer around this one, -1 when none
        public int parent() {
            return parent;
        }
    }

    /*
     * A node reached by a handle: the elements of its range (its shapes and those of its descendants), its nearest
     * ancestor in the table, the transformation from the space of its parent to the user units of the root (P) and its
     * inverse (isInvertible false when P is not), the box of its elements in the space of its parent (the box of the
     * file, the default pivot), and whether a strict ancestor is clipped. A clip path (node null) or a shape of a clip
     * path: no element, P the identity, its clip path given, the box of its shapes in the space of its parent.
     */
    public static final class Node {
        private final SVGNode node;
        private final SVGClipPath clipPath;
        private final int parent;
        private final int firstElement, endElement;
        private final Matrix3x2f parentToRoot;
        private final Matrix3x2f rootToParent;
        private final boolean invertible;
        private final float[] box;
        private final boolean clippedAncestor;

        Node(SVGNode node, SVGClipPath clipPath, int parent, int firstElement, int endElement,
             Matrix3x2f parentToRoot, Matrix3x2f rootToParent, boolean invertible, float[] box,
             boolean clippedAncestor) {
            this.node = node;
            this.clipPath = clipPath;
            this.parent = parent;
            this.firstElement = firstElement;
            this.endElement = endElement;
            this.parentToRoot = parentToRoot;
            this.rootToParent = rootToParent;
            this.invertible = invertible;
            this.box = box;
            this.clippedAncestor = clippedAncestor;
        }

        // The drawn node, or the shape of a clip path; null for a clip path
        public SVGNode node() {
            return node;
        }

        public String id() {
            return node == null ? clipPath.id() : node.id();
        }

        // The clip path of a clip path or of a shape of a clip path, null for a drawn node
        public SVGClipPath clipPath() {
            return clipPath;
        }

        // A clip path or a shape of a clip path: not drawn, moved by its handle only where it cuts
        public boolean isClip() {
            return clipPath != null;
        }

        // A clip path itself (its shapes are its children in the table)
        public boolean isClipPath() {
            return clipPath != null && node == null;
        }

        // The index of the nearest ancestor in the table, -1 when none
        public int parent() {
            return parent;
        }

        // The first element of its range
        public int firstElement() {
            return firstElement;
        }

        // After the last element of its range (firstElement when it has none)
        public int endElement() {
            return endElement;
        }

        // P: from the space of its parent to the user units of the root (read only)
        public Matrix3x2fc parentToRoot() {
            return parentToRoot;
        }

        // The inverse of P (read only), the identity when P is not invertible
        public Matrix3x2fc rootToParent() {
            return rootToParent;
        }

        public boolean isInvertible() {
            return invertible;
        }

        // The box of its elements in the space of its parent; false without vertex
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

        // The default pivot, in the space of its parent: the center of its box, else its origin
        public float pivotX() {
            return hasBox() ? 0.5f * (box[0] + box[2]) : transform().m20();
        }

        public float pivotY() {
            return hasBox() ? 0.5f * (box[1] + box[3]) : transform().m21();
        }

        private Matrix3x2fc transform() {
            return node == null ? clipPath.transform() : node.transform();
        }

        // false for display: none in the file
        public boolean displayedInFile() {
            return node == null || node.displayed();
        }

        // Shown by the file: displayed and visible
        public boolean visibleInFile() {
            return node == null || node.displayed() && node.style().visible();
        }

        public boolean hasClippedAncestor() {
            return clippedAncestor;
        }
    }

    /*
     * A node cut by a clip path (a shape, a group, a <use>; in the table or not): the elements of its range, the
     * innermost node of the table at it (itself included; its handle and those above move the clip with it), the node
     * of its clip path in the table, and the transformation from its space (its own transformation included) to the
     * user units of the root in the file
     */
    public static final class ClipUse {
        private final SVGNode node;
        private final SVGClipPath clipPath;
        private final int firstElement, endElement;
        private final int holder;
        private final int clipNode;
        private final Matrix3x2f transform;

        ClipUse(SVGNode node, SVGClipPath clipPath, int firstElement, int endElement, int holder, int clipNode,
                Matrix3x2f transform) {
            this.node = node;
            this.clipPath = clipPath;
            this.firstElement = firstElement;
            this.endElement = endElement;
            this.holder = holder;
            this.clipNode = clipNode;
            this.transform = transform;
        }

        public SVGNode node() {
            return node;
        }

        public SVGClipPath clipPath() {
            return clipPath;
        }

        public int firstElement() {
            return firstElement;
        }

        // After the last element of its range
        public int endElement() {
            return endElement;
        }

        // The innermost node of the table at the clipped node (itself included), -1 when none
        public int holder() {
            return holder;
        }

        // The node of its clip path in the table
        public int clipNode() {
            return clipNode;
        }

        // From the space of the clipped node to the user units of the root, in the file (read only)
        public Matrix3x2fc transform() {
            return transform;
        }
    }
}
