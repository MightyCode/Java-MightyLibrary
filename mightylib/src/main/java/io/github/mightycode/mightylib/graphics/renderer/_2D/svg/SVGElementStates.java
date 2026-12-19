package io.github.mightycode.mightylib.graphics.renderer._2D.svg;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometryCache;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGHandleValues;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGInstanceOverrides;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTimeline;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTimelineState;
import io.github.mightycode.mightylib.resources.svg.ESVGAnimatedAttribute;
import io.github.mightycode.mightylib.resources.svg.ESVGPaintType;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;
import io.github.mightycode.mightylib.resources.svg.SVGGroup;
import io.github.mightycode.mightylib.resources.svg.SVGNode;
import io.github.mightycode.mightylib.resources.svg.SVGShape;
import io.github.mightycode.mightylib.resources.svg.SVGStyle;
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
 * The animations of the file come first, as a new pose of the file under the handles (SVGTimelineState of the
 * renderer): a node of the table that an animation changes has its animated transformation A = L(animated) · L(file)^-1
 * in the space of its parent under the handle (C = C(ancestor) · P · T · A · P^-1), its animated display and opacity
 * (an animated opacity is not in the geometry: applied here, a group below 1 a layer as for a handle); each element
 * takes its animated fill, stroke, their opacities, its visibility and dash offset from the node its property is
 * inherited from (SVGTimeline.AnimatedSource); a handle that sets a color, a visibility or a dash offset wins. The
 * largest scale and the box hold the envelopes of the animated transformations (SVGTimeline: stable from frame to
 * frame) besides the pose drawn.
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
    // The values of the handles away from the file (values), written for valuesVersion of the handles
    private final SVGHandleValues handleValues = new SVGHandleValues();
    private int valuesVersion;
    private boolean valuesWritten;
    private int[] sortedHandles = new int[0];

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

    // The animations of the file: the play of the renderer (null when its file has none) and its timeline
    private SVGTimelineState animation;
    private SVGTimeline timeline;
    private boolean animationResolved;
    // An animation is active or frozen: not the pose of the file
    private boolean animationActive;
    // An opacity of the file is animated: out of its geometry, so the image of the file (no handles) would miss it
    private boolean opacityAnimated;
    // By node of the table: its slot in the timeline (-1 when no animation changes it); its transformation of the
    // file inverted (6 floats, invertible or not); its box widened by its animated transformations (parent space)
    private int[] slotOfNode = new int[0];
    private float[] fileInverses = new float[0];
    private boolean[] fileInvertible = new boolean[0];
    private float[] animatedBoxes = new float[0];
    private boolean[] hasAnimatedBox = new boolean[0];
    // By node: its composition without the animated transformations (6 floats) and the bound of their scale: a level
    // of detail that does not change at each frame
    private float[] nodeStable = new float[0];
    private float[] nodeBounds = new float[0];
    // By element: the slot its inherited animated properties come from (SOURCES order), -1 when none
    private static final ESVGAnimatedAttribute[] SOURCES = {ESVGAnimatedAttribute.FILL, ESVGAnimatedAttribute.STROKE,
            ESVGAnimatedAttribute.FILL_OPACITY, ESVGAnimatedAttribute.STROKE_OPACITY,
            ESVGAnimatedAttribute.VISIBILITY, ESVGAnimatedAttribute.STROKE_DASHOFFSET,
            ESVGAnimatedAttribute.STROKE_WIDTH, ESVGAnimatedAttribute.STROKE_DASHARRAY};
    private static final int SOURCE_VISIBILITY = 4, SOURCE_DASH_OFFSET = 5, SOURCE_WIDTH = 6, SOURCE_DASHES = 7;
    // The bits (SVGTimelineState.activeMask) of the animations that make the path of a shape
    private static final long GEOMETRY_MASK = GeometryMask();
    private int[] elementSources = new int[0];
    // By element: the slot of its shape when an animation makes its path (-1 otherwise); the box, in the space of
    // its shape, of every path and stroke width its animations may give it (4 floats, hasHull)
    private int[] geometrySlots = new int[0];
    private float[] hulls = new float[0];
    private boolean[] hasHull = new boolean[0];
    private boolean geometryAnimated;
    // By element: the alpha factors of its fill and its stroke (animated fill-opacity and stroke-opacity)
    private float[] kindAlphas = new float[0];
    private final float[] animated = new float[6];
    private final float[] widened = new float[4];
    private final float[] widenInput = new float[4];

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

    private static long GeometryMask() {
        long mask = 1L << ESVGAnimatedAttribute.PATH.ordinal();
        for (ESVGAnimatedAttribute attribute : ESVGAnimatedAttribute.values()) {
            if (attribute.geometry())
                mask |= 1L << attribute.ordinal();
        }
        return mask;
    }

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

    /*
     * The play of the animations of the file (null when none), the same object from frame to frame; resolved again on
     * the geometry when it changes
     */
    void setAnimation(SVGTimelineState play) {
        if (play == animation)
            return;
        animation = play;
        timeline = play == null ? null : play.timeline();
        animationResolved = false;
        animationActive = false;
        opacityAnimated = false;
        geometryAnimated = false;
        for (int slot = 0; timeline != null && slot < timeline.slotCount(); slot++) {
            opacityAnimated |= timeline.animates(slot, ESVGAnimatedAttribute.OPACITY)
                    || timeline.animates(slot, ESVGAnimatedAttribute.FILL_OPACITY)
                    || timeline.animates(slot, ESVGAnimatedAttribute.STROKE_OPACITY);
            geometryAnimated |= timeline.animates(slot, ESVGAnimatedAttribute.STROKE_DASHOFFSET)
                    || timeline.animates(slot, ESVGAnimatedAttribute.STROKE_WIDTH)
                    || timeline.animates(slot, ESVGAnimatedAttribute.STROKE_DASHARRAY)
                    || timeline.animatesGeometry(slot);
        }
        changed = true;
    }

    /*
     * The play evaluated a pose that differs from the last one: composed again at the next update, and a new version
     * of the handles (an image of its own made again); active: an animation is active or frozen
     */
    void animationChanged(boolean active) {
        animationActive = active;
        changed();
    }

    // A handle sets a trim or a dash offset, or an animation changes a stroke (dash offset, dashes, width) or a
    // path: its elements may need an instance geometry (known at the composition)
    boolean setsTrimOrDashes() {
        for (SVGElementState state : states) {
            if (state.isTrimSet() || state.isDashOffsetSet())
                return true;
        }
        return timeline != null && geometryAnimated;
    }

    /*
     * Every handle as the file has it and no animation active: the renderer draws the file (a shared image); never
     * for a file whose opacity is animated, even inactive (its geometry does not hold it: an image of its own)
     */
    boolean atFileState() {
        if (animationActive || opacityAnimated)
            return false;
        for (SVGElementState state : states) {
            if (!state.atFileState())
                return false;
        }
        return true;
    }

    /*
     * The handles away from the file can share an image with other renderers whose handles hold the same values: no
     * animation of the file active or frozen, no opacity of the file animated (a renderer whose file plays keeps its
     * image of its own, its values change at each frame)
     */
    boolean shareableByValue() {
        return !animationActive && !opacityAnimated;
    }

    /*
     * The values of the handles away from the file, by id in the order of the ids (empty at the file state): the
     * same object, written again when a handle changed since the last call
     */
    SVGHandleValues values() {
        if (valuesVersion == handlesVersion && valuesWritten)
            return handleValues;

        valuesWritten = true;
        valuesVersion = handlesVersion;
        int count = 0;
        if (sortedHandles.length < states.size())
            sortedHandles = new int[Math.max(states.size(), sortedHandles.length * 2)];
        for (int i = 0; i < states.size(); ++i) {
            if (states.get(i).atFileState())
                continue;
            // Insertion by id: a few handles
            String id = states.get(i).id();
            int at = count++;
            while (at > 0 && states.get(sortedHandles[at - 1]).id().compareTo(id) > 0) {
                sortedHandles[at] = sortedHandles[at - 1];
                --at;
            }
            sortedHandles[at] = i;
        }
        handleValues.begin();
        for (int i = 0; i < count; ++i)
            states.get(sortedHandles[i]).writeValues(handleValues);
        handleValues.end();
        return handleValues;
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
        if (drawnGeometry != geometry || !animationResolved) {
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
        resolveAnimation();
    }

    /*
     * The animated nodes and elements of the geometry: the slot of each node, its transformation of the file inverted
     * and its widened box; the slot each element takes its inherited animated properties from
     */
    private void resolveAnimation() {
        animationResolved = true;
        int nodeCount = geometry.nodeCount();
        int elementCount = geometry.elementCount();
        if (slotOfNode.length < nodeCount) {
            int capacity = Math.max(nodeCount, slotOfNode.length * 2);
            slotOfNode = new int[capacity];
            fileInverses = new float[capacity * 6];
            fileInvertible = new boolean[capacity];
            animatedBoxes = new float[capacity * 4];
            hasAnimatedBox = new boolean[capacity];
        }
        if (elementSources.length < elementCount * SOURCES.length)
            elementSources = new int[Math.max(elementCount, elementSources.length / SOURCES.length * 2)
                    * SOURCES.length];
        if (geometrySlots.length < elementCount) {
            int capacity = Math.max(elementCount, geometrySlots.length * 2);
            geometrySlots = new int[capacity];
            hulls = new float[capacity * 4];
            hasHull = new boolean[capacity];
        }
        Arrays.fill(geometrySlots, 0, elementCount, -1);
        Arrays.fill(hasHull, 0, elementCount, false);
        if (timeline == null || timeline.document() != geometry.document()) {
            Arrays.fill(slotOfNode, 0, nodeCount, -1);
            Arrays.fill(elementSources, 0, elementCount * SOURCES.length, -1);
            return;
        }
        for (int i = 0; i < nodeCount; ++i) {
            SVGGeometry.Node node = geometry.node(i);
            int slot = node.isClip() || node.node() == null ? -1 : timeline.slotOf(node.node());
            slotOfNode[i] = slot;
            hasAnimatedBox[i] = false;
            if (slot < 0)
                continue;
            Matrix3x2fc t = node.node().transform();
            float determinant = t.m00() * t.m11() - t.m01() * t.m10();
            fileInvertible[i] = determinant != 0 && Float.isFinite(determinant);
            if (fileInvertible[i]) {
                float inverse = 1f / determinant;
                int m = i * 6;
                fileInverses[m] = t.m11() * inverse;
                fileInverses[m + 1] = -t.m01() * inverse;
                fileInverses[m + 2] = -t.m10() * inverse;
                fileInverses[m + 3] = t.m00() * inverse;
                fileInverses[m + 4] = -(fileInverses[m] * t.m20() + fileInverses[m + 2] * t.m21());
                fileInverses[m + 5] = -(fileInverses[m + 1] * t.m20() + fileInverses[m + 3] * t.m21());
            }
            boolean moves = timeline.animates(slot, ESVGAnimatedAttribute.TRANSFORM)
                    || timeline.animates(slot, ESVGAnimatedAttribute.MOTION);
            if (moves && node.hasBox()) {
                widenInput[0] = node.minX();
                widenInput[1] = node.minY();
                widenInput[2] = node.maxX();
                widenInput[3] = node.maxY();
                timeline.widen(slot, widenInput, widened);
                System.arraycopy(widened, 0, animatedBoxes, i * 4, 4);
                hasAnimatedBox[i] = true;
            }
        }
        for (int e = 0; e < elementCount; ++e) {
            SVGNode shape = geometry.element(e).shape();
            for (int k = 0; k < SOURCES.length; ++k) {
                SVGNode source = SVGTimeline.AnimatedSource(shape, SOURCES[k]);
                elementSources[e * SOURCES.length + k] = source == null ? -1 : timeline.slotOf(source);
            }
            if (geometryAnimated)
                resolveHull(e);
        }
    }

    /*
     * The box of what the animations may give to an element, in the space of its shape, computed once: the hull of
     * its animated paths (else its path of the file) widened by its widest stroke (joins and caps included)
     */
    private void resolveHull(int e) {
        SVGGeometry.Element element = geometry.element(e);
        SVGShape shape = element.shape();
        int slot = timeline.slotOf(shape);
        if (slot >= 0 && timeline.animatesGeometry(slot))
            geometrySlots[e] = slot;
        int widthSlot = elementSources[e * SOURCES.length + SOURCE_WIDTH];
        if (geometrySlots[e] < 0 && widthSlot < 0)
            return;
        if (geometrySlots[e] < 0 || !timeline.geometryHull(slot, widened)) {
            if (shape.path().isEmpty())
                return;
            widened[0] = shape.path().minX();
            widened[1] = shape.path().minY();
            widened[2] = shape.path().maxX();
            widened[3] = shape.path().maxY();
        }
        SVGStyle style = shape.style();
        float reach = 0f;
        // A stroke in pixels is in the margin of the instance geometry, not in the box
        if (element.strokeType() != ESVGPaintType.NONE && !style.nonScalingStroke()) {
            float width = Math.max(style.strokeWidth(), widthSlot < 0 ? 0f : timeline.strokeWidthBound(widthSlot));
            reach = 0.5f * width * Math.max(style.strokeMiterLimit(), 1.4143f);
        }
        hulls[e * 4] = widened[0] - reach;
        hulls[e * 4 + 1] = widened[1] - reach;
        hulls[e * 4 + 2] = widened[2] + reach;
        hulls[e * 4 + 3] = widened[3] + reach;
        hasHull[e] = true;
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
        } else {
            // Nothing drawn by the file: the box of what the animations draw alone
            box[0] = box[1] = Float.POSITIVE_INFINITY;
            box[2] = box[3] = Float.NEGATIVE_INFINITY;
        }

        float[] pose = animation == null ? null : animation.pose();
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
                Identity(nodeStable, m);
                nodeBounds[i] = 1f;
                nodeShown[i] = true;
                nodeFillSet[i] = nodeStrokeSet[i] = false;
                nodeFactors[i * 4] = nodeFactors[i * 4 + 1] = nodeFactors[i * 4 + 2] = nodeFactors[i * 4 + 3] = 1f;
                nodeAlphaInLayer[i] = 1f;
                nodeMoved[i] = false;
                nodeTrim[i] = nodeDash[i] = -1;
            } else {
                System.arraycopy(nodeMatrices, parent * 6, nodeMatrices, m, 6);
                System.arraycopy(nodeStable, parent * 6, nodeStable, m, 6);
                nodeBounds[i] = nodeBounds[parent];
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
            int slot = slotOfNode[i];
            int at = slot * SVGTimeline.POSE_STRIDE;
            int s = stateOfNode[i];
            SVGElementState state = s < 0 ? null : states.get(s);
            byte visibility = state == null ? SVGElementState.VISIBILITY_FILE : state.visibility();
            boolean displayed = slot >= 0 && animation.animatedNow(slot, ESVGAnimatedAttribute.DISPLAY)
                    ? pose[at + SVGTimeline.POSE_DISPLAY] > 0.5f : node.displayedInFile();
            nodeShown[i] &= visibility == SVGElementState.VISIBILITY_FILE ? displayed
                    : visibility == SVGElementState.VISIBILITY_SHOWN;
            if (state != null) {
                if (state.isTrimSet())
                    nodeTrim[i] = i;
                if (state.isDashOffsetSet())
                    nodeDash[i] = i;
            }

            // The animated transformation of the file, then the handle above it: L = P · T · A · P^-1, the pivot of
            // the handle moved by A (a handle turns a moving node on itself)
            boolean animatedTransform = slot >= 0 && fileInvertible[i]
                    && animation.animatedNow(slot, ESVGAnimatedAttribute.TRANSFORM);
            float pivotX = node.pivotX(), pivotY = node.pivotY();
            if (animatedTransform) {
                // A = L(animated) · L(file)^-1
                int f = i * 6;
                System.arraycopy(pose, at + SVGTimeline.POSE_TRANSFORM, animated, 0, 6);
                MulInto(animated, 0, fileInverses[f], fileInverses[f + 1], fileInverses[f + 2],
                        fileInverses[f + 3], fileInverses[f + 4], fileInverses[f + 5]);
                pivotX = animated[0] * node.pivotX() + animated[2] * node.pivotY() + animated[4];
                pivotY = animated[1] * node.pivotX() + animated[3] * node.pivotY() + animated[5];
            }
            boolean handleTransform = state != null && node.isInvertible()
                    && state.transform(pivotX, pivotY, scratch, 0);
            if (node.isInvertible() && (handleTransform || animatedTransform)) {
                Matrix3x2fc p = node.parentToRoot();
                Matrix3x2fc inverse = node.rootToParent();
                MulInto(nodeLocals, m, p.m00(), p.m01(), p.m10(), p.m11(), p.m20(), p.m21());
                if (handleTransform) {
                    MulInto(nodeLocals, m, scratch[0], scratch[1], scratch[2], scratch[3], scratch[4], scratch[5]);
                    // Without the animation: P · T · P^-1, for the level of detail and the envelope
                    MulInto(nodeStable, m, p.m00(), p.m01(), p.m10(), p.m11(), p.m20(), p.m21());
                    MulInto(nodeStable, m, scratch[0], scratch[1], scratch[2], scratch[3], scratch[4], scratch[5]);
                    MulInto(nodeStable, m, inverse.m00(), inverse.m01(), inverse.m10(), inverse.m11(),
                            inverse.m20(), inverse.m21());
                }
                if (animatedTransform)
                    MulInto(nodeLocals, m, animated[0], animated[1], animated[2], animated[3], animated[4],
                            animated[5]);
                MulInto(nodeLocals, m, inverse.m00(), inverse.m01(), inverse.m10(), inverse.m11(), inverse.m20(),
                        inverse.m21());
                MulInto(nodeMatrices, m, nodeLocals[m], nodeLocals[m + 1], nodeLocals[m + 2], nodeLocals[m + 3],
                        nodeLocals[m + 4], nodeLocals[m + 5]);
                nodeLocalMoved[i] = true;
                nodeMoved[i] = true;
            }
            if (slot >= 0 && timeline.animates(slot, ESVGAnimatedAttribute.TRANSFORM))
                nodeBounds[i] *= timeline.scaleBound(slot);
            if (nodeMoved[i] || nodeBounds[i] > 1f) {
                largestScale = Math.max(largestScale, LargestScale(nodeStable, m) * nodeBounds[i]);
                if (nodeMoved[i] && node.hasBox())
                    widenBox(node, nodeMatrices, m, node.minX(), node.minY(), node.maxX(), node.maxY());
                if (slot >= 0 && hasAnimatedBox[i])
                    widenBox(node, nodeStable, m, animatedBoxes[i * 4], animatedBoxes[i * 4 + 1],
                            animatedBoxes[i * 4 + 2], animatedBoxes[i * 4 + 3]);
            }

            // Opacity: the animated one (not in the geometry) times the one of the handle
            float alpha = state == null ? 1f : state.alphaFactor();
            if (slot >= 0 && timeline.animates(slot, ESVGAnimatedAttribute.OPACITY))
                alpha *= animation.animatedNow(slot, ESVGAnimatedAttribute.OPACITY)
                        ? pose[at + SVGTimeline.POSE_OPACITY] : node.node().opacity();
            if (state != null) {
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
            }
            if (alpha == 1f)
                continue;
            nodeFactors[i * 4 + 3] *= alpha;
            // A group faded by a handle or an animation is a layer into a texture (exact where its shapes overlap)
            if (alpha < 1f && node.node() instanceof SVGGroup && node.firstElement() < node.endElement())
                addHandleLayer(node.firstElement(), node.endElement(), alpha);
            else
                nodeAlphaInLayer[i] *= alpha;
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
                kindAlphas[e * 2] = kindAlphas[e * 2 + 1] = 1f;
                continue;
            }
            System.arraycopy(nodeMatrices, k * 6, matrices, m, 6);
            MulInto(matrices, m, t.m00(), t.m01(), t.m10(), t.m11(), t.m20(), t.m21());
            int sources = e * SOURCES.length;
            int visibilitySource = elementSources[sources + SOURCE_VISIBILITY];
            boolean visibilityAnimated = visibilitySource >= 0
                    && animation.animatedNow(visibilitySource, ESVGAnimatedAttribute.VISIBILITY);
            boolean visible = visibilityAnimated
                    ? pose[visibilitySource * SVGTimeline.POSE_STRIDE + SVGTimeline.POSE_VISIBILITY] > 0.5f
                    : element.shape().style().visible();
            // Hidden: a handle that shows a node from the shape up to the one it takes its visibility from shows it
            drawn[e] = nodeShown[k] && (visible || (visibilityAnimated
                    ? shownByAHandleUpTo(k, timeline.slotNode(visibilitySource))
                    : element.visibilityNode() >= 0 && shownByAHandle(k, element.visibilityNode())));
            fillsSet[e] = nodeFillSet[k] && element.fillType() != ESVGPaintType.NONE;
            fills[e] = nodeFill[k];
            strokesSet[e] = nodeStrokeSet[k] && element.strokeType() != ESVGPaintType.NONE;
            strokes[e] = nodeStroke[k];
            // The animated paints under the colors of the handles
            if (!fillsSet[e] && element.fillType() != ESVGPaintType.NONE)
                animatedPaint(e, elementSources[sources], ESVGAnimatedAttribute.FILL, false);
            if (!strokesSet[e] && element.strokeType() != ESVGPaintType.NONE)
                animatedPaint(e, elementSources[sources + 1], ESVGAnimatedAttribute.STROKE, true);
            kindAlphas[e * 2] = kindAlpha(elementSources[sources + 2], ESVGAnimatedAttribute.FILL_OPACITY,
                    element.shape().style().fillOpacity());
            kindAlphas[e * 2 + 1] = kindAlpha(elementSources[sources + 3], ESVGAnimatedAttribute.STROKE_OPACITY,
                    element.shape().style().strokeOpacity());
            System.arraycopy(nodeFactors, k * 4, factors, e * 4, 4);
            alphaInLayer[e] = nodeAlphaInLayer[k];
            if (drawn[e] && element.strokeType() != ESVGPaintType.NONE)
                overrideStroke(e, element, k);
            if (drawn[e] && geometrySlots[e] >= 0)
                overridePath(e, element, geometrySlots[e]);
            if (drawn[e] && hasHull[e])
                widenBoxByHull(e);
        }
        overrideClips(nodeCount);
        if (geometry.isCropped())
            overrideMovedOnCrop(elementCount);
        overrides.end();
    }

    /*
     * On a geometry cropped to a region (made in the pose of the file), an element its composition moves is drawn
     * where the region did not keep it: its own geometry, cropped where it is drawn, keyed by its composition
     */
    private void overrideMovedOnCrop(int elementCount) {
        for (int e = 0; e < elementCount; ++e) {
            if (!drawn[e])
                continue;
            Matrix3x2fc t = geometry.element(e).transform();
            int m = e * 6;
            if (matrices[m] == t.m00() && matrices[m + 1] == t.m01() && matrices[m + 2] == t.m10()
                    && matrices[m + 3] == t.m11() && matrices[m + 4] == t.m20() && matrices[m + 5] == t.m21())
                continue;
            overrides.markInstance(e);
            overrides.key(e);
            for (int k = 0; k < 6; ++k)
                overrides.key(matrices[m + k]);
        }
    }

    // A clip path or a shape of one: the transformation of its handle alone (identity without), no composition
    private void composeClip(int i, SVGGeometry.Node node) {
        int m = i * 6;
        Identity(nodeMatrices, m);
        Identity(nodeStable, m);
        nodeBounds[i] = 1f;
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

    // An animated paint (none: transparent) replaces the paint of the file while it is active
    private void animatedPaint(int e, int slot, ESVGAnimatedAttribute attribute, boolean stroke) {
        if (slot < 0 || !animation.animatedNow(slot, attribute))
            return;
        float[] pose = animation.pose();
        int at = slot * SVGTimeline.POSE_STRIDE + (stroke ? SVGTimeline.POSE_STROKE : SVGTimeline.POSE_FILL);
        int rgba = Float.isNaN(pose[at]) ? 0 : (Byte(pose[at]) << 24) | (Byte(pose[at + 1]) << 16)
                | (Byte(pose[at + 2]) << 8) | Byte(pose[at + 3]);
        if (stroke) {
            strokesSet[e] = true;
            strokes[e] = rgba;
        } else {
            fillsSet[e] = true;
            fills[e] = rgba;
        }
    }

    private static int Byte(float value) {
        return Math.round(Math.max(0f, Math.min(1f, value)) * 255f);
    }

    // The alpha factor of an animated fill-opacity or stroke-opacity: not in the geometry, the file's when inactive
    private float kindAlpha(int slot, ESVGAnimatedAttribute attribute, float file) {
        if (slot < 0)
            return 1f;
        if (!animation.animatedNow(slot, attribute))
            return file;
        return animation.pose()[slot * SVGTimeline.POSE_STRIDE + (attribute == ESVGAnimatedAttribute.FILL_OPACITY
                ? SVGTimeline.POSE_FILL_OPACITY : SVGTimeline.POSE_STROKE_OPACITY)];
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
        // The width and the dashes an animation gives to the stroke
        int widthSource = elementSources[e * SOURCES.length + SOURCE_WIDTH];
        if (widthSource >= 0 && animation.animatedNow(widthSource, ESVGAnimatedAttribute.STROKE_WIDTH)) {
            float width = animation.pose()[widthSource * SVGTimeline.POSE_STRIDE + SVGTimeline.POSE_STROKE_WIDTH];
            overrides.setStrokeWidth(e, width);
            if (width != element.shape().style().strokeWidth())
                overrides.markInstance(e);
        }
        int dashesSource = elementSources[e * SOURCES.length + SOURCE_DASHES];
        boolean animatedDashes = dashesSource >= 0 && animation.dashCount(dashesSource) >= 0;
        if (animatedDashes) {
            overrides.setDashes(e, animation.dashes(dashesSource), animation.dashCount(dashesSource));
            overrides.markInstance(e);
        }
        int dashSource = elementSources[e * SOURCES.length + SOURCE_DASH_OFFSET];
        boolean animatedDash = dashSource >= 0
                && animation.animatedNow(dashSource, ESVGAnimatedAttribute.STROKE_DASHOFFSET);
        if ((dashNode >= 0 || animatedDash) && (element.shape().style().dashed() || animatedDashes)) {
            // The dash offset of a handle wins over the one of an animation
            float offset = dashNode >= 0 ? states.get(stateOfNode[dashNode]).getDashOffset()
                    : animation.pose()[dashSource * SVGTimeline.POSE_STRIDE + SVGTimeline.POSE_DASH_OFFSET];
            overrides.setDashOffset(e, offset);
            if (offset != element.shape().style().strokeDashOffset())
                overrides.markInstance(e);
        }
    }

    // The path an animation gives to a drawn element: morphed (d, points), or made again from the lengths of its
    // basic shape
    private void overridePath(int e, SVGGeometry.Element element, int slot) {
        if (animation.pathAnimatedNow(slot)) {
            overrides.setPath(e, animation.pathCommands(slot), animation.pathCoordinates(slot));
            overrides.markInstance(e);
        } else if ((animation.activeMask(slot) & GEOMETRY_MASK) != 0 && element.shape().basicShape() != null) {
            overrides.setShapeValues(e, element.shape().basicShape().kind(), animation.pose(),
                    slot * SVGTimeline.POSE_STRIDE + SVGTimeline.POSE_GEOMETRY);
            overrides.markInstance(e);
        }
    }

    // Widens the box by the hull of the animated geometry of an element, moved into the root by its composition
    private void widenBoxByHull(int e) {
        int m = e * 6, h = e * 4;
        for (int corner = 0; corner < 4; ++corner) {
            float x = (corner & 1) == 0 ? hulls[h] : hulls[h + 2];
            float y = (corner & 2) == 0 ? hulls[h + 1] : hulls[h + 3];
            float cx = matrices[m] * x + matrices[m + 2] * y + matrices[m + 4];
            float cy = matrices[m + 1] * x + matrices[m + 3] * y + matrices[m + 5];
            box[0] = Math.min(box[0], cx);
            box[1] = Math.min(box[1], cy);
            box[2] = Math.max(box[2], cx);
            box[3] = Math.max(box[3], cy);
        }
        boxMoved = true;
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

    // True when a handle shows one of the nodes from innermost up to source (included), the node of an animation
    private boolean shownByAHandleUpTo(int innermost, SVGNode source) {
        for (int node = innermost; node >= 0; node = geometry.node(node).parent()) {
            int s = stateOfNode[node];
            if (s >= 0 && states.get(s).visibility() == SVGElementState.VISIBILITY_SHOWN)
                return true;
            if (geometry.node(node).node() == source)
                break;
        }
        return false;
    }

    // Widens the box by a box in the space of the parent of the node moved into the root by P, then by c
    private void widenBox(SVGGeometry.Node node, float[] c, int m, float minX, float minY, float maxX, float maxY) {
        Matrix3x2fc p = node.parentToRoot();
        for (int corner = 0; corner < 4; ++corner) {
            float x = (corner & 1) == 0 ? minX : maxX;
            float y = (corner & 2) == 0 ? minY : maxY;
            float rx = p.m00() * x + p.m10() * y + p.m20(), ry = p.m01() * x + p.m11() * y + p.m21();
            float cx = c[m] * rx + c[m + 2] * ry + c[m + 4];
            float cy = c[m + 1] * rx + c[m + 3] * ry + c[m + 5];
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

    // The alpha factor of the fill or the stroke of the element: its animated fill-opacity or stroke-opacity
    float kindAlpha(int element, boolean stroke) {
        return kindAlphas[element * 2 + (stroke ? 1 : 0)];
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
        nodeStable = new float[capacity * 6];
        nodeBounds = new float[capacity];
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
        kindAlphas = new float[capacity * 2];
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
