package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.resources.svg.ESVGPaintType;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;
import io.github.mightycode.mightylib.resources.svg.SVGShape;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/*
 * The geometry of a whole SVG document at one level of detail, for utils/stroke2DVertex.glsl: immutable once built
 * (SVGGeometryBuilder), without GL, read by any thread, shared by every renderer of the document at that level.
 *
 * Each drawn shape (an Element: its transformation from its own space to the user units of the root, its paints and
 * opacities, its stroke width) gives up to three parts, in drawing order: its fill (triangles fully covered), the
 * fringe of anti-aliasing of the fill, its stroke; paint-order may put the stroke first. The vertices of a part are in
 * the space of its shape (bases), with, for a fringe or a stroke, their extrusions and coverage (4 floats each, as
 * StrokeGeometry packs them); the indices of a part start at 0 on its first vertex. The colors are not in the vertices:
 * they are read from the elements when a renderer writes them, so a tint or an opacity costs no new geometry.
 */
public final class SVGGeometry {
    // strokeKind of utils/stroke2DVertex.glsl
    public static final int KIND_FILL = 0;
    public static final int KIND_FRINGE = 1;
    public static final int KIND_STROKE = 2;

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

    // Rough size of an Element and its matrix (headers, fields, references)
    private static final long ELEMENT_BYTES = 160;
    private static final long OBJECT_BYTES = 96;

    private final SVGDocument document;
    private final int level;
    private final float[] bases;
    private final float[] extrusions;
    private final float[] coverages;
    private final int[] indices;
    private final int[] parts;
    private final Element[] elements;
    private final float[] box;
    private final float pixelMargin;
    private final long bytes;

    SVGGeometry(SVGDocument document, int level, float[] bases, float[] extrusions, float[] coverages, int[] indices,
                int[] parts, Element[] elements, float[] box, float pixelMargin) {
        this.document = document;
        this.level = level;
        this.bases = bases;
        this.extrusions = extrusions;
        this.coverages = coverages;
        this.indices = indices;
        this.parts = parts;
        this.elements = elements;
        this.box = box;
        this.pixelMargin = pixelMargin;
        this.bytes = OBJECT_BYTES + 4L * (bases.length + extrusions.length + coverages.length + indices.length
                + parts.length + box.length) + 8L * elements.length + ELEMENT_BYTES * elements.length;
    }

    public SVGDocument document() {
        return document;
    }

    public int level() {
        return level;
    }

    public int vertexCount() {
        return bases.length / 2;
    }

    public int indexCount() {
        return indices.length;
    }

    public int partCount() {
        return parts.length / PART_STRIDE;
    }

    public int elementCount() {
        return elements.length;
    }

    public boolean isEmpty() {
        return indices.length == 0;
    }

    // The arrays themselves, never written (shared by every thread)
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
     * pixels), multiplied by how much each element stretches one axis more than the other
     */
    public float pixelMargin() {
        return pixelMargin;
    }

    /* An estimate of the memory held: the arrays, the elements */
    public long bytes() {
        return bytes;
    }

    @Override
    public String toString() {
        return "SVGGeometry(level " + level + ", " + elements.length + " elements, " + vertexCount() + " vertices, "
                + indices.length / 3 + " triangles, " + bytes + " bytes)";
    }

    /*
     * A drawn shape: its transformation into the user units of the root (those of its groups and its own), its paints
     * (a color, the average color of a gradient, or the current color, given by the renderer or else the color
     * property of the shape) and their opacities (fill-opacity or stroke-opacity times the opacity of the shape and of
     * each of its groups: a group with an opacity is not drawn apart, its opacity is multiplied into each shape)
     */
    public static final class Element {
        private final SVGShape shape;
        private final Matrix3x2f transform;
        private final ESVGPaintType fillType;
        private final int fillColor;
        private final float fillOpacity;
        private final ESVGPaintType strokeType;
        private final int strokeColor;
        private final float strokeOpacity;
        private final float strokeWidth;
        private final boolean nonScalingStroke;

        Element(SVGShape shape, Matrix3x2f transform, ESVGPaintType fillType, int fillColor, float fillOpacity,
                ESVGPaintType strokeType, int strokeColor, float strokeOpacity, float strokeWidth,
                boolean nonScalingStroke) {
            this.shape = shape;
            this.transform = transform;
            this.fillType = fillType;
            this.fillColor = fillColor;
            this.fillOpacity = fillOpacity;
            this.strokeType = strokeType;
            this.strokeColor = strokeColor;
            this.strokeOpacity = strokeOpacity;
            this.strokeWidth = strokeWidth;
            this.nonScalingStroke = nonScalingStroke;
        }

        public SVGShape shape() {
            return shape;
        }

        // From the space of the shape to the user units of the root (read only)
        public Matrix3x2fc transform() {
            return transform;
        }

        // NONE, COLOR (a gradient is its average color) or CURRENT_COLOR
        public ESVGPaintType fillType() {
            return fillType;
        }

        // 0xRRGGBBAA: the color, the average of the gradient, or the color property for CURRENT_COLOR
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

        public ESVGPaintType type(int kind) {
            return kind == KIND_STROKE ? strokeType : fillType;
        }

        public int color(int kind) {
            return kind == KIND_STROKE ? strokeColor : fillColor;
        }

        public float opacity(int kind) {
            return kind == KIND_STROKE ? strokeOpacity : fillOpacity;
        }
    }
}
