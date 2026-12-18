package io.github.mightycode.mightylib.graphics.renderer._2D.svg;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometryCache;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGInstanceOverrides;
import io.github.mightycode.mightylib.resources.svg.ESVGPaintType;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;
import io.github.mightycode.mightylib.resources.svg.SVGGroup;
import io.github.mightycode.mightylib.resources.svg.SVGNode;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Matrix3x2fc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/*
 * The handles of one SVGRenderer (SVGElementState) and what they make of each element of its geometry, without GL:
 * resolved on each new geometry (the nodes of each id in its table, SVGGeometry.Node), then composed when a handle,
 * the geometry or its document changed, never at a frame where nothing did. For the nodes of the table in the order of
 * the document (an ancestor before its descendants): the composed transformation C = C(ancestor) · P · T · P^-1 (T of
 * the handle in the space of the parent of the node, P from that space to the root: exact for nested handles, P coming
 * from the pose of the file), the visibility (all the nodes of the chain shown: the handle, else display of the file),
 * the replacing colors (the innermost handle wins), the tint and opacity (multiplied). Then for each element: its
 * transformation into the root C(innermost node) · E, whether it is drawn (its chain shown and, for a shape hidden by
 * its visibility, a handle showing it or a group it inherits that visibility from), its colors and color factors.
 * Also: the largest scale the handles give to an element (finer level of detail), the box of the file once moved
 * (culling). Flat arrays grown with the geometry: nothing allocated per frame.
 * What the table of a draw can't hold goes into the overrides (SVGInstanceOverrides): the trim and the dash offset of
 * each stroke (the innermost handle that sets one wins), the composed transformations of the nodes (for a clip path or
 * a shape of one: the transformation of its handle alone, T, in the space of its parent), and which elements need
 * their own geometry: a stroke that loses a part to its trim, a dashed stroke whose dash offset is not the one of the
 * file, an element cut by a clip path that a handle moves, an element moved under a clipped node (its composition is
 * not the one of the node the clip follows); only drawn elements. A handle on a clip path that sets more than its
 * transformation: a WARNING by handle and by document.
 */
final class SVGElementStates {
    private final Map<String, SVGElementState> byId = new HashMap<>();
    private final List<SVGElementState> states = new ArrayList<>();
    // Name of the file, for the messages
    private String name = "?";

    private boolean changed = true;
    private SVGGeometry geometry;
    private SVGDocument document;
    // Increased at each composition (what the renderer draws changed)
    private int version;
    // Increased at each change of a handle (not of the geometry): the version of an image of its own
    private int handlesVersion;
    // Told at each change of a handle (the renderer in texture mode asks its image again), null when none
    private Runnable listener;

    // By node of the table: the handle reaching it (index into states), -1 when none
    private int[] stateOfNode = new int[0];
    // By handle: the nodes it reaches in the geometry, the first of them, the document it was warned about
    private int[] nodeCounts = new int[0];
    private int[] firstNodes = new int[0];
    private SVGDocument[] warnedMissing = new SVGDocument[0];
    private SVGDocument[] warnedClipSetters = new SVGDocument[0];

    // By node: composed transformation (6 floats), shown, colors, factors
    private float[] nodeMatrices = new float[0];
    private boolean[] nodeShown = new boolean[0];
    private int[] nodeFill = new int[0];
    private int[] nodeStroke = new int[0];
    private boolean[] nodeFillSet = new boolean[0];
    private boolean[] nodeStrokeSet = new boolean[0];
    private float[] nodeFactors = new float[0];
    private boolean[] nodeMoved = new boolean[0];
    // The node whose handle sets the trim, the dash offset that reaches it (itself or an ancestor), -1 when none
    private int[] nodeTrim = new int[0];
    private int[] nodeDash = new int[0];
    // By clip path: itself or one of its shapes moved by a handle
    private boolean[] clipMoved = new boolean[0];
    // By node: P · T · P^-1 (a clip path or a shape of one: T alone), 6 floats; true when its handle moves it
    private float[] nodeLocals = new float[0];
    private boolean[] nodeLocalMoved = new boolean[0];
    private final SVGInstanceOverrides overrides = new SVGInstanceOverrides();
    // The alpha factor of a node without the opacities of the groups faded by a handle (layers drawn apart)
    private float[] nodeAlphaInLayer = new float[0];

    // By element: transformation into the root (6 floats), drawn, replacing colors, factors (red, green, blue, alpha)
    private float[] matrices = new float[0];
    private boolean[] drawn = new boolean[0];
    private int[] fills = new int[0];
    private int[] strokes = new int[0];
    private boolean[] fillsSet = new boolean[0];
    private boolean[] strokesSet = new boolean[0];
    private float[] factors = new float[0];
    private float[] alphaInLayer = new float[0];
    // The groups a handle fades (alpha factor under 1): layers drawn apart into a texture, in the order of the
    // document: first and end element, opacity
    private int[] handleLayerRanges = new int[8];
    private float[] handleLayerOpacities = new float[4];
    private int handleLayerCount;

    private float largestScale = 1f;
    private final float[] box = new float[4];
    private boolean boxMoved;
    private final float[] scratch = new float[6];

    // The handle of an id, the same object at each call
    SVGElementState get(String id) {
        SVGElementState state = byId.get(id);
        if (state == null) {
            state = new SVGElementState(id, this, states.size());
            byId.put(id, state);
            states.add(state);
            changed = true;
            // Resolved at once on the geometry drawn last
            if (geometry != null)
                resolve();
        }
        return state;
    }

    void changed() {
        changed = true;
        ++handlesVersion;
        if (listener != null)
            listener.run();
    }

    int version() {
        return version;
    }

    int handlesVersion() {
        return handlesVersion;
    }

    void setListener(Runnable listener) {
        this.listener = listener;
    }

    // Every handle as the file has it: the renderer draws the file (a shared image in texture mode)
    // A handle sets a trim or a dash offset: its elements may need an instance geometry (known at the composition)
    boolean setsTrimOrDashes() {
        for (SVGElementState state : states) {
            if (state.isTrimSet() || state.isDashOffsetSet())
                return true;
        }
        return false;
    }

    boolean atFileState() {
        for (SVGElementState state : states) {
            if (!state.atFileState())
                return false;
        }
        return true;
    }

    boolean isResolved(SVGElementState state) {
        int index = state.index();
        return geometry != null && index < nodeCounts.length && nodeCounts[index] > 0;
    }

    boolean visibleInFile(SVGElementState state) {
        int index = state.index();
        if (geometry == null || index >= nodeCounts.length || nodeCounts[index] == 0)
            return true;
        return geometry.node(firstNodes[index]).visibleInFile();
    }

    /*
     * Brings the arrays to the geometry drawn now (entry: its file, for the messages; null in the tests): resolved
     * again for another geometry, composed when anything changed. True when the arrays changed.
     */
    boolean update(SVGGeometry drawnGeometry, SVGGeometryCache.Entry entry) {
        if (drawnGeometry != geometry) {
            geometry = drawnGeometry;
            if (entry != null)
                name = entry.name();
            resolve();
            changed = true;
        }
        if (!changed)
            return false;
        compose();
        changed = false;
        ++version;
        return true;
    }

    /*
     * Before the first draw (SVGRenderer.prepare): the largest scale the handles give to an element of this document,
     * composed on the geometry drawn last when it is of this document, else measured on its tree (the linear part of
     * P · T · P^-1 does not depend on the pivot nor on the geometry)
     */
    void prepare(SVGDocument document) {
        if (geometry != null && geometry.document() == document) {
            update(geometry, null);
            return;
        }
        largestScale = 1f;
        measure(document, document.root(), 1, 0, 0, 1, 1, 0, 0, 1);
    }

    // The tree walked with the linear part from the parent of the node to the root (p) and the one composed by the
    // handles above (c), as columns (a, b) and (c, d)
    private void measure(SVGDocument document, SVGNode node, double pa, double pb, double pc, double pd,
                         double ca, double cb, double cc, double cd) {
        SVGElementState state = node.id() == null ? null : byId.get(node.id());
        if (state != null && document.findAll(node.id()).contains(node) && state.transform(0f, 0f, scratch, 0)) {
            double determinant = pa * pd - pb * pc;
            if (determinant != 0) {
                // P · T · P^-1, then composed: c · (P · T · P^-1)
                double ta = pa * scratch[0] + pc * scratch[1], tb = pb * scratch[0] + pd * scratch[1];
                double tc = pa * scratch[2] + pc * scratch[3], td = pb * scratch[2] + pd * scratch[3];
                double ia = pd / determinant, ib = -pb / determinant, ic = -pc / determinant, id = pa / determinant;
                double ma = ta * ia + tc * ib, mb = tb * ia + td * ib, mc = ta * ic + tc * id, md = tb * ic + td * id;
                double na = ca * ma + cc * mb, nb = cb * ma + cd * mb, nc = ca * mc + cc * md, nd = cb * mc + cd * md;
                ca = na;
                cb = nb;
                cc = nc;
                cd = nd;
                largestScale = Math.max(largestScale, (float) LargestScale(ca, cb, cc, cd));
            }
        }
        if (!(node instanceof SVGGroup))
            return;
        Matrix3x2fc t = node.transform();
        double na = pa * t.m00() + pc * t.m01(), nb = pb * t.m00() + pd * t.m01();
        double nc = pa * t.m10() + pc * t.m11(), nd = pb * t.m10() + pd * t.m11();
        for (SVGNode child : ((SVGGroup) node).children())
            measure(document, child, na, nb, nc, nd, ca, cb, cc, cd);
    }

    private void resolve() {
        int nodeCount = geometry.nodeCount();
        if (stateOfNode.length < nodeCount)
            stateOfNode = new int[Math.max(nodeCount, stateOfNode.length * 2)];
        Arrays.fill(stateOfNode, 0, nodeCount, -1);
        int count = states.size();
        if (nodeCounts.length < count) {
            nodeCounts = Arrays.copyOf(nodeCounts, Math.max(count, nodeCounts.length * 2));
            firstNodes = Arrays.copyOf(firstNodes, nodeCounts.length);
            warnedMissing = Arrays.copyOf(warnedMissing, nodeCounts.length);
            warnedClipSetters = Arrays.copyOf(warnedClipSetters, nodeCounts.length);
        }
        document = geometry.document();
        for (int s = 0; s < count; ++s) {
            SVGElementState state = states.get(s);
            int[] nodes = geometry.nodesOf(state.id());
            nodeCounts[s] = nodes.length;
            firstNodes[s] = nodes.length > 0 ? nodes[0] : -1;
            for (int node : nodes)
                stateOfNode[node] = s;
            if (nodes.length == 0 && warnedMissing[s] != document) {
                warnedMissing[s] = document;
                // Drawn nodes of the id left out of the geometry: under display: none of a node without id
                String reason = document.findAll(state.id()).isEmpty() ? "no element with the id \"" + state.id() + "\""
                        : "the element with the id \"" + state.id() + "\" is hidden by display: none of a group"
                        + " without id, never drawn";
                Logger.Warn(Logger.CATEGORY_RESOURCES,
                        "SVG file " + name + ": " + reason + ", its handle does nothing");
            }
        }
    }

    private void compose() {
        int nodeCount = geometry.nodeCount();
        int elementCount = geometry.elementCount();
        ensureNodes(nodeCount);
        ensureElements(elementCount);
        largestScale = 1f;
        boxMoved = false;
        overrides.begin(elementCount);
        handleLayerCount = 0;
        if (geometry.hasBox()) {
            box[0] = geometry.minX();
            box[1] = geometry.minY();
            box[2] = geometry.maxX();
            box[3] = geometry.maxY();
        }

        for (int i = 0; i < nodeCount; ++i) {
            SVGGeometry.Node node = geometry.node(i);
            int parent = node.parent();
            int m = i * 6;
            Identity(nodeLocals, m);
            nodeLocalMoved[i] = false;
            if (node.isClip()) {
                composeClip(i, node);
                continue;
            }
            if (parent < 0) {
                Identity(nodeMatrices, m);
                nodeShown[i] = true;
                nodeFillSet[i] = nodeStrokeSet[i] = false;
                nodeFactors[i * 4] = nodeFactors[i * 4 + 1] = nodeFactors[i * 4 + 2] = nodeFactors[i * 4 + 3] = 1f;
                nodeAlphaInLayer[i] = 1f;
                nodeMoved[i] = false;
                nodeTrim[i] = nodeDash[i] = -1;
            } else {
                System.arraycopy(nodeMatrices, parent * 6, nodeMatrices, m, 6);
                nodeShown[i] = nodeShown[parent];
                nodeFillSet[i] = nodeFillSet[parent];
                nodeFill[i] = nodeFill[parent];
                nodeStrokeSet[i] = nodeStrokeSet[parent];
                nodeStroke[i] = nodeStroke[parent];
                System.arraycopy(nodeFactors, parent * 4, nodeFactors, i * 4, 4);
                nodeAlphaInLayer[i] = nodeAlphaInLayer[parent];
                nodeMoved[i] = nodeMoved[parent];
                nodeTrim[i] = nodeTrim[parent];
                nodeDash[i] = nodeDash[parent];
            }
            int s = stateOfNode[i];
            SVGElementState state = s < 0 ? null : states.get(s);
            byte visibility = state == null ? SVGElementState.VISIBILITY_FILE : state.visibility();
            nodeShown[i] &= visibility == SVGElementState.VISIBILITY_FILE ? node.displayedInFile()
                    : visibility == SVGElementState.VISIBILITY_SHOWN;
            if (state == null)
                continue;
            if (state.isTrimSet())
                nodeTrim[i] = i;
            if (state.isDashOffsetSet())
                nodeDash[i] = i;

            if (node.isInvertible() && state.transform(node.pivotX(), node.pivotY(), scratch, 0)) {
                // L = P · T · P^-1, C = C(parent) · L
                Matrix3x2fc p = node.parentToRoot();
                MulInto(nodeLocals, m, p.m00(), p.m01(), p.m10(), p.m11(), p.m20(), p.m21());
                MulInto(nodeLocals, m, scratch[0], scratch[1], scratch[2], scratch[3], scratch[4], scratch[5]);
                Matrix3x2fc inverse = node.rootToParent();
                MulInto(nodeLocals, m, inverse.m00(), inverse.m01(), inverse.m10(), inverse.m11(), inverse.m20(),
                        inverse.m21());
                MulInto(nodeMatrices, m, nodeLocals[m], nodeLocals[m + 1], nodeLocals[m + 2], nodeLocals[m + 3],
                        nodeLocals[m + 4], nodeLocals[m + 5]);
                nodeLocalMoved[i] = true;
                nodeMoved[i] = true;
            }
            if (nodeMoved[i]) {
                largestScale = Math.max(largestScale, LargestScale(nodeMatrices, m));
                if (node.hasBox())
                    widenBox(node, m);
            }
            if (state.fillSet()) {
                nodeFillSet[i] = true;
                nodeFill[i] = state.fillColor();
            }
            if (state.strokeSet()) {
                nodeStrokeSet[i] = true;
                nodeStroke[i] = state.strokeColor();
            }
            nodeFactors[i * 4] *= state.tintRed();
            nodeFactors[i * 4 + 1] *= state.tintGreen();
            nodeFactors[i * 4 + 2] *= state.tintBlue();
            nodeFactors[i * 4 + 3] *= state.alphaFactor();
            // A group faded by a handle is a layer into a texture (exact where its shapes overlap)
            if (state.alphaFactor() < 1f && node.node() instanceof SVGGroup
                    && node.firstElement() < node.endElement())
                addHandleLayer(node.firstElement(), node.endElement(), state.alphaFactor());
            else
                nodeAlphaInLayer[i] *= state.alphaFactor();
        }

        for (int e = 0; e < elementCount; ++e) {
            SVGGeometry.Element element = geometry.element(e);
            Matrix3x2fc t = element.transform();
            int k = geometry.innermostNode(e);
            int m = e * 6;
            if (k < 0) {
                matrices[m] = t.m00();
                matrices[m + 1] = t.m01();
                matrices[m + 2] = t.m10();
                matrices[m + 3] = t.m11();
                matrices[m + 4] = t.m20();
                matrices[m + 5] = t.m21();
                drawn[e] = element.visibleInFile();
                fillsSet[e] = strokesSet[e] = false;
                factors[e * 4] = factors[e * 4 + 1] = factors[e * 4 + 2] = factors[e * 4 + 3] = 1f;
                alphaInLayer[e] = 1f;
                continue;
            }
            System.arraycopy(nodeMatrices, k * 6, matrices, m, 6);
            MulInto(matrices, m, t.m00(), t.m01(), t.m10(), t.m11(), t.m20(), t.m21());
            drawn[e] = nodeShown[k] && (element.visibilityNode() < 0 || shownByAHandle(k, element.visibilityNode()));
            fillsSet[e] = nodeFillSet[k] && element.fillType() != ESVGPaintType.NONE;
            fills[e] = nodeFill[k];
            strokesSet[e] = nodeStrokeSet[k] && element.strokeType() != ESVGPaintType.NONE;
            strokes[e] = nodeStroke[k];
            System.arraycopy(nodeFactors, k * 4, factors, e * 4, 4);
            alphaInLayer[e] = nodeAlphaInLayer[k];
            if (drawn[e] && element.strokeType() != ESVGPaintType.NONE)
                overrideStroke(e, element, k);
        }
        overrideClips(nodeCount);
        overrides.end();
    }

    // A clip path or a shape of one: the transformation of its handle alone (identity without), no composition
    private void composeClip(int i, SVGGeometry.Node node) {
        int m = i * 6;
        Identity(nodeMatrices, m);
        nodeMoved[i] = false;
        nodeTrim[i] = nodeDash[i] = -1;
        if (node.isClipPath())
            clipMoved[i] = false;
        int s = stateOfNode[i];
        if (s < 0)
            return;
        SVGElementState state = states.get(s);
        if (state.transform(node.pivotX(), node.pivotY(), nodeLocals, m)) {
            nodeLocalMoved[i] = true;
            clipMoved[node.isClipPath() ? i : node.parent()] = true;
        }
        if (state.setsMoreThanATransform() && warnedClipSetters[s] != document) {
            warnedClipSetters[s] = document;
            Logger.Warn(Logger.CATEGORY_RESOURCES, "SVG file " + name + ": \"" + state.id() + "\" is a clip path or"
                    + " a shape of one: only its position, rotation, scale, pivot and matrix act on it");
        }
    }

    /*
     * The elements cut by a moved clip path, and those whose composition is not the one of the node their clip follows
     * (moved under it: a handle between that node and the element), need their own geometry; keyed by the
     * transformations of the clips and by the composition of each such element relative to the node its clip follows
     * (the handles between them only: the same values when the clipped node alone moves)
     */
    private void overrideClips(int nodeCount) {
        if (geometry.clipUseCount() == 0)
            return;
        overrides.setNodeLocals(nodeLocals, nodeCount);
        for (int u = 0; u < geometry.clipUseCount(); ++u) {
            SVGGeometry.ClipUse use = geometry.clipUse(u);
            boolean moved = use.clipNode() >= 0 && clipMoved[use.clipNode()];
            for (int e = use.firstElement(); e < use.endElement(); ++e) {
                if (drawn[e] && (moved || movedBelow(use.holder(), geometry.innermostNode(e))))
                    overrides.markInstance(e);
            }
        }
        for (int i = 0; i < nodeCount; ++i) {
            if (geometry.node(i).isClip() && nodeLocalMoved[i]) {
                overrides.key(i);
                for (int k = 0; k < 6; ++k)
                    overrides.key(nodeLocals[i * 6 + k]);
            }
        }
        for (int u = 0; u < geometry.clipUseCount(); ++u) {
            SVGGeometry.ClipUse use = geometry.clipUse(u);
            for (int e = use.firstElement(); e < use.endElement(); ++e) {
                int k = geometry.innermostNode(e);
                if (!overrides.isInstance(e) || !movedBelow(use.holder(), k))
                    continue;
                overrides.key(u);
                overrides.key(e);
                overrides.relative(geometry, use.holder(), k, scratch, 0);
                for (int c = 0; c < 6; ++c)
                    overrides.key(scratch[c]);
            }
        }
    }

    // True when a handle moves a node from node up to holder (excluded)
    private boolean movedBelow(int holder, int node) {
        for (int n = node; n >= 0 && n != holder; n = geometry.node(n).parent()) {
            if (nodeLocalMoved[n])
                return true;
        }
        return false;
    }

    // The trim and the dash offset of the stroke of a drawn element, its innermost node k
    private void overrideStroke(int e, SVGGeometry.Element element, int k) {
        int trimNode = nodeTrim[k];
        if (trimNode >= 0) {
            SVGElementState state = states.get(stateOfNode[trimNode]);
            overrides.setTrim(e, trimNode, state.getTrimStart(), state.getTrimEnd(), state.getTrimOffset(),
                    state.getTrimMode() == ESVGTrimMode.EACH);
            if (SVGInstanceOverrides.TrimSpan(state.getTrimStart(), state.getTrimEnd()) < 1f)
                overrides.markInstance(e);
        }
        int dashNode = nodeDash[k];
        if (dashNode >= 0 && element.shape().style().dashed()) {
            float offset = states.get(stateOfNode[dashNode]).getDashOffset();
            overrides.setDashOffset(e, offset);
            if (offset != element.shape().style().strokeDashOffset())
                overrides.markInstance(e);
        }
    }


    private void addHandleLayer(int first, int end, float opacity) {
        if (handleLayerCount == handleLayerOpacities.length) {
            handleLayerOpacities = Arrays.copyOf(handleLayerOpacities, handleLayerCount * 2);
            handleLayerRanges = Arrays.copyOf(handleLayerRanges, handleLayerCount * 4);
        }
        handleLayerRanges[handleLayerCount * 2] = first;
        handleLayerRanges[handleLayerCount * 2 + 1] = end;
        handleLayerOpacities[handleLayerCount] = Math.max(0f, opacity);
        ++handleLayerCount;
    }

    /*
     * For a shape hidden by its visibility: true when a handle shows one of the nodes from its innermost node up to the
     * node that shows it (those it inherits visibility: hidden from)
     */
    private boolean shownByAHandle(int innermost, int last) {
        for (int node = innermost; node >= 0; node = geometry.node(node).parent()) {
            int s = stateOfNode[node];
            if (s >= 0 && states.get(s).visibility() == SVGElementState.VISIBILITY_SHOWN)
                return true;
            if (node == last)
                break;
        }
        return false;
    }

    // Widens the box by the box of the node (in the space of its parent) moved into the root by P, then by C
    private void widenBox(SVGGeometry.Node node, int m) {
        Matrix3x2fc p = node.parentToRoot();
        for (int corner = 0; corner < 4; ++corner) {
            float x = (corner & 1) == 0 ? node.minX() : node.maxX();
            float y = (corner & 2) == 0 ? node.minY() : node.maxY();
            float rx = p.m00() * x + p.m10() * y + p.m20(), ry = p.m01() * x + p.m11() * y + p.m21();
            float cx = nodeMatrices[m] * rx + nodeMatrices[m + 2] * ry + nodeMatrices[m + 4];
            float cy = nodeMatrices[m + 1] * rx + nodeMatrices[m + 3] * ry + nodeMatrices[m + 5];
            box[0] = Math.min(box[0], cx);
            box[1] = Math.min(box[1], cy);
            box[2] = Math.max(box[2], cx);
            box[3] = Math.max(box[3], cy);
            boxMoved = true;
        }
    }

    // ---- Read by the renderer (valid after update) ----

    // From the space of the element to the root, 6 floats by element: m00, m01, m10, m11, m20, m21
    float[] matrices() {
        return matrices;
    }

    boolean drawn(int element) {
        return drawn[element];
    }

    // True when a handle replaces the paint of this kind of part of the element
    boolean replaced(int element, boolean stroke) {
        return stroke ? strokesSet[element] : fillsSet[element];
    }

    int replacement(int element, boolean stroke) {
        return stroke ? strokes[element] : fills[element];
    }

    // Factors of the color of the element: red, green, blue, alpha (tints times opacities of its handles)
    float factor(int element, int channel) {
        return factors[element * 4 + channel];
    }

    // What the handles change in the geometry of the elements (trims, dash offsets, instance elements)
    SVGInstanceOverrides overrides() {
        return overrides;
    }

    // The alpha factor of the element without the opacities of the groups faded by a handle (handleLayer...)
    float alphaInLayer(int element) {
        return alphaInLayer[element];
    }

    // The groups faded by a handle, in the order of the document: layers drawn apart into a texture
    int handleLayerCount() {
        return handleLayerCount;
    }

    int handleLayerFirst(int layer) {
        return handleLayerRanges[layer * 2];
    }

    int handleLayerEnd(int layer) {
        return handleLayerRanges[layer * 2 + 1];
    }

    float handleLayerOpacity(int layer) {
        return handleLayerOpacities[layer];
    }

    // The largest scale the handles give to an element of the file (at least 1)
    float largestScale() {
        return largestScale;
    }

    // True when a moved node widened the box of the geometry: the box below holds it, in user units of the root
    boolean boxMoved() {
        return boxMoved;
    }

    float boxMinX() {
        return box[0];
    }

    float boxMinY() {
        return box[1];
    }

    float boxMaxX() {
        return box[2];
    }

    float boxMaxY() {
        return box[3];
    }

    private void ensureNodes(int count) {
        if (nodeShown.length >= count)
            return;
        int capacity = Math.max(count, nodeShown.length * 2);
        nodeMatrices = new float[capacity * 6];
        nodeShown = new boolean[capacity];
        nodeFill = new int[capacity];
        nodeStroke = new int[capacity];
        nodeFillSet = new boolean[capacity];
        nodeStrokeSet = new boolean[capacity];
        nodeFactors = new float[capacity * 4];
        nodeAlphaInLayer = new float[capacity];
        nodeMoved = new boolean[capacity];
        nodeTrim = new int[capacity];
        nodeDash = new int[capacity];
        clipMoved = new boolean[capacity];
        nodeLocals = new float[capacity * 6];
        nodeLocalMoved = new boolean[capacity];
    }

    private void ensureElements(int count) {
        if (drawn.length >= count)
            return;
        int capacity = Math.max(count, drawn.length * 2);
        matrices = new float[capacity * 6];
        drawn = new boolean[capacity];
        fills = new int[capacity];
        strokes = new int[capacity];
        fillsSet = new boolean[capacity];
        strokesSet = new boolean[capacity];
        factors = new float[capacity * 4];
        alphaInLayer = new float[capacity];
    }

    private static void Identity(float[] m, int at) {
        m[at] = 1f;
        m[at + 1] = 0f;
        m[at + 2] = 0f;
        m[at + 3] = 1f;
        m[at + 4] = 0f;
        m[at + 5] = 0f;
    }

    // m[at] = m[at] · (a b c d e f), both as (m00, m01, m10, m11, m20, m21)
    private static void MulInto(float[] m, int at, float a, float b, float c, float d, float e, float f) {
        float m00 = m[at], m01 = m[at + 1], m10 = m[at + 2], m11 = m[at + 3], m20 = m[at + 4], m21 = m[at + 5];
        m[at] = m00 * a + m10 * b;
        m[at + 1] = m01 * a + m11 * b;
        m[at + 2] = m00 * c + m10 * d;
        m[at + 3] = m01 * c + m11 * d;
        m[at + 4] = m00 * e + m10 * f + m20;
        m[at + 5] = m01 * e + m11 * f + m21;
    }

    // The largest singular value of the linear part
    private static float LargestScale(float[] m, int at) {
        return (float) LargestScale(m[at], m[at + 1], m[at + 2], m[at + 3]);
    }

    private static double LargestScale(double a, double b, double c, double d) {
        double sum = a * a + b * b + c * c + d * d;
        double determinant = a * d - b * c;
        double root = Math.sqrt(Math.max(sum * sum - 4 * determinant * determinant, 0));
        return Math.sqrt(0.5 * (sum + root));
    }
}
