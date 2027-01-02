package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.graphics.path.EFillRule;
import io.github.mightycode.mightylib.graphics.path.FillGeometry;
import io.github.mightycode.mightylib.graphics.path.PathBounds;
import io.github.mightycode.mightylib.graphics.path.PathCrop;
import io.github.mightycode.mightylib.graphics.path.PathDetail;
import io.github.mightycode.mightylib.graphics.path.PathFlattener;
import io.github.mightycode.mightylib.graphics.path.PathRegion;
import io.github.mightycode.mightylib.graphics.path.PathTessellator;
import io.github.mightycode.mightylib.graphics.path.PolylineTrim;
import io.github.mightycode.mightylib.graphics.path.Polylines;
import io.github.mightycode.mightylib.graphics.path.VectorPath;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeCap;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeJoin;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.StrokeGeometry;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.PathStrokes;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.StrokeOutline;
import io.github.mightycode.mightylib.resources.svg.ESVGAnimatedAttribute;
import io.github.mightycode.mightylib.resources.svg.ESVGPaintType;
import io.github.mightycode.mightylib.resources.svg.ESVGUnits;
import io.github.mightycode.mightylib.resources.svg.ESVGBasicShape;
import io.github.mightycode.mightylib.resources.svg.SVGBasicShape;
import io.github.mightycode.mightylib.resources.svg.SVGClipPath;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;
import io.github.mightycode.mightylib.resources.svg.SVGGradient;
import io.github.mightycode.mightylib.resources.svg.SVGGroup;
import io.github.mightycode.mightylib.resources.svg.SVGNode;
import io.github.mightycode.mightylib.resources.svg.SVGPaint;
import io.github.mightycode.mightylib.resources.svg.SVGShape;
import io.github.mightycode.mightylib.resources.svg.SVGStyle;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/*
 * Builds the SVGGeometry of a document at a level of detail: each drawn shape (displayed, visible, with a fill or a
 * stroke) flattened at the tolerance of the level divided by the largest scale of its transformation (a quarter of a
 * pixel on screen, even for a shape scaled up in the file), filled under its rule with the fringe of its fill, stroked
 * with its joins, caps, miter limit and dashes (in its user units), the same way as PathRenderer (PathStrokes): the
 * stroke turned into a fill with its own fringe (StrokeOutline, covered once where it overlaps itself), a
 * non-scaling stroke extruded by the shader (its width in pixels). The clip paths of the shape and of its groups are
 * intersected with its fills and strokes (PathTessellator.fillClipped): one region per clipped node, built in the user
 * units of the root and moved into the space of the shape; a clipped non-scaling stroke is turned into a fill at its
 * width in pixels of the level.
 * The shapes hidden by the file that a game may show are built too, marked hidden: those under a node with display:
 * none that holds an id (SVGDocument.findAll), and those with visibility: hidden set on a node with an id, the shape
 * or a group it inherits it from (visibilityNode). A shape hidden only by nodes without id is not built.
 * The table of the nodes (SVGGeometry.Node) ends with the clip paths and their shapes that hold an id; each clipped
 * node is a clip use (SVGGeometry.ClipUse), for the instance geometry of a renderer whose handles move a clip or a node
 * under it.
 * The instance geometry of a renderer (buildInstance): the elements its handles change, rebuilt one by one from their
 * shape the same way, with their trim (PolylineTrim on the flattened stroke, the fill whole), their dash offset (the
 * dashes fixed on the whole line) and their clips (the handles of the clip path and of its shapes in front of their
 * transforms; each region moved into the shape by the handles between the node the clip follows and the element),
 * into a buffer apart with the same element numbers. On the main thread, by a builder of its own.
 * Without GL nor engine: built on the workers. Not thread-safe (one per thread); reusable, allocating only the geometry
 * it returns once its arrays have grown.
 */
public final class SVGGeometryBuilder {
    private final PathFlattener flattener = new PathFlattener();
    private final Polylines lines = new Polylines();
    private final PathTessellator tessellator = new PathTessellator();
    private final FillGeometry fill = new FillGeometry();
    private final StrokeGeometry.Builder stroke = new StrokeGeometry.Builder();
    private final PathStrokes strokes = new PathStrokes();
    // Arrays of dash lengths by count, reused
    private float[][] dashArrays = new float[8][];

    // The geometry being built
    private float[] bases = new float[512];
    private int vertexCount;
    private float[] extrusions = new float[1024];
    private float[] coverages = new float[1024];
    private int extraCount;
    private int[] indices = new int[768];
    private int indexCount;
    private int[] parts = new int[SVGGeometry.PART_STRIDE * 16];
    private int partCount;
    private SVGGeometry.Element[] elements = new SVGGeometry.Element[16];
    private int elementCount;
    private final float[] box = new float[4];
    private final float[] fillBox = new float[4];
    private float pixelMargin;
    // The gradients painted: a ramp and parameters each (SVGGradientMath)
    private byte[] ramps = new byte[SVGGradientMath.RAMP_BYTES * 4];
    private float[] gradientParams = new float[SVGGradientMath.PARAM_FLOATS * 4];
    private SVGGradient[] gradientSources = new SVGGradient[4];
    private float[] gradientBoxes = new float[4 * 4];
    private int gradientCount;

    private static final Matrix3x2fc IDENTITY = new Matrix3x2f();

    // The walk through the tree: the transformation of each depth into the root
    private Matrix3x2f[] transforms = new Matrix3x2f[16];
    private int level;
    // The pixels per virtual pixel: the unit of the width of the non-scaling strokes
    private int pixelScale;
    private String name;
    // The paint being resolved
    private ESVGPaintType paintType;
    private int paintColor;
    private SVGGradient paintGradient;
    // Scales of the transformation of the shape being built: largest and smallest singular values
    private float largestScale, smallestScale;
    // The document being built and, by id, the nodes a handle reaches (SVGDocument.findAll), for the long lists
    private SVGDocument document;
    private final Map<String, Set<SVGNode>> reachedById = new HashMap<>();
    // The table of the nodes reached (SVGGeometry.Node), being built: their index by node, the innermost node of each
    // element
    private final List<PendingNode> pendingNodes = new ArrayList<>();
    private final IdentityHashMap<SVGNode, Integer> nodeIndices = new IdentityHashMap<>();
    private int[] innermostNodes = new int[16];
    // The clipped nodes visited, until their range is known
    private final List<PendingClipUse> clipUses = new ArrayList<>();
    // The layers of opacity (SVGGeometry.Layer) being built, in the order of the document: first element, end element
    // (-1 while open), parent layer, and their opacities
    private int[] layerRanges = new int[3 * 8];
    private float[] layerOpacities = new float[8];
    private int layerCount;

    // A node of the table until its range is known
    private static final class PendingNode {
        final SVGNode node;
        // A clip path or a shape of one: its clip path, its box given
        SVGClipPath clipPath;
        final int parent;
        final int firstElement;
        final Matrix3x2f parentToRoot;
        final Matrix3x2f rootToParent = new Matrix3x2f();
        final boolean invertible;
        final boolean clippedAncestor;
        final float[] box = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY,
                Float.NEGATIVE_INFINITY};
        int endElement;

        PendingNode(SVGNode node, int parent, int firstElement, Matrix3x2fc parentToRoot, boolean clippedAncestor) {
            this.node = node;
            this.parent = parent;
            this.firstElement = firstElement;
            this.parentToRoot = new Matrix3x2f(parentToRoot);
            float determinant = parentToRoot.determinant();
            invertible = determinant != 0f && Float.isFinite(determinant);
            if (invertible)
                parentToRoot.invert(rootToParent);
            this.clippedAncestor = clippedAncestor;
        }

        String id() {
            return node == null ? clipPath.id() : node.id();
        }
    }

    // A clipped node until its range is known
    private static final class PendingClipUse {
        final SVGNode node;
        final int firstElement;
        final int holder;
        final Matrix3x2f transform;
        int endElement;

        PendingClipUse(SVGNode node, int firstElement, int holder, Matrix3x2fc transform) {
            this.node = node;
            this.firstElement = firstElement;
            this.holder = holder;
            this.transform = new Matrix3x2f(transform);
        }
    }

    // The clip regions of the nodes on the path from the root to the node visited, in the user units of the root: one
    // per clipped node (its polylines from the pool of the same index, its region from the pool of the same index and
    // rule: [index][rule.ordinal()])
    private final List<PathRegion> rootClips = new ArrayList<>();
    private Polylines[] rootClipLines = new Polylines[0];
    private PathRegion[][] rootClipRegions = new PathRegion[0][];
    // The same regions in the space of the shape being built, given to its fills
    private final List<PathRegion> shapeClips = new ArrayList<>();
    private Polylines[] shapeClipLines = new Polylines[0];
    private PathRegion[][] shapeClipRegions = new PathRegion[0][];
    // Scratch of the clips and of the non-scaling strokes clipped
    private final Polylines clipShapeLines = new Polylines();
    private final Polylines rootLines = new Polylines();
    private final Polylines strokeArea = new Polylines();
    private final FillGeometry clipFill = new FillGeometry();
    private final Matrix3x2f clipMatrix = new Matrix3x2f();
    private final Matrix3x2f shapeMatrix = new Matrix3x2f();
    private final Matrix3x2f inverse = new Matrix3x2f();
    // The transformation of each depth of the walk of nodeBounds, from the node whose box it measures
    private Matrix3x2f[] boundsMatrices = new Matrix3x2f[0];
    private final float[] clipBox = new float[4];
    private final float[] shapeBox = new float[4];

    // The instance geometry being built (null for a level): its level, the overrides of the renderer, the clip path
    // whose region is built, the composed transformation of the element (for the box)
    private SVGGeometry instanceGeometry;
    private SVGInstanceOverrides instanceOverrides;
    private int regionClipNode = -1;
    private Matrix3x2fc boxTransform;
    private final PolylineTrim trim = new PolylineTrim();
    private final Polylines trimmed = new Polylines();
    // The path of a basic shape made again from its animated lengths
    private final VectorPath.Builder animatedPath = new VectorPath.Builder();
    private final float[] discValues = new float[SVGBasicShape.VALUE_COUNT];
    private final Polylines measured = new Polylines();
    private final Matrix3x2f composed = new Matrix3x2f();
    private final Matrix3x2f localMatrix = new Matrix3x2f();
    private final Matrix3x2f regionMatrix = new Matrix3x2f();
    private final float[] relativeValues = new float[6];
    // The region built in user units of the root (a cropped level, or the instance on one), null for the whole
    // document; the crop of the shape flattened now, in its units
    private PathCrop rootCrop;
    private final PathCrop shapeCrop = new PathCrop();
    private final Matrix3x2f cropInverse = new Matrix3x2f();
    // By node of the table, for the trims in sequence: the build that measured it, the lengths before and in all
    private int[] sequenceBuilds = new int[0];
    private float[] sequenceBefore = new float[0];
    private float[] sequenceTotal = new float[0];
    private int instanceBuild;

    /*
     * The geometry of every drawn shape of the document at the level (PathDetail.level of the pixels per user unit of
     * the root); name: what a WARNING of the path geometry names (the file).
     */
    public SVGGeometry build(SVGDocument document, int level, String name) {
        return build(document, level, 1, null, null, name);
    }

    /*
     * The geometry of the document at the level cropped to a region of the root (user units): each path flattened
     * with the region brought into its units and widened by the reach of its stroke and a pixel of the level, its
     * curves out of it replaced by their chords (PathFlattener), the fill and the strokes exact inside it. Its box and
     * its table of the nodes (the default pivots of the handles) are those of the reference, a geometry of the whole
     * document at any level (the vertices of a region would move them with it); the box of a gradient placed on the
     * box of its fill is the exact box of the curves. A null crop builds the whole document (reference unused).
     * pixelScale: the pixels per virtual pixel (1 or more) of the surface it is drawn on, by which the width of a
     * non-scaling stroke is multiplied (in the margin, the crop and the outline of a clipped one; the shader does it
     * for the others); the anti-aliasing stays one pixel.
     */
    public SVGGeometry build(SVGDocument document, int level, int pixelScale, PathCrop crop, SVGGeometry reference,
                             String name) {
        if (document == null)
            throw new IllegalArgumentException("The document of an SVG geometry can't be null");
        if (crop != null && (reference == null || reference.isCropped() || reference.document() != document))
            throw new IllegalArgumentException("A cropped SVG geometry needs a whole geometry of its document as its"
                    + " reference");
        if (pixelScale < 1)
            throw new IllegalArgumentException("An SVG geometry for " + pixelScale + " pixels per virtual pixel");
        rootCrop = crop;
        this.level = level;
        this.pixelScale = pixelScale;
        this.name = name;
        vertexCount = extraCount = indexCount = partCount = elementCount = gradientCount = layerCount = 0;
        box[0] = box[1] = Float.POSITIVE_INFINITY;
        box[2] = box[3] = Float.NEGATIVE_INFINITY;
        pixelMargin = 0f;
        this.document = document;
        reachedById.clear();
        pendingNodes.clear();
        nodeIndices.clear();
        clipUses.clear();

        rootClips.clear();
        visit(document.root(), 0, IDENTITY, 1f, false, -1, -1);
        IdentityHashMap<SVGClipPath, Integer> clipNodes = addClipNodes();

        SVGGeometry.Node[] nodes = nodeTable();
        float[] builtBox = box.clone();
        if (crop != null) {
            if (reference.elementCount() != elementCount || reference.nodeCount() != nodes.length)
                throw new IllegalStateException("The region of " + name + " does not have the elements of its"
                        + " reference");
            nodes = reference.nodeArray();
            builtBox = reference.boxCopy();
        }
        SVGGeometry geometry = new SVGGeometry(document, level, pixelScale, Arrays.copyOf(bases, vertexCount * 2),
                Arrays.copyOf(extrusions, extraCount * 4), Arrays.copyOf(coverages, extraCount * 4),
                Arrays.copyOf(indices, indexCount), Arrays.copyOf(parts, partCount * SVGGeometry.PART_STRIDE),
                Arrays.copyOf(elements, elementCount), nodes, Arrays.copyOf(innermostNodes, elementCount),
                nodesById(), clipUseTable(clipNodes), layerTable(), builtBox, pixelMargin,
                Arrays.copyOf(ramps, gradientCount * SVGGradientMath.RAMP_BYTES),
                Arrays.copyOf(gradientParams, gradientCount * SVGGradientMath.PARAM_FLOATS),
                Arrays.copyOf(gradientSources, gradientCount), Arrays.copyOf(gradientBoxes, gradientCount * 4), crop);
        rootCrop = null;
        Arrays.fill(gradientSources, 0, gradientCount, null);
        Arrays.fill(elements, 0, elementCount, null);
        this.name = null;
        this.document = null;
        reachedById.clear();
        pendingNodes.clear();
        nodeIndices.clear();
        clipUses.clear();
        return geometry;
    }

    /*
     * hidden: a node above has display: none (kept only when it holds an id); innermost: the nearest node of the table
     * above, -1 when none; layer: the innermost layer of opacity open above, -1 when none
     */
    private void visit(SVGNode node, int depth, Matrix3x2fc parentTransform, float parentOpacity, boolean hidden,
                       int innermost, int layer) {
        boolean reached = reached(node);
        if (!node.displayed() && !reached)
            return;
        hidden |= !node.displayed();
        PendingNode pending = null;
        int firstPart = partCount;
        if (reached) {
            pending = new PendingNode(node, innermost, elementCount, parentTransform, !rootClips.isEmpty());
            innermost = pendingNodes.size();
            pendingNodes.add(pending);
            nodeIndices.put(node, innermost);
        }
        ensureDepth(depth);
        Matrix3x2f transform = parentTransform.mul(node.transform(), transforms[depth]);
        // An animated opacity is not multiplied in: the composition applies it (SVGElementStates)
        float nodeOpacity = FileOpacity(node);
        float opacity = parentOpacity * nodeOpacity;
        int clipsBefore = rootClips.size();
        PendingClipUse clipUse = null;
        if (node.style().clipPath() != null) {
            addRootClip(node.style().clipPath(), node, transform);
            clipUse = new PendingClipUse(node, elementCount, innermost, transform);
            clipUses.add(clipUse);
        }

        if (node instanceof SVGGroup) {
            // A group of opacity under 1 is a layer: drawn apart into a texture, its opacity laid on the whole
            int groupLayer = nodeOpacity < 1f ? openLayer(nodeOpacity, layer) : layer;
            for (SVGNode child : ((SVGGroup) node).children())
                visit(child, depth + 1, transform, opacity, hidden, innermost, groupLayer);
            if (groupLayer != layer)
                closeLayer(groupLayer);
        } else if (node instanceof SVGShape) {
            addShape((SVGShape) node, transform, opacity, hidden, innermost, layer);
        }
        while (rootClips.size() > clipsBefore)
            rootClips.remove(rootClips.size() - 1);
        if (clipUse != null)
            clipUse.endElement = elementCount;
        if (pending != null)
            endNode(pending, firstPart);
    }

    // The range of a node of the table, and the box of its elements in the space of its parent
    private void endNode(PendingNode pending, int firstPart) {
        pending.endElement = elementCount;
        float[] nodeBox = pending.box;
        for (int part = firstPart; part < partCount; ++part) {
            int at = part * SVGGeometry.PART_STRIDE;
            shapeMatrix.set(pending.rootToParent).mul(elements[parts[at + SVGGeometry.PART_ELEMENT]].transform());
            int first = parts[at + SVGGeometry.PART_FIRST_VERTEX];
            for (int i = first; i < first + parts[at + SVGGeometry.PART_VERTEX_COUNT]; ++i) {
                float x = bases[i * 2], y = bases[i * 2 + 1];
                float px = shapeMatrix.m00() * x + shapeMatrix.m10() * y + shapeMatrix.m20();
                float py = shapeMatrix.m01() * x + shapeMatrix.m11() * y + shapeMatrix.m21();
                nodeBox[0] = Math.min(nodeBox[0], px);
                nodeBox[1] = Math.min(nodeBox[1], py);
                nodeBox[2] = Math.max(nodeBox[2], px);
                nodeBox[3] = Math.max(nodeBox[3], py);
            }
        }
    }

    /*
     * The clip paths of the document after the drawn nodes: each one, then its shapes that hold an id (its children);
     * their box in the space of their parent (the default pivot of a handle). Returns the node of each clip path.
     */
    private IdentityHashMap<SVGClipPath, Integer> addClipNodes() {
        IdentityHashMap<SVGClipPath, Integer> clipNodes = new IdentityHashMap<>();
        for (SVGClipPath clipPath : document.clipPaths()) {
            int clipNode = pendingNodes.size();
            PendingNode pending = new PendingNode(null, -1, elementCount, IDENTITY, false);
            pending.clipPath = clipPath;
            pending.endElement = elementCount;
            pendingNodes.add(pending);
            clipNodes.put(clipPath, clipNode);
            for (SVGShape shape : clipPath.shapes()) {
                shapeMatrix.set(clipPath.transform()).mul(shape.transform());
                WidenBox(pending.box, shape.path(), shapeMatrix);
            }
            for (SVGShape shape : clipPath.shapes()) {
                if (shape.id() == null)
                    continue;
                PendingNode shapeNode = new PendingNode(shape, clipNode, elementCount, IDENTITY, false);
                shapeNode.clipPath = clipPath;
                shapeNode.endElement = elementCount;
                WidenBox(shapeNode.box, shape.path(), shape.transform());
                pendingNodes.add(shapeNode);
            }
        }
        return clipNodes;
    }

    // Widens the box by the corners of the box of the control points of the path moved by the matrix
    private static void WidenBox(float[] into, VectorPath path, Matrix3x2fc m) {
        if (path.isEmpty())
            return;
        for (int corner = 0; corner < 4; ++corner) {
            float x = (corner & 1) == 0 ? path.minX() : path.maxX();
            float y = (corner & 2) == 0 ? path.minY() : path.maxY();
            float px = m.m00() * x + m.m10() * y + m.m20(), py = m.m01() * x + m.m11() * y + m.m21();
            into[0] = Math.min(into[0], px);
            into[1] = Math.min(into[1], py);
            into[2] = Math.max(into[2], px);
            into[3] = Math.max(into[3], py);
        }
    }

    private SVGGeometry.ClipUse[] clipUseTable(IdentityHashMap<SVGClipPath, Integer> clipNodes) {
        SVGGeometry.ClipUse[] table = new SVGGeometry.ClipUse[clipUses.size()];
        for (int i = 0; i < table.length; ++i) {
            PendingClipUse use = clipUses.get(i);
            SVGClipPath clipPath = use.node.style().clipPath();
            Integer clipNode = clipNodes.get(clipPath);
            table[i] = new SVGGeometry.ClipUse(use.node, clipPath, use.firstElement, use.endElement, use.holder,
                    clipNode == null ? -1 : clipNode, use.transform);
        }
        return table;
    }

    // Opens a layer of opacity at the next element, inside the parent layer (-1 when none); returns its index
    private int openLayer(float opacity, int parent) {
        if (layerCount == layerOpacities.length) {
            layerOpacities = Arrays.copyOf(layerOpacities, layerCount * 2);
            layerRanges = Arrays.copyOf(layerRanges, layerCount * 2 * 3);
        }
        layerRanges[layerCount * 3] = elementCount;
        layerRanges[layerCount * 3 + 1] = -1;
        layerRanges[layerCount * 3 + 2] = parent;
        layerOpacities[layerCount] = Math.max(0f, opacity);
        return layerCount++;
    }

    // Closes a layer at the current element; a layer without element is removed (the last one: the layers inside it,
    // without element either, were removed before)
    private void closeLayer(int layer) {
        if (layerRanges[layer * 3] == elementCount) {
            layerCount = layer;
            return;
        }
        layerRanges[layer * 3 + 1] = elementCount;
    }

    private SVGGeometry.Layer[] layerTable() {
        SVGGeometry.Layer[] table = new SVGGeometry.Layer[layerCount];
        for (int i = 0; i < layerCount; ++i)
            table[i] = new SVGGeometry.Layer(layerRanges[i * 3], layerRanges[i * 3 + 1], layerOpacities[i],
                    layerRanges[i * 3 + 2]);
        return table;
    }

    private SVGGeometry.Node[] nodeTable() {
        SVGGeometry.Node[] table = new SVGGeometry.Node[pendingNodes.size()];
        for (int i = 0; i < table.length; ++i) {
            PendingNode pending = pendingNodes.get(i);
            table[i] = new SVGGeometry.Node(pending.node, pending.clipPath, pending.parent, pending.firstElement,
                    pending.endElement, pending.parentToRoot, pending.rootToParent, pending.invertible, pending.box,
                    pending.clippedAncestor);
        }
        return table;
    }

    private Map<String, int[]> nodesById() {
        Map<String, int[]> byId = new HashMap<>();
        for (int i = 0; i < pendingNodes.size(); ++i) {
            String id = pendingNodes.get(i).id();
            // An animated node without id: in the table for its animations only
            if (id == null)
                continue;
            int[] previous = byId.get(id);
            int[] next = previous == null ? new int[1] : Arrays.copyOf(previous, previous.length + 1);
            next[next.length - 1] = i;
            byId.put(id, next);
        }
        return byId;
    }

    /*
     * True for a node of the table: one that a handle on its id reaches (the original or a copy of the element that
     * holds the id), or one an animation of the file changes
     */
    private boolean reached(SVGNode node) {
        if (!node.animations().isEmpty())
            return true;
        String id = node.id();
        if (id == null)
            return false;
        List<SVGNode> nodes = document.findAll(id);
        if (nodes.size() <= 8) {
            for (SVGNode candidate : nodes)
                if (candidate == node)
                    return true;
            return false;
        }
        Set<SVGNode> set = reachedById.get(id);
        if (set == null) {
            set = Collections.newSetFromMap(new IdentityHashMap<>());
            set.addAll(nodes);
            reachedById.put(id, set);
        }
        return set.contains(node);
    }

    /*
     * The node that shows a shape hidden by its visibility, null when none: the highest node reached by a handle among
     * the shape and the groups it inherits visibility: hidden from (setting that node visible shows the shape). A node
     * above them does not show it: like the DOM, a visible group keeps the visibility: hidden of its content
     */
    private SVGNode visibilityNode(SVGShape shape) {
        SVGNode node = shape;
        SVGNode highest = null;
        while (node != null && !node.style().visible()) {
            if (reached(node))
                highest = node;
            node = node.parent();
        }
        return highest;
    }

    // The opacity of a node multiplied into its elements: 1 when an animation changes it (applied by the composition)
    private static float FileOpacity(SVGNode node) {
        return SVGTimeline.Animates(node, ESVGAnimatedAttribute.OPACITY) ? 1f : node.opacity();
    }

    // ---- Clips: the region of a clip path in the user units of the root, then in the space of each shape ----

    /*
     * The region of the clip path of the node, in the user units of the root (transform: from the node, its own
     * transformation included, to the root): its shapes in the space of the node, through the box of the node for
     * objectBoundingBox, then the transformation of the clip path and of each shape; a shape alone with its clip-rule,
     * several united (the outline of each one filled under its rule, the outlines under NON_ZERO). No shape, or a box
     * of no area for objectBoundingBox: an empty region, which cuts everything.
     */
    private void addRootClip(SVGClipPath clipPath, SVGNode node, Matrix3x2fc transform) {
        int index = rootClips.size();
        if (rootClipLines.length <= index) {
            int old = rootClipLines.length;
            rootClipLines = Arrays.copyOf(rootClipLines, index + 4);
            rootClipRegions = Arrays.copyOf(rootClipRegions, index + 4);
            GrowRegions(rootClipLines, rootClipRegions, old);
        }
        Polylines region = rootClipLines[index];
        region.clear();
        EFillRule rule = EFillRule.NON_ZERO;
        clipMatrix.set(transform);
        boolean drawn = true;
        if (clipPath.units() == ESVGUnits.OBJECT_BOUNDING_BOX) {
            clipBox[0] = clipBox[1] = Float.POSITIVE_INFINITY;
            clipBox[2] = clipBox[3] = Float.NEGATIVE_INFINITY;
            nodeBounds(node, IDENTITY, 0);
            drawn = clipBox[2] > clipBox[0] && clipBox[3] > clipBox[1];
            if (drawn)
                clipMatrix.translate(clipBox[0], clipBox[1]).scale(clipBox[2] - clipBox[0], clipBox[3] - clipBox[1]);
        }
        if (drawn) {
            mulLocal(clipMatrix, regionClipNode);
            clipMatrix.mul(clipPath.transform());
            List<SVGShape> shapes = clipPath.shapes();
            if (shapes.size() == 1) {
                appendInRoot(shapes.get(0), region);
                rule = shapes.get(0).style().clipRule();
            } else {
                for (SVGShape shape : shapes) {
                    clipShapeLines.clear();
                    appendInRoot(shape, clipShapeLines);
                    tessellator.fill(clipShapeLines, shape.style().clipRule(), PathDetail.tolerance(level), name,
                            clipFill);
                    region.addAll(clipFill.outline());
                }
            }
        }
        rootClips.add(rootClipRegions[index][rule.ordinal()]);
    }

    // Fills the pools from first on: new polylines, and their region under each rule
    private static void GrowRegions(Polylines[] lines, PathRegion[][] regions, int first) {
        EFillRule[] rules = EFillRule.values();
        for (int i = first; i < lines.length; ++i) {
            lines[i] = new Polylines();
            regions[i] = new PathRegion[rules.length];
            for (EFillRule rule : rules)
                regions[i][rule.ordinal()] = new PathRegion(lines[i], rule);
        }
    }

    // Adds the path of a shape of a clip path, flattened at the level, moved into the root by clipMatrix and its own
    // transformation
    private void appendInRoot(SVGShape shape, Polylines into) {
        shapeMatrix.set(clipMatrix);
        if (instanceOverrides != null)
            mulLocal(shapeMatrix, clipShapeNode(regionClipNode, shape));
        shapeMatrix.mul(shape.transform());
        measureScales(shapeMatrix);
        if (!(largestScale > 0f) || !Float.isFinite(largestScale))
            return;
        // Cropped in a level only: the handles of an instance move the clip and its shapes
        PathCrop crop = instanceOverrides == null ? cropIn(shapeMatrix, 0f, 0f) : null;
        Polylines flat = flattener.flatten(shape.path(), PathDetail.tolerance(level) / largestScale, crop);
        AppendMoved(flat, shapeMatrix, into);
    }

    // Adds the polylines moved by the matrix, every subpath as it is
    private static void AppendMoved(Polylines from, Matrix3x2fc m, Polylines into) {
        for (int s = 0; s < from.subpathCount(); ++s) {
            int first = from.start(s);
            if (from.isDot(s)) {
                float x = from.x(first), y = from.y(first), dx = from.directionX(s), dy = from.directionY(s);
                float movedX = m.m00() * dx + m.m10() * dy, movedY = m.m01() * dx + m.m11() * dy;
                // Flattened along its direction: nothing to draw
                if (movedX != 0f || movedY != 0f)
                    into.addDot(m.m00() * x + m.m10() * y + m.m20(), m.m01() * x + m.m11() * y + m.m21(), movedX,
                            movedY, from.distance(first));
                continue;
            }
            into.beginSubpath();
            for (int i = first; i < first + from.pointCount(s); ++i) {
                float x = from.x(i), y = from.y(i);
                into.addPoint(m.m00() * x + m.m10() * y + m.m20(), m.m01() * x + m.m11() * y + m.m21(),
                        from.isSmooth(i));
            }
            into.endSubpath(from.isClosed(s));
        }
    }

    // Widens clipBox by the box of the node in the space of m: the curves of its path for a shape, its drawn
    // descendants for a group (depth: the one of the node in this walk, for the matrices of its children)
    private void nodeBounds(SVGNode node, Matrix3x2fc m, int depth) {
        if (node instanceof SVGShape) {
            VectorPath path = ((SVGShape) node).path();
            if (path.isEmpty())
                return;
            PathBounds.Of(path, m, shapeBox);
            clipBox[0] = Math.min(clipBox[0], shapeBox[0]);
            clipBox[1] = Math.min(clipBox[1], shapeBox[1]);
            clipBox[2] = Math.max(clipBox[2], shapeBox[2]);
            clipBox[3] = Math.max(clipBox[3], shapeBox[3]);
        } else if (node instanceof SVGGroup) {
            if (depth >= boundsMatrices.length) {
                int old = boundsMatrices.length;
                boundsMatrices = Arrays.copyOf(boundsMatrices, Math.max(depth + 1, old * 2));
                for (int i = old; i < boundsMatrices.length; ++i)
                    boundsMatrices[i] = new Matrix3x2f();
            }
            Matrix3x2f childMatrix = boundsMatrices[depth];
            for (SVGNode child : ((SVGGroup) node).children()) {
                if (child.displayed())
                    nodeBounds(child, childMatrix.set(m).mul(child.transform()), depth + 1);
            }
        }
    }

    // The clips of the nodes visited, moved into the space of the shape (transform: from the shape to the root)
    private void clipsOfShape(Matrix3x2fc transform) {
        shapeClips.clear();
        if (rootClips.isEmpty())
            return;
        if (shapeClipLines.length < rootClips.size()) {
            int old = shapeClipLines.length;
            shapeClipLines = Arrays.copyOf(shapeClipLines, rootClips.size() + 4);
            shapeClipRegions = Arrays.copyOf(shapeClipRegions, rootClips.size() + 4);
            GrowRegions(shapeClipLines, shapeClipRegions, old);
        }
        transform.invert(inverse);
        for (int i = 0; i < rootClips.size(); ++i) {
            Polylines lines = shapeClipLines[i];
            lines.clear();
            AppendMoved(rootClips.get(i).polylines(), inverse, lines);
            shapeClips.add(shapeClipRegions[i][rootClips.get(i).rule().ordinal()]);
        }
    }

    /*
     * hidden: under a node with display: none; a shape hidden by its visibility is built only when a node shows it;
     * innermost: the nearest node of the table, this one included; layer: the innermost layer open around it
     */
    private void addShape(SVGShape shape, Matrix3x2fc transform, float opacity, boolean hidden, int innermost,
                          int layer) {
        SVGStyle style = shape.style();
        // A shape whose path or stroke width an animation makes is built even when the file draws nothing of it: its
        // element is there for the instance geometry
        boolean animatedPath = SVGTimeline.AnimatesGeometry(shape);
        boolean animatedWidth = SVGTimeline.AnimatedSource(shape, ESVGAnimatedAttribute.STROKE_WIDTH) != null;
        if (shape.path().isEmpty() && !animatedPath)
            return;
        SVGNode visibilityNode = style.visible() ? null : visibilityNode(shape);
        if (!style.visible() && visibilityNode == null)
            return;

        resolvePaint(style.fill(), style);
        ESVGPaintType fillType = paintType;
        int fillColor = paintColor;
        SVGGradient fillGradient = paintGradient;
        boolean stroked = style.strokeWidth() > 0f || animatedWidth;
        resolvePaint(stroked ? style.stroke() : SVGPaint.NONE, style);
        ESVGPaintType strokeType = paintType;
        int strokeColor = paintColor;
        SVGGradient strokeGradient = paintGradient;
        // A paint none that an animation may color: built transparent, the composition colors it
        if (fillType == ESVGPaintType.NONE && SVGTimeline.AnimatedSource(shape, ESVGAnimatedAttribute.FILL) != null) {
            fillType = ESVGPaintType.COLOR;
            fillColor = 0;
        }
        if (strokeType == ESVGPaintType.NONE && stroked
                && SVGTimeline.AnimatedSource(shape, ESVGAnimatedAttribute.STROKE) != null) {
            strokeType = ESVGPaintType.COLOR;
            strokeColor = 0;
        }
        if (fillType == ESVGPaintType.NONE && strokeType == ESVGPaintType.NONE)
            return;

        measureScales(transform);
        if (!(largestScale > 0f) || !Float.isFinite(largestScale) || !(smallestScale > 0f))
            return;

        float tolerance = PathDetail.tolerance(level) / largestScale;
        flattener.flatten(shape.path(), tolerance, cropOf(transform, style,
                strokeType == ESVGPaintType.NONE ? 0f : style.strokeWidth()), lines);
        if (lines.subpathCount() == 0 && !animatedPath)
            return;
        clipsOfShape(transform);

        // A gradient is placed on the box of the fill, for the stroke too; ignored on a box of no size in its units
        int fillGradientIndex = -1, strokeGradientIndex = -1;
        if (fillType == ESVGPaintType.GRADIENT || strokeType == ESVGPaintType.GRADIENT)
            measureFillBox(shape);
        if (fillType == ESVGPaintType.GRADIENT) {
            fillGradientIndex = addGradient(fillGradient);
            if (fillGradientIndex < 0)
                fillType = ESVGPaintType.NONE;
        }
        if (strokeType == ESVGPaintType.GRADIENT) {
            strokeGradientIndex = addGradient(strokeGradient);
            if (strokeGradientIndex < 0)
                strokeType = ESVGPaintType.NONE;
        }
        if (fillType == ESVGPaintType.NONE && strokeType == ESVGPaintType.NONE)
            return;

        // A shape of opacity under 1 with both paints is a layer (its stroke over its fill seen through); otherwise
        // its opacity stays multiplied into its paints, in a layer too
        float shapeOpacity = FileOpacity(shape);
        boolean shapeLayer = shapeOpacity < 1f && fillType != ESVGPaintType.NONE
                && strokeType != ESVGPaintType.NONE;
        int element = elementCount;
        int elementLayer = shapeLayer ? openLayer(shapeOpacity, layer) : layer;
        float inLayer = shapeLayer ? 1f : shapeOpacity;
        // An animated fill-opacity or stroke-opacity (of the shape or inherited) is applied by the composition
        float fillOpacity = SVGTimeline.AnimatedSource(shape, ESVGAnimatedAttribute.FILL_OPACITY) != null ? 1f
                : style.fillOpacity();
        float strokeOpacity = SVGTimeline.AnimatedSource(shape, ESVGAnimatedAttribute.STROKE_OPACITY) != null ? 1f
                : style.strokeOpacity();
        ensureElements(element + 1);
        elements[element] = new SVGGeometry.Element(shape, new Matrix3x2f(transform), fillType, fillColor,
                fillGradientIndex, fillOpacity * opacity, strokeType, strokeColor, strokeGradientIndex,
                strokeOpacity * opacity, style.strokeWidth(), style.nonScalingStroke(),
                !hidden && style.visible(), visibilityNode == null ? -1 : nodeIndices.get(visibilityNode),
                fillOpacity * inLayer, strokeOpacity * inLayer, elementLayer);
        innermostNodes[element] = innermost;
        ++elementCount;
        if (shapeLayer)
            closeLayer(elementLayer);

        // Nothing of the file to draw (a path an animation makes): the element alone
        if (lines.subpathCount() == 0)
            return;
        if (style.strokeBeforeFill()) {
            addStroke(element, style, strokeType, tolerance, transform, lines, style.strokeDashOffset(),
                    style.strokeWidth(), dashes(style));
            addFill(element, style, fillType, tolerance, transform);
        } else {
            addFill(element, style, fillType, tolerance, transform);
            addStroke(element, style, strokeType, tolerance, transform, lines, style.strokeDashOffset(),
                    style.strokeWidth(), dashes(style));
        }
    }

    private void addFill(int element, SVGStyle style, ESVGPaintType type, float tolerance, Matrix3x2fc transform) {
        if (type == ESVGPaintType.NONE)
            return;
        tessellator.fillClipped(lines, style.fillRule(), shapeClips, tolerance, name, fill);
        addFilled(element, SVGGeometry.KIND_FILL, SVGGeometry.KIND_FRINGE, transform);
    }

    // The triangles of the fill fully covered, then its fringe along the edges of the filled area (on their left)
    private void addFilled(int element, int fillKind, int fringeKind, Matrix3x2fc transform) {
        if (fill.isEmpty())
            return;
        int firstVertex = vertexCount;
        int firstIndex = indexCount;
        ensureVertices(fill.vertexCount());
        for (int i = 0; i < fill.vertexCount(); ++i) {
            bases[vertexCount * 2] = fill.x(i);
            bases[vertexCount * 2 + 1] = fill.y(i);
            ++vertexCount;
        }
        ensureIndices(fill.indexCount());
        for (int i = 0; i < fill.indexCount(); ++i)
            indices[indexCount++] = fill.index(i);
        addPart(element, fillKind, firstVertex, -1, firstIndex);
        extendBox(firstVertex, transform, 0f);

        stroke.clear();
        PathStrokes.FillOutline(fill, stroke);
        if (stroke.isEmpty())
            return;
        int firstExtra = addStrokeVertices();
        PathStrokes.KeepOuterSide(extrusions, coverages, firstExtra, stroke.vertexCount(), -1f);
        addPart(element, fringeKind, vertexCount - stroke.vertexCount(), firstExtra,
                indexCount - stroke.indexCount());
        extendBox(vertexCount - stroke.vertexCount(), transform, 0f);
        pixelMargin = Math.max(pixelMargin, longestReach(firstExtra, stroke.vertexCount(), 0f) * anisotropy());
    }

    // The stroke of strokeLines (the flattened path, or the part a trim keeps) at a width, its dashes (null: none)
    // from dashOffset
    private void addStroke(int element, SVGStyle style, ESVGPaintType type, float tolerance,
                           Matrix3x2fc transform, Polylines strokeLines, float dashOffset, float strokeWidth,
                           float[] dashLengths) {
        if (type == ESVGPaintType.NONE || !(strokeWidth > 0f))
            return;
        if (!style.nonScalingStroke()) {
            // Turned into a fill in the units of the shape: covered once where it overlaps itself; its outline half a
            // pixel of the level in, its fringe drawing the rest
            float pixel = StrokeOutline.LevelPixel(level) / largestScale;
            strokes.fillStroke(strokeLines, dashLengths, dashOffset, style.strokeLineJoin(),
                    style.strokeLineCap(), style.strokeLineCap(), style.strokeMiterLimit(),
                    StrokeOutline.DrawnHalfWidth(0.5f * strokeWidth, pixel), shapeClips, tolerance, name,
                    tessellator, fill);
            addFilled(element, SVGGeometry.KIND_STROKE_FILL, SVGGeometry.KIND_STROKE_FRINGE, transform);
            return;
        }
        if (!shapeClips.isEmpty()) {
            // In virtual pixels and clipped: turned into a fill at the width in pixels of the level, its outline made
            // in the root (the same width in every direction), then moved back into the space of the shape; its dashes
            // in the units of the shape
            float pixel = StrokeOutline.LevelPixel(level);
            EStrokeCap cap = style.strokeLineCap();
            rootLines.clear();
            AppendMoved(strokes.dashed(strokeLines, dashLengths, dashOffset, name), transform, rootLines);
            Polylines outline = strokes.outlineStroke(rootLines, null, 0f, style.strokeLineJoin(), cap, cap,
                    style.strokeMiterLimit(), StrokeOutline.DrawnHalfWidth(0.5f * strokeWidth * pixelScale * pixel,
                            pixel), 0f, name);
            strokeArea.clear();
            AppendMoved(outline, inverse, strokeArea);
            tessellator.fillClipped(strokeArea, EFillRule.NON_ZERO, shapeClips, tolerance, name, fill);
            addFilled(element, SVGGeometry.KIND_STROKE_FILL, SVGGeometry.KIND_STROKE_FRINGE, transform);
            return;
        }
        // In virtual pixels: extruded by the shader, exact at any zoom
        stroke.clear();
        strokes.stroke(strokeLines, dashLengths, dashOffset, style.strokeLineJoin(),
                style.strokeLineCap(), style.strokeLineCap(), style.strokeMiterLimit(), name, stroke);
        if (stroke.isEmpty())
            return;

        int firstVertex = vertexCount;
        int firstIndex = indexCount;
        int firstExtra = addStrokeVertices();
        addPart(element, SVGGeometry.KIND_STROKE, firstVertex, firstExtra, firstIndex);
        extendBox(firstVertex, transform, 0f);
        pixelMargin = Math.max(pixelMargin, longestReach(firstExtra, stroke.vertexCount(),
                0.5f * strokeWidth * pixelScale) * anisotropy());
    }

    // ---- Instance geometry ----

    /*
     * The instance geometry of a renderer on a level (its overrides composed on this geometry): each instance element
     * rebuilt from its shape with its overrides, in the order of the document, into out (cleared first), with the runs
     * of consecutive elements it replaces. elementMatrices: the composed transformation of each element (6 floats,
     * SVGElementStates), for the box. Main thread; allocates only when its arrays and those of out grow.
     */
    public void buildInstance(SVGGeometry geometry, SVGInstanceOverrides overrides, float[] elementMatrices,
                              String name, SVGInstanceGeometry out) {
        if (overrides.elementCount() != geometry.elementCount())
            throw new IllegalArgumentException("Overrides of " + overrides.elementCount() + " elements for a geometry"
                    + " of " + geometry.elementCount());
        level = geometry.level();
        pixelScale = geometry.pixelScale();
        this.name = name;
        document = geometry.document();
        rootCrop = geometry.crop();
        vertexCount = extraCount = indexCount = partCount = 0;
        box[0] = box[1] = Float.POSITIVE_INFINITY;
        box[2] = box[3] = Float.NEGATIVE_INFINITY;
        pixelMargin = 0f;
        instanceGeometry = geometry;
        instanceOverrides = overrides;
        ++instanceBuild;
        ensureSequences(geometry.nodeCount());
        out.clear();
        // A fill dropped is told to the renderer (once, not at each frame of an animation): not warned here
        int refusals = tessellator.refusalCount();
        tessellator.setWarnRefusals(false);
        try {
            addInstanceElements(geometry, overrides, elementMatrices, out);
        } finally {
            tessellator.setWarnRefusals(true);
        }
        if (tessellator.refusalCount() != refusals)
            out.failFilling(tessellator.lastRefusal());

        boxTransform = null;
        rootCrop = null;
        instanceGeometry = null;
        instanceOverrides = null;
        regionClipNode = -1;
        rootClips.clear();
        shapeClips.clear();
        this.name = null;
        document = null;
    }

    // The instance elements in the order of the document, the runs they replace, written into out
    private void addInstanceElements(SVGGeometry geometry, SVGInstanceOverrides overrides, float[] elementMatrices,
                                     SVGInstanceGeometry out) {
        float[] lengths = out.rootLengths(geometry);
        float[] widths = out.strokeWidths(geometry.elementCount());

        int runStart = -1, runFirstIndex = 0;
        for (int e = 0; e < geometry.elementCount(); ++e) {
            if (overrides.isInstance(e)) {
                if (runStart < 0) {
                    runStart = e;
                    runFirstIndex = indexCount;
                }
                int m = e * 6;
                composed.set(elementMatrices[m], elementMatrices[m + 1], elementMatrices[m + 2],
                        elementMatrices[m + 3], elementMatrices[m + 4], elementMatrices[m + 5]);
                boxTransform = composed;
                widths[e] = overrides.strokeWidth(e);
                addInstanceElement(geometry, overrides, e, lengths);
            } else if (runStart >= 0) {
                out.addRun(runStart, e, geometry.elementIndexStart(runStart), geometry.elementIndexStart(e),
                        runFirstIndex, indexCount);
                runStart = -1;
            }
        }
        if (runStart >= 0) {
            int end = geometry.elementCount();
            out.addRun(runStart, end, geometry.elementIndexStart(runStart), geometry.elementIndexStart(end),
                    runFirstIndex, indexCount);
        }
        out.write(bases, extrusions, coverages, indices, parts, partCount, geometry.elements(), widths,
                vertexCount, indexCount);
        System.arraycopy(box, 0, out.box, 0, 4);
        out.pixelMargin = pixelMargin;
    }

    /*
     * An element of the level rebuilt with its trim, its dash offset and its clips as the handles move them, and with
     * what the animations of the file give it: its path (morphed, or made again from the lengths of its basic shape),
     * the width and the dashes of its stroke
     */
    private void addInstanceElement(SVGGeometry geometry, SVGInstanceOverrides overrides, int e, float[] lengths) {
        SVGGeometry.Element element = geometry.element(e);
        SVGStyle style = element.shape().style();
        Matrix3x2fc transform = element.transform();
        measureScales(transform);
        if (!(largestScale > 0f) || !Float.isFinite(largestScale) || !(smallestScale > 0f))
            return;
        float tolerance = PathDetail.tolerance(level) / largestScale;
        // On a cropped geometry: the region brought into the units of the element by its composed transformation
        // (the handles move what is seen of it), widened by its stroke
        float width = Float.isNaN(overrides.strokeWidth(e)) ? style.strokeWidth() : overrides.strokeWidth(e);
        PathCrop crop = cropOf(boxTransform, style, element.strokeType() == ESVGPaintType.NONE ? 0f : width);
        byte[] pathCommands = overrides.pathCommands(e);
        if (pathCommands != null) {
            flattener.flatten(pathCommands, pathCommands.length, overrides.pathCoordinates(e), tolerance, crop,
                    lines);
        } else if (overrides.shapeKind(e) != null) {
            animatedPath.clear();
            SVGBasicShape.AppendPath(overrides.shapeKind(e), overrides.shapeValues(e), overrides.shapeValueStart(e),
                    animatedPath);
            flattener.flatten(animatedPath, tolerance, crop, lines);
        } else {
            flattener.flatten(element.shape().path(), tolerance, crop, lines);
        }
        if (lines.subpathCount() == 0)
            return;
        instanceClips(geometry, overrides, e, transform);

        Polylines strokeLines = lines;
        int trimNode = overrides.trimNode(e);
        if (trimNode >= 0 && element.strokeType() != ESVGPaintType.NONE) {
            float partStart = 0f, partEnd = 1f;
            if (!overrides.trimEach(e)) {
                measureSequence(geometry, overrides, trimNode, lengths);
                float total = sequenceTotal[trimNode], own = rootLength(geometry, e, lengths);
                partStart = total > 0f ? Math.min(sequenceBefore[trimNode] / total, 1f) : 0f;
                partEnd = total > 0f ? Math.min((sequenceBefore[trimNode] + own) / total, 1f) : 0f;
                sequenceBefore[trimNode] += own;
            }
            trim.trim(lines, overrides.trimStart(e), overrides.trimEnd(e), overrides.trimOffset(e), partStart,
                    Math.max(partEnd, partStart), trimmed);
            strokeLines = trimmed;
        }
        float dashOffset = overrides.dashOffsetSet(e) ? overrides.dashOffset(e) : style.strokeDashOffset();
        float strokeWidth = Float.isNaN(overrides.strokeWidth(e)) ? style.strokeWidth() : overrides.strokeWidth(e);
        float[] dashLengths = overrides.dashCount(e) < 0 ? dashes(style)
                : dashes(overrides.dashes(e), overrides.dashCount(e));
        boolean disc = strokeLines == lines && coveredByItsStroke(overrides, e, style, strokeWidth);
        if (style.strokeBeforeFill()) {
            if (disc)
                addStrokeDisc(overrides, e, element.strokeType(), tolerance, transform, strokeWidth);
            else
                addStroke(e, style, element.strokeType(), tolerance, transform, strokeLines, dashOffset,
                        strokeWidth, dashLengths);
            addFill(e, style, element.fillType(), tolerance, transform);
        } else {
            addFill(e, style, element.fillType(), tolerance, transform);
            if (disc)
                addStrokeDisc(overrides, e, element.strokeType(), tolerance, transform, strokeWidth);
            else
                addStroke(e, style, element.strokeType(), tolerance, transform, strokeLines, dashOffset,
                        strokeWidth, dashLengths);
        }
    }

    // The radius (x: 0, y: 1) an animation gives to the circle or the ellipse of an element, NaN for another shape
    private static float animatedRadius(SVGInstanceOverrides overrides, int e, int axis) {
        ESVGBasicShape kind = overrides.shapeKind(e);
        float[] values = overrides.shapeValues(e);
        int at = overrides.shapeValueStart(e);
        if (kind == ESVGBasicShape.CIRCLE)
            return values[at + ESVGAnimatedAttribute.R.geometryIndex()];
        if (kind != ESVGBasicShape.ELLIPSE)
            return Float.NaN;
        float rx = values[at + ESVGAnimatedAttribute.RX.geometryIndex()];
        float ry = values[at + ESVGAnimatedAttribute.RY.geometryIndex()];
        float radius = axis == 0 ? rx : ry;
        return Float.isNaN(radius) ? (axis == 0 ? ry : rx) : radius;
    }

    /*
     * True when the stroke in user units of an animated circle or ellipse is at least as wide as the shape (half its
     * width reaches its center: a ring that grows from nothing): its stroke is a full disc, made as one, not as an
     * outline whose joins all overlap (which costs a lot, up to the bound of the crossings)
     */
    private static boolean coveredByItsStroke(SVGInstanceOverrides overrides, int e, SVGStyle style,
                                              float strokeWidth) {
        if (overrides.shapeKind(e) == null || style.nonScalingStroke() || !(strokeWidth > 0f))
            return false;
        float rx = animatedRadius(overrides, e, 0), ry = animatedRadius(overrides, e, 1);
        return rx > 0f && ry > 0f && 0.5f * strokeWidth >= Math.max(rx, ry);
    }

    // The stroke of such a shape: the disc of its radius plus half the width of the stroke (drawn like any stroke
    // turned into a fill: half a pixel of the level in, its fringe drawing the rest); its dashes, tiny, left out
    private void addStrokeDisc(SVGInstanceOverrides overrides, int e, ESVGPaintType type, float tolerance,
                               Matrix3x2fc transform, float strokeWidth) {
        if (type == ESVGPaintType.NONE)
            return;
        float pixel = StrokeOutline.LevelPixel(level) / largestScale;
        float half = StrokeOutline.DrawnHalfWidth(0.5f * strokeWidth, pixel);
        float[] values = overrides.shapeValues(e);
        int at = overrides.shapeValueStart(e);
        Arrays.fill(discValues, Float.NaN);
        discValues[ESVGAnimatedAttribute.CX.geometryIndex()] = values[at + ESVGAnimatedAttribute.CX.geometryIndex()];
        discValues[ESVGAnimatedAttribute.CY.geometryIndex()] = values[at + ESVGAnimatedAttribute.CY.geometryIndex()];
        discValues[ESVGAnimatedAttribute.RX.geometryIndex()] = animatedRadius(overrides, e, 0) + half;
        discValues[ESVGAnimatedAttribute.RY.geometryIndex()] = animatedRadius(overrides, e, 1) + half;
        animatedPath.clear();
        SVGBasicShape.AppendPath(ESVGBasicShape.ELLIPSE, discValues, 0, animatedPath);
        flattener.flatten(animatedPath, tolerance,
                cropOf(boxTransform, instanceGeometry.element(e).shape().style(), 0f), strokeArea);
        tessellator.fillClipped(strokeArea, EFillRule.NON_ZERO, shapeClips, tolerance, name, fill);
        addFilled(e, SVGGeometry.KIND_STROKE_FILL, SVGGeometry.KIND_STROKE_FRINGE, transform);
    }

    // The total length of the trim in sequence of a node, once per build: its drawn strokes end to end
    private void measureSequence(SVGGeometry geometry, SVGInstanceOverrides overrides, int node, float[] lengths) {
        if (sequenceBuilds[node] == instanceBuild)
            return;
        sequenceBuilds[node] = instanceBuild;
        double total = 0;
        SVGGeometry.Node trimmedNode = geometry.node(node);
        for (int f = trimmedNode.firstElement(); f < trimmedNode.endElement(); ++f) {
            if (overrides.trimNode(f) == node && !overrides.trimEach(f))
                total += rootLength(geometry, f, lengths);
        }
        sequenceBefore[node] = 0f;
        sequenceTotal[node] = (float) total;
    }

    // The length of the flattened path of an element in the user units of the root (its transformation in the file),
    // measured once per geometry
    private float rootLength(SVGGeometry geometry, int e, float[] lengths) {
        if (!Float.isNaN(lengths[e]))
            return lengths[e];
        SVGGeometry.Element element = geometry.element(e);
        Matrix3x2fc m = element.transform();
        measureScales(m);
        float length = 0f;
        if (largestScale > 0f && Float.isFinite(largestScale)) {
            flattener.flatten(element.shape().path(), PathDetail.tolerance(level) / largestScale, measured);
            double sum = 0;
            for (int s = 0; s < measured.subpathCount(); ++s) {
                int first = measured.start(s), count = measured.pointCount(s);
                int segments = measured.isClosed(s) ? count : count - 1;
                for (int i = 0; i < segments; ++i) {
                    int a = first + i, b = first + (i + 1) % count;
                    double dx = measured.x(b) - measured.x(a), dy = measured.y(b) - measured.y(a);
                    sum += Math.hypot(m.m00() * dx + m.m10() * dy, m.m01() * dx + m.m11() * dy);
                }
            }
            length = (float) sum;
        }
        lengths[e] = length;
        return length;
    }

    /*
     * The clips of the element, the handles applied: the region of each clipped node around it built in the root with
     * the handles of its clip path and shapes, moved into the space of the shape by (R · E)^-1, R the handles between
     * the node the clip follows and the element
     */
    private void instanceClips(SVGGeometry geometry, SVGInstanceOverrides overrides, int e, Matrix3x2fc transform) {
        rootClips.clear();
        shapeClips.clear();
        transform.invert(inverse);
        int innermost = geometry.innermostNode(e);
        for (int u = 0; u < geometry.clipUseCount(); ++u) {
            SVGGeometry.ClipUse use = geometry.clipUse(u);
            if (e < use.firstElement() || e >= use.endElement())
                continue;
            regionClipNode = use.clipNode();
            addRootClip(use.clipPath(), use.node(), use.transform());
            regionClipNode = -1;
            int index = rootClips.size() - 1;
            if (shapeClipLines.length <= index) {
                int old = shapeClipLines.length;
                shapeClipLines = Arrays.copyOf(shapeClipLines, index + 4);
                shapeClipRegions = Arrays.copyOf(shapeClipRegions, index + 4);
                GrowRegions(shapeClipLines, shapeClipRegions, old);
            }
            Polylines moved = shapeClipLines[index];
            moved.clear();
            if (overrides.nodeCount() > 0) {
                overrides.relative(geometry, use.holder(), innermost, relativeValues, 0);
                regionMatrix.set(relativeValues[0], relativeValues[1], relativeValues[2], relativeValues[3],
                        relativeValues[4], relativeValues[5]).mul(transform);
            } else {
                regionMatrix.set(transform);
            }
            float determinant = regionMatrix.determinant();
            // A region that the handles flatten cuts everything (empty)
            if (determinant != 0f && Float.isFinite(determinant))
                AppendMoved(rootClips.get(index).polylines(), regionMatrix.invert(), moved);
            shapeClips.add(shapeClipRegions[index][rootClips.get(index).rule().ordinal()]);
        }
    }

    // m · the handle of a clip path or of a shape of one (nothing for -1 or without instance)
    private void mulLocal(Matrix3x2f m, int node) {
        if (instanceOverrides == null || node < 0 || node >= instanceOverrides.nodeCount())
            return;
        float[] locals = instanceOverrides.nodeLocals();
        int at = node * 6;
        m.mul(localMatrix.set(locals[at], locals[at + 1], locals[at + 2], locals[at + 3], locals[at + 4],
                locals[at + 5]));
    }

    // The node of the table of a shape of a clip path, -1 when it holds no id
    private int clipShapeNode(int clipNode, SVGShape shape) {
        if (clipNode < 0)
            return -1;
        for (int n = clipNode + 1; n < instanceGeometry.nodeCount() && instanceGeometry.node(n).parent() == clipNode;
             ++n) {
            if (instanceGeometry.node(n).node() == shape)
                return n;
        }
        return -1;
    }

    private void ensureSequences(int nodeCount) {
        if (sequenceBuilds.length >= nodeCount)
            return;
        int capacity = Math.max(nodeCount, sequenceBuilds.length * 2);
        sequenceBuilds = new int[capacity];
        sequenceBefore = new float[capacity];
        sequenceTotal = new float[capacity];
        instanceBuild = 1;
    }

    // The box of the flattened path, in the space of the shape (its fill: no stroke)
    private void measureFillBox(SVGShape shape) {
        // Cropped: the exact box of the curves, which the polylines of the whole path tend to
        if (rootCrop != null) {
            PathBounds.Of(shape.path(), fillBox);
            return;
        }
        fillBox[0] = fillBox[1] = Float.POSITIVE_INFINITY;
        fillBox[2] = fillBox[3] = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < lines.pointCount(); ++i) {
            fillBox[0] = Math.min(fillBox[0], lines.x(i));
            fillBox[1] = Math.min(fillBox[1], lines.y(i));
            fillBox[2] = Math.max(fillBox[2], lines.x(i));
            fillBox[3] = Math.max(fillBox[3], lines.y(i));
        }
    }

    // Adds the ramp and the parameters of a gradient painted on the fill box; its index, -1 when the paint is ignored
    private int addGradient(SVGGradient gradient) {
        if ((gradientCount + 1) * SVGGradientMath.RAMP_BYTES > ramps.length) {
            ramps = Arrays.copyOf(ramps, ramps.length * 2);
            gradientParams = Arrays.copyOf(gradientParams, gradientParams.length * 2);
            gradientSources = Arrays.copyOf(gradientSources, gradientSources.length * 2);
            gradientBoxes = Arrays.copyOf(gradientBoxes, gradientBoxes.length * 2);
        }
        if (!SVGGradientMath.Params(gradient, fillBox[0], fillBox[1], fillBox[2], fillBox[3], gradientParams,
                gradientCount * SVGGradientMath.PARAM_FLOATS))
            return -1;
        SVGGradientMath.Ramp(gradient, ramps, gradientCount * SVGGradientMath.RAMP_BYTES);
        gradientSources[gradientCount] = gradient;
        System.arraycopy(fillBox, 0, gradientBoxes, gradientCount * 4, 4);
        return gradientCount++;
    }

    // Copies the vertices and the indices of the stroke builder; returns its first extra vertex
    private int addStrokeVertices() {
        int count = stroke.vertexCount();
        ensureVertices(count);
        ensureExtras(count);
        ensureIndices(stroke.indexCount());
        stroke.writeBases(bases, vertexCount * 2);
        stroke.writePackedExtrusions(extrusions, extraCount * 4);
        stroke.writePackedCoverage(coverages, extraCount * 4);
        stroke.writeIndices(indices, indexCount);
        int firstExtra = extraCount;
        vertexCount += count;
        extraCount += count;
        indexCount += stroke.indexCount();
        return firstExtra;
    }

    private void addPart(int element, int kind, int firstVertex, int firstExtra, int firstIndex) {
        if (partCount * SVGGeometry.PART_STRIDE + SVGGeometry.PART_STRIDE > parts.length)
            parts = Arrays.copyOf(parts, parts.length * 2);
        int at = partCount * SVGGeometry.PART_STRIDE;
        parts[at + SVGGeometry.PART_ELEMENT] = element;
        parts[at + SVGGeometry.PART_KIND] = kind;
        parts[at + SVGGeometry.PART_FIRST_VERTEX] = firstVertex;
        parts[at + SVGGeometry.PART_VERTEX_COUNT] = vertexCount - firstVertex;
        parts[at + SVGGeometry.PART_FIRST_EXTRA] = firstExtra;
        parts[at + SVGGeometry.PART_FIRST_INDEX] = firstIndex;
        parts[at + SVGGeometry.PART_INDEX_COUNT] = indexCount - firstIndex;
        ++partCount;
    }

    // Widens the box by the vertices from first to the last one, moved into the root, and a margin around them
    private void extendBox(int first, Matrix3x2fc shapeTransform, float margin) {
        Matrix3x2fc transform = boxTransform != null ? boxTransform : shapeTransform;
        for (int i = first; i < vertexCount; ++i) {
            float x = bases[i * 2], y = bases[i * 2 + 1];
            float rootX = transform.m00() * x + transform.m10() * y + transform.m20();
            float rootY = transform.m01() * x + transform.m11() * y + transform.m21();
            box[0] = Math.min(box[0], rootX - margin);
            box[1] = Math.min(box[1], rootY - margin);
            box[2] = Math.max(box[2], rootX + margin);
            box[3] = Math.max(box[3], rootY + margin);
        }
    }

    /*
     * The farthest a vertex goes from its base for a fringe of one pixel and a half width in pixels (strokeVertex:
     * extrusion * (half width + fringe) + fringe extrusion * fringe)
     */
    private float longestReach(int first, int count, float halfWidthPixels) {
        float longest = 0f;
        for (int i = first; i < first + count; ++i) {
            float extrusion = (float) Math.hypot(extrusions[i * 4], extrusions[i * 4 + 1]);
            float fringe = (float) Math.hypot(extrusions[i * 4 + 2], extrusions[i * 4 + 3]);
            longest = Math.max(longest, extrusion * (halfWidthPixels + 1f) + fringe);
        }
        return longest;
    }

    // How much the transformation of the shape stretches one axis more than the other (1 without)
    private float anisotropy() {
        return largestScale / smallestScale;
    }

    /*
     * The crop of the shape whose units go to the root by m: the region widened by a pixel of the level (and by the
     * width in pixels of a non-scaling stroke, times the miter limit for miter joins), brought into its units (the box
     * of its corners), then widened by half the width of a stroke in its units (times the miter limit); null for the
     * whole document or a transformation that can't be inverted (built whole)
     */
    private PathCrop cropOf(Matrix3x2fc m, SVGStyle style, float strokeWidth) {
        if (rootCrop == null)
            return null;
        float reach = 0f, pixels = 0f;
        if (strokeWidth > 0f) {
            float miter = style.strokeLineJoin() == EStrokeJoin.MITER ? Math.max(1f, style.strokeMiterLimit()) : 1f;
            if (style.nonScalingStroke())
                pixels = strokeWidth * pixelScale * miter;
            else
                reach = 0.5f * strokeWidth * miter;
        }
        return cropIn(m, pixels, reach);
    }

    // The region widened by 1 + pixels pixels of the level, brought into the units of m, widened by reach there
    private PathCrop cropIn(Matrix3x2fc m, float pixels, float reach) {
        if (rootCrop == null)
            return null;
        float determinant = m.determinant();
        if (determinant == 0f || !Float.isFinite(determinant))
            return null;
        m.invert(cropInverse);
        float widen = Math.scalb(1f + pixels, -level);
        float x0 = rootCrop.minX() - widen, y0 = rootCrop.minY() - widen;
        float x1 = rootCrop.maxX() + widen, y1 = rootCrop.maxY() + widen;
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        for (int corner = 0; corner < 4; ++corner) {
            float x = (corner & 1) == 0 ? x0 : x1, y = (corner & 2) == 0 ? y0 : y1;
            float lx = cropInverse.m00() * x + cropInverse.m10() * y + cropInverse.m20();
            float ly = cropInverse.m01() * x + cropInverse.m11() * y + cropInverse.m21();
            minX = Math.min(minX, lx);
            minY = Math.min(minY, ly);
            maxX = Math.max(maxX, lx);
            maxY = Math.max(maxY, ly);
        }
        return shapeCrop.set(minX, minY, maxX, maxY).widen(reach);
    }

    // The singular values of the linear part of the transformation
    private void measureScales(Matrix3x2fc m) {
        double a = m.m00(), b = m.m10(), c = m.m01(), d = m.m11();
        double sum = a * a + b * b + c * c + d * d;
        double determinant = a * d - b * c;
        double root = Math.sqrt(Math.max(sum * sum - 4 * determinant * determinant, 0));
        largestScale = (float) Math.sqrt(0.5 * (sum + root));
        smallestScale = (float) Math.sqrt(Math.max(0.5 * (sum - root), 0));
    }

    /*
     * The type and color to draw for a paint: NONE, COLOR, CURRENT_COLOR (with the color property as its default) or
     * GRADIENT (with its average color, drawn when the gradient table is full)
     */
    private void resolvePaint(SVGPaint paint, SVGStyle style) {
        paintGradient = null;
        switch (paint.type()) {
            case COLOR:
                paintType = ESVGPaintType.COLOR;
                paintColor = paint.rgba();
                break;
            case CURRENT_COLOR:
                paintType = ESVGPaintType.CURRENT_COLOR;
                paintColor = style.color();
                break;
            case GRADIENT:
                if (paint.gradient() != null) {
                    paintType = ESVGPaintType.GRADIENT;
                    paintColor = AverageColor(paint.gradient());
                    paintGradient = paint.gradient();
                } else {
                    resolvePaint(paint.fallback() == null ? SVGPaint.NONE : paint.fallback(), style);
                }
                break;
            case NONE:
            default:
                paintType = ESVGPaintType.NONE;
                paintColor = 0;
                break;
        }
    }

    private float[] dashes(SVGStyle style) {
        if (!style.dashed())
            return null;
        int count = style.dashCount();
        float[] lengths = dashArray(count);
        for (int i = 0; i < count; ++i)
            lengths[i] = style.dash(i);
        return lengths;
    }

    // The first count lengths of animated dashes in an array of that length, null for none
    private float[] dashes(float[] from, int count) {
        if (count == 0)
            return null;
        float[] lengths = dashArray(count);
        System.arraycopy(from, 0, lengths, 0, count);
        return lengths;
    }

    private float[] dashArray(int count) {
        if (count >= dashArrays.length)
            dashArrays = Arrays.copyOf(dashArrays, Math.max(count + 1, dashArrays.length * 2));
        float[] lengths = dashArrays[count];
        if (lengths == null)
            lengths = dashArrays[count] = new float[count];
        return lengths;
    }

    /*
     * The average color of a gradient over its offsets 0 to 1 (0xRRGGBBAA): the first and last stops extended to the
     * ends, colors premultiplied by their opacity interpolated linearly between the stops (as its ramp,
     * SVGGradientMath.Ramp)
     */
    public static int AverageColor(SVGGradient gradient) {
        int count = gradient.stopCount();
        if (count == 0)
            return 0;
        double red = 0, green = 0, blue = 0, alpha = 0;
        double plainRed = 0, plainGreen = 0, plainBlue = 0;
        for (int i = -1; i < count; ++i) {
            // The interval from stop i to stop i + 1 (-1: from 0 to the first, count - 1: from the last to 1)
            int from = Math.max(i, 0), to = Math.min(i + 1, count - 1);
            double start = i < 0 ? 0 : gradient.stopOffset(from);
            double end = i + 1 >= count ? 1 : gradient.stopOffset(to);
            double length = Math.max(end - start, 0);
            if (length == 0)
                continue;
            int c0 = gradient.stopColor(from), c1 = gradient.stopColor(to);
            double a0 = Channel(c0, 0) * gradient.stopOpacity(from), a1 = Channel(c1, 0) * gradient.stopOpacity(to);
            alpha += length * (a0 + a1) / 2;
            red += length * (Channel(c0, 24) * a0 + Channel(c1, 24) * a1) / 2;
            green += length * (Channel(c0, 16) * a0 + Channel(c1, 16) * a1) / 2;
            blue += length * (Channel(c0, 8) * a0 + Channel(c1, 8) * a1) / 2;
            plainRed += length * (Channel(c0, 24) + Channel(c1, 24)) / 2;
            plainGreen += length * (Channel(c0, 16) + Channel(c1, 16)) / 2;
            plainBlue += length * (Channel(c0, 8) + Channel(c1, 8)) / 2;
        }
        if (alpha > 0) {
            red /= alpha;
            green /= alpha;
            blue /= alpha;
        } else {
            red = plainRed;
            green = plainGreen;
            blue = plainBlue;
        }
        return Pack(red, green, blue, alpha);
    }

    private static double Channel(int rgba, int shift) {
        return ((rgba >>> shift) & 0xFF) / 255.0;
    }

    private static int Pack(double red, double green, double blue, double alpha) {
        return (Byte(red) << 24) | (Byte(green) << 16) | (Byte(blue) << 8) | Byte(alpha);
    }

    private static int Byte(double value) {
        return (int) Math.round(Math.max(0, Math.min(1, value)) * 255);
    }

    private void ensureDepth(int depth) {
        if (depth >= transforms.length)
            transforms = Arrays.copyOf(transforms, Math.max(depth + 1, transforms.length * 2));
        if (transforms[depth] == null)
            transforms[depth] = new Matrix3x2f();
    }

    private void ensureElements(int count) {
        if (count > elements.length)
            elements = Arrays.copyOf(elements, Math.max(count, elements.length * 2));
        if (count > innermostNodes.length)
            innermostNodes = Arrays.copyOf(innermostNodes, Math.max(count, innermostNodes.length * 2));
    }

    private void ensureVertices(int more) {
        if ((vertexCount + more) * 2 > bases.length)
            bases = Arrays.copyOf(bases, Math.max((vertexCount + more) * 2, bases.length * 2));
    }

    private void ensureExtras(int more) {
        if ((extraCount + more) * 4 > extrusions.length) {
            int capacity = Math.max((extraCount + more) * 4, extrusions.length * 2);
            extrusions = Arrays.copyOf(extrusions, capacity);
            coverages = Arrays.copyOf(coverages, capacity);
        }
    }

    private void ensureIndices(int more) {
        if (indexCount + more > indices.length)
            indices = Arrays.copyOf(indices, Math.max(indexCount + more, indices.length * 2));
    }
}
