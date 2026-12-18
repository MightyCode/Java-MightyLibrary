package io.github.mightycode.mightylib.resources.svg;

import org.joml.Matrix3x2f;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Immutable tree of an SVG file, readable from any thread: its size, its {@code viewBox}, the root group and the nodes
 * found by id, the gradients and the clip paths. Read by {@link SVGData}; a project may draw it with its own renderer.
 */
public final class SVGDocument {
    private final float width, height;
    private final boolean hasViewBox;
    private final float viewBoxX, viewBoxY, viewBoxWidth, viewBoxHeight;
    private final ESVGAlign align;
    private final boolean slice;
    private final SVGGroup root;
    private final Map<String, SVGNode> nodesById;
    private final Map<String, List<SVGNode>> allNodesById;
    private final Map<String, SVGGradient> gradientsById;
    private final List<SVGGradient> gradients;
    private final Map<String, SVGClipPath> clipPathsById;
    private final List<SVGClipPath> clipPaths;
    private final List<SVGAnimation> animations;
    private final Map<String, Integer> problems;
    private final int nodeCount;
    private final int pathCount;
    private final long coordinateCount;

    SVGDocument(float width, float height, boolean hasViewBox, float[] viewBox, ESVGAlign align, boolean slice,
                SVGGroup root, Map<String, SVGNode> nodesById, Map<String, List<SVGNode>> allNodesById,
                Map<String, SVGGradient> gradientsById,
                List<SVGGradient> gradients, Map<String, SVGClipPath> clipPathsById, List<SVGClipPath> clipPaths,
                List<SVGAnimation> animations, Map<String, Integer> problems, int pathCount,
                long coordinateCount) {
        this.width = width;
        this.height = height;
        this.hasViewBox = hasViewBox;
        this.viewBoxX = viewBox[0];
        this.viewBoxY = viewBox[1];
        this.viewBoxWidth = viewBox[2];
        this.viewBoxHeight = viewBox[3];
        this.align = align;
        this.slice = slice;
        this.root = root;
        this.nodesById = Collections.unmodifiableMap(nodesById);
        this.allNodesById = Collections.unmodifiableMap(allNodesById);
        this.gradientsById = Collections.unmodifiableMap(gradientsById);
        this.gradients = Collections.unmodifiableList(gradients);
        this.clipPathsById = Collections.unmodifiableMap(clipPathsById);
        this.clipPaths = Collections.unmodifiableList(clipPaths);
        this.animations = Collections.unmodifiableList(animations);
        this.problems = Collections.unmodifiableMap(problems);
        this.nodeCount = root.countNodes();
        this.pathCount = pathCount;
        this.coordinateCount = coordinateCount;
    }

    /** Width of the document ({@code width} of the root, else of its {@code viewBox}), in pixels at 96 dpi. */
    public float width() {
        return width;
    }

    /** Height of the document, in pixels at 96 dpi. */
    public float height() {
        return height;
    }

    /** True when the root has a valid {@code viewBox}; without it, the viewBox is (0, 0, width, height). */
    public boolean hasViewBox() {
        return hasViewBox;
    }

    public float viewBoxX() {
        return viewBoxX;
    }

    public float viewBoxY() {
        return viewBoxY;
    }

    public float viewBoxWidth() {
        return viewBoxWidth;
    }

    public float viewBoxHeight() {
        return viewBoxHeight;
    }

    /** Alignment of the viewBox in a viewport of another aspect ratio ({@code preserveAspectRatio}). */
    public ESVGAlign align() {
        return align;
    }

    /** True for {@code slice} (the viewBox covers the viewport, cut), false for {@code meet} (all of it shown). */
    public boolean slice() {
        return slice;
    }

    /** Id of the rectangle that gives the nine-slice margins of a file by default ({@link #nineSliceMargins}). */
    public static final String NINE_SLICE_ID = "slice";

    /**
     * Nine-slice margins given by the {@code <rect>} of this id in the drawn tree: the distances from the left, top,
     * right and bottom sides of the viewBox to those of the box of the rectangle, in user units of the root (its
     * transformation and those of its groups included), written in x, y, z, w of dest and returned; a distance below
     * 0 is 0. Null when no {@code <rect>} has this id, or when its width or height is missing or not above 0 (dest
     * unchanged).
     */
    public Vector4f nineSliceMargins(String id, Vector4f dest) {
        SVGNode node = find(id);
        if (!(node instanceof SVGShape))
            return null;
        SVGBasicShape shape = ((SVGShape) node).basicShape();
        if (shape == null || shape.kind() != ESVGBasicShape.RECT)
            return null;

        Matrix3x2f toRoot = new Matrix3x2f(node.transform());
        for (SVGNode parent = node.parent(); parent != null; parent = parent.parent())
            toRoot = new Matrix3x2f(parent.transform()).mul(toRoot);

        float x = shape.value(ESVGAnimatedAttribute.X), y = shape.value(ESVGAnimatedAttribute.Y);
        float width = shape.value(ESVGAnimatedAttribute.WIDTH), height = shape.value(ESVGAnimatedAttribute.HEIGHT);
        // A rectangle that draws nothing gives no margins (NaN: the attribute missing)
        if (!(width > 0) || !(height > 0))
            return null;
        if (Float.isNaN(x))
            x = 0;
        if (Float.isNaN(y))
            y = 0;
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        Vector2f corner = new Vector2f();
        for (int i = 0; i < 4; ++i) {
            toRoot.transformPosition(corner.set(i == 1 || i == 2 ? x + width : x, i >= 2 ? y + height : y));
            minX = Math.min(minX, corner.x);
            minY = Math.min(minY, corner.y);
            maxX = Math.max(maxX, corner.x);
            maxY = Math.max(maxY, corner.y);
        }

        return dest.set(Math.max(0, minX - viewBoxX), Math.max(0, minY - viewBoxY),
                Math.max(0, viewBoxX + viewBoxWidth - maxX), Math.max(0, viewBoxY + viewBoxHeight - maxY));
    }

    /** The root {@code <svg>} as a group. */
    public SVGGroup root() {
        return root;
    }

    /**
     * The node with this id in the drawn tree, null when none: not one inside {@code <defs>}, nor a copy made by a
     * {@code <use>} (the {@code <use>} itself is found by its own id).
     */
    public SVGNode find(String id) {
        return nodesById.get(id);
    }

    /**
     * The nodes drawn for the element with this id, in the order of the document (unmodifiable, empty when none): the
     * one found by {@link #find(String)} when it is drawn where it is, and its copies made by {@code <use>}, also
     * those of an element inside {@code <defs>} or a {@code <symbol>}. A second element with the same id is not
     * included.
     */
    public List<SVGNode> findAll(String id) {
        List<SVGNode> nodes = allNodesById.get(id);
        return nodes == null ? Collections.emptyList() : nodes;
    }

    /** The gradient with this id, null when none. */
    public SVGGradient gradient(String id) {
        return gradientsById.get(id);
    }

    /** Every gradient of the file that has an id, in the order of the file (unmodifiable). */
    public List<SVGGradient> gradients() {
        return gradients;
    }

    /** The clip path with this id, null when none (or one that is never used). */
    public SVGClipPath clipPath(String id) {
        return clipPathsById.get(id);
    }

    /** Every clip path used by the drawn tree (unmodifiable). */
    public List<SVGClipPath> clipPaths() {
        return clipPaths;
    }

    /**
     * Every animation of the file that a renderer can play, in the order of the document (unmodifiable, empty when
     * none); those it can't are counted in {@link #problems()}.
     */
    public List<SVGAnimation> animations() {
        return animations;
    }

    /**
     * What the file uses that is not supported or is invalid, with the number of times (unmodifiable, empty when
     * none): the elements, attributes, properties and values that the tree ignores.
     */
    public Map<String, Integer> problems() {
        return problems;
    }

    /**
     * The {@link #problems()} in one line, in the order of their first report, a count after those met more than
     * once: {@code "element <text> (x2), property filter"}; empty when none.
     */
    public String problemSummary() {
        return SVGProblems.summary(problems);
    }

    /** Number of nodes of the drawn tree, the root included. */
    public int nodeCount() {
        return nodeCount;
    }

    /** Number of shapes of the drawn tree. */
    public int pathCount() {
        return pathCount;
    }

    /** Number of coordinates of the paths of the drawn tree and of the clip paths (x and y each count). */
    public long coordinateCount() {
        return coordinateCount;
    }

    /**
     * Transformation from the user units of the root to a viewport of this size whose top left corner is (0, 0): the
     * viewBox scaled and aligned by {@code preserveAspectRatio}. Writes into dest and returns it.
     */
    public Matrix3x2f viewportTransform(float viewportWidth, float viewportHeight, Matrix3x2f dest) {
        return viewBoxTransform(viewBoxX, viewBoxY, viewBoxWidth, viewBoxHeight, align, slice, viewportWidth,
                viewportHeight, dest);
    }

    static Matrix3x2f viewBoxTransform(float x, float y, float width, float height, ESVGAlign align, boolean slice,
                                       float viewportWidth, float viewportHeight, Matrix3x2f dest) {
        if (!(width > 0) || !(height > 0))
            return dest.identity();
        float sx = viewportWidth / width;
        float sy = viewportHeight / height;
        if (align != ESVGAlign.NONE) {
            float scale = slice ? Math.max(sx, sy) : Math.min(sx, sy);
            sx = scale;
            sy = scale;
        }
        float tx = -x * sx;
        float ty = -y * sy;
        if (align != ESVGAlign.NONE) {
            tx += (viewportWidth - width * sx) * align.x();
            ty += (viewportHeight - height * sy) * align.y();
        }
        return dest.translation(tx, ty).scale(sx, sy);
    }

    long estimatedBytes() {
        long bytes = 256L + root.estimatedBytes() + nodesById.size() * 48L + allNodesById.size() * 64L;
        for (List<SVGNode> nodes : allNodesById.values())
            bytes += nodes.size() * 8L;
        for (SVGGradient gradient : gradients)
            bytes += gradient.estimatedBytes();
        for (SVGClipPath clipPath : clipPaths)
            bytes += clipPath.estimatedBytes();
        for (SVGAnimation animation : animations)
            bytes += animation.estimatedBytes();
        return bytes;
    }
}
