package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.graphics.path.PathMeasure;
import io.github.mightycode.mightylib.graphics.path.VectorPath;
import io.github.mightycode.mightylib.resources.svg.ESVGAnimatedAttribute;
import io.github.mightycode.mightylib.resources.svg.ESVGCalcMode;
import io.github.mightycode.mightylib.resources.svg.ESVGMotionRotate;
import io.github.mightycode.mightylib.resources.svg.ESVGPaintType;
import io.github.mightycode.mightylib.resources.svg.ESVGTimeBase;
import io.github.mightycode.mightylib.resources.svg.ESVGTransformType;
import io.github.mightycode.mightylib.resources.svg.SVGAnimation;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;
import io.github.mightycode.mightylib.resources.svg.SVGNode;
import io.github.mightycode.mightylib.resources.svg.SVGPaint;
import io.github.mightycode.mightylib.resources.svg.SVGStyle;
import io.github.mightycode.mightylib.resources.svg.SVGTimeCondition;
import io.github.mightycode.mightylib.resources.svg.SVGTiming;
import org.joml.Matrix3x2fc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the animations of one SVG document need to be played, built once and shared by every renderer of the document
 * (immutable, without GL, readable from any thread): by animation its static begin and end times, its intermediate
 * active duration, the sync bases it feeds (id.begin, id.end: a graph whose cycles that can't advance in time are
 * broken), the key times of its values (given, or paced by distance), the measure of its motion path; by animated node
 * (a slot) its file pose and its animations by attribute in the order of the document (the SMIL sandwich), and the
 * envelopes of its animated transformations (largest scale, widened box), computed once from the extreme values. The
 * play itself (intervals, values at a time) is a {@link SVGTimelineState}, one by renderer.
 */
public final class SVGTimeline {
    // The pose of a slot: transform (6 floats, motion included), opacities, paints (4 floats, NaN for none),
    // dash offset, visibility and display (1 or 0)
    public static final int POSE_TRANSFORM = 0;
    public static final int POSE_OPACITY = 6;
    public static final int POSE_FILL_OPACITY = 7;
    public static final int POSE_STROKE_OPACITY = 8;
    public static final int POSE_FILL = 9;
    public static final int POSE_STROKE = 13;
    public static final int POSE_DASH_OFFSET = 17;
    public static final int POSE_VISIBILITY = 18;
    public static final int POSE_DISPLAY = 19;
    public static final int POSE_STRIDE = 20;

    static final ESVGAnimatedAttribute[] ATTRIBUTES = ESVGAnimatedAttribute.values();
    static final int ATTRIBUTE_COUNT = ATTRIBUTES.length;

    // An unbounded scale (accumulated forever) is capped there for the level of detail
    static final float MAX_SCALE_BOUND = 16f;
    private static final int ACCUMULATE_BOUND = 64;

    private static final SVGTimeline EMPTY = new SVGTimeline(null);

    private final SVGDocument document;
    final SVGAnimation[] animations;

    // By animation
    final float[] intermediateDurations;
    final boolean[] hasEnds;
    // True when every end time is an offset: past them, a begin makes no interval
    final boolean[] endsOnlyOffsets;
    final float[][] staticBegins;
    final float[][] staticEnds;
    // Sync bases fed by each animation: the animation fed, whether into its end times, whether from the end of this
    // one, the offset
    final int[][] edgeTargets;
    final boolean[][] edgeIntoEnds;
    final boolean[][] edgeFromEnd;
    final float[][] edgeOffsets;
    // True when a sync base reaches before the begin of this animation (id.begin-1s): fed before it begins
    final boolean[] reachesBack;
    // Key times of the points of each animation (given or paced), null for evenly spaced ones
    final float[][] times;
    // Motion along a path: its measure and the distance of each point (command ends, or key points)
    final PathMeasure[] measures;
    final float[][] pointDistances;
    private final int brokenCycles;

    // By slot (animated node)
    private final SVGNode[] slotNodes;
    private final Map<SVGNode, Integer> slotOf = new IdentityHashMap<>();
    final int[][] sandwiches;
    final float[] basePoses;
    private final float[] scaleBounds;
    private final Map<String, int[]> byId = new HashMap<>();

    /** The timeline of a document, empty (no animation) for null or a document without animations. */
    public static SVGTimeline of(SVGDocument document) {
        if (document == null || document.animations().isEmpty())
            return EMPTY;
        return new SVGTimeline(document);
    }

    private SVGTimeline(SVGDocument document) {
        this.document = document;
        List<SVGAnimation> list = document == null ? new ArrayList<>() : document.animations();
        int count = list.size();
        animations = list.toArray(new SVGAnimation[0]);
        intermediateDurations = new float[count];
        hasEnds = new boolean[count];
        endsOnlyOffsets = new boolean[count];
        staticBegins = new float[count][];
        staticEnds = new float[count][];
        times = new float[count][];
        measures = new PathMeasure[count];
        pointDistances = new float[count][];

        List<List<float[]>> edges = new ArrayList<>(count);
        for (int a = 0; a < count; a++)
            edges.add(new ArrayList<>());
        for (int a = 0; a < count; a++) {
            SVGAnimation animation = animations[a];
            SVGTiming timing = animation.timing();
            intermediateDurations[a] = SVGAnimationMath.IntermediateActiveDuration(timing);
            hasEnds[a] = !timing.ends().isEmpty();
            boolean onlyOffsets = true;
            for (SVGTimeCondition end : timing.ends())
                onlyOffsets &= end.base() == ESVGTimeBase.OFFSET;
            endsOnlyOffsets[a] = hasEnds[a] && onlyOffsets;
            staticBegins[a] = offsets(timing.begins());
            staticEnds[a] = offsets(timing.ends());
            addEdges(edges, a, timing.begins(), false);
            addEdges(edges, a, timing.ends(), true);
            prepareValues(a, animation);
            if (animation.id() != null)
                byId.merge(animation.id(), new int[]{a}, SVGTimeline::concat);
        }
        brokenCycles = breakCycles(edges);
        edgeTargets = new int[count][];
        edgeIntoEnds = new boolean[count][];
        edgeFromEnd = new boolean[count][];
        edgeOffsets = new float[count][];
        reachesBack = new boolean[count];
        for (int a = 0; a < count; a++) {
            List<float[]> from = edges.get(a);
            int n = 0;
            for (float[] edge : from)
                if (edge != null)
                    n++;
            edgeTargets[a] = new int[n];
            edgeIntoEnds[a] = new boolean[n];
            edgeFromEnd[a] = new boolean[n];
            edgeOffsets[a] = new float[n];
            int i = 0;
            for (float[] edge : from) {
                if (edge == null)
                    continue;
                edgeTargets[a][i] = (int) edge[0];
                edgeIntoEnds[a][i] = edge[1] != 0;
                edgeFromEnd[a][i] = edge[2] != 0;
                edgeOffsets[a][i] = edge[3];
                reachesBack[a] |= edge[2] == 0 && edge[3] < 0;
                i++;
            }
        }

        // Slots: the animated nodes in the order of their first animation
        List<SVGNode> nodes = new ArrayList<>();
        List<List<Integer>> bySlotAttribute = new ArrayList<>();
        for (int a = 0; a < count; a++) {
            // TODO(step 3): the attributes of the geometry are not played yet
            if (animations[a].attribute().ordinal() > ESVGAnimatedAttribute.DISPLAY.ordinal())
                continue;
            for (SVGNode node : animations[a].targets()) {
                Integer slot = slotOf.get(node);
                if (slot == null) {
                    slot = nodes.size();
                    slotOf.put(node, slot);
                    nodes.add(node);
                    for (int k = 0; k < ATTRIBUTE_COUNT; k++)
                        bySlotAttribute.add(new ArrayList<>(1));
                }
                bySlotAttribute.get(slot * ATTRIBUTE_COUNT + animations[a].attribute().ordinal()).add(a);
            }
        }
        slotNodes = nodes.toArray(new SVGNode[0]);
        sandwiches = new int[bySlotAttribute.size()][];
        for (int i = 0; i < sandwiches.length; i++) {
            List<Integer> indices = bySlotAttribute.get(i);
            sandwiches[i] = new int[indices.size()];
            for (int k = 0; k < indices.size(); k++)
                sandwiches[i][k] = indices.get(k);
        }
        basePoses = new float[slotNodes.length * POSE_STRIDE];
        scaleBounds = new float[slotNodes.length];
        for (int s = 0; s < slotNodes.length; s++) {
            BasePose(slotNodes[s], basePoses, s * POSE_STRIDE);
            scaleBounds[s] = computeScaleBound(s);
        }
    }

    private static int[] concat(int[] a, int[] b) {
        int[] result = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, result, a.length, b.length);
        return result;
    }

    private static float[] offsets(List<SVGTimeCondition> conditions) {
        float[] values = new float[conditions.size()];
        int n = 0;
        for (SVGTimeCondition condition : conditions)
            if (condition.base() == ESVGTimeBase.OFFSET)
                values[n++] = condition.offset();
        values = Arrays.copyOf(values, n);
        Arrays.sort(values);
        return values;
    }

    // An edge from the animation referred to by each sync base of a to the list (begins or ends) of a
    private void addEdges(List<List<float[]>> edges, int a, List<SVGTimeCondition> conditions, boolean intoEnds) {
        for (SVGTimeCondition condition : conditions) {
            if (condition.reference() == null)
                continue;
            int source = condition.reference().index();
            if (source < 0 || source >= animations.length || animations[source] != condition.reference())
                continue;
            edges.get(source).add(new float[]{a, intoEnds ? 1 : 0,
                    condition.base() == ESVGTimeBase.END_OF ? 1 : 0, condition.offset()});
        }
    }

    /*
     * Cycles of sync bases that can't advance in time (their offsets and the shortest durations they wait for add up
     * to 0 or less) would begin and end at the same time forever: the edge closing each one found by a depth-first
     * walk is removed. The number removed, for a WARNING of the player.
     */
    private int breakCycles(List<List<float[]>> edges) {
        int count = animations.length;
        byte[] marks = new byte[count];
        float[] depths = new float[count];
        int[] broken = new int[1];
        for (int a = 0; a < count; a++) {
            if (marks[a] == 0)
                visit(a, 0, edges, marks, depths, broken);
        }
        return broken[0];
    }

    private void visit(int a, float depth, List<List<float[]>> edges, byte[] marks, float[] depths, int[] broken) {
        marks[a] = 1;
        depths[a] = depth;
        List<float[]> from = edges.get(a);
        for (int i = 0; i < from.size(); i++) {
            float[] edge = from.get(i);
            if (edge == null)
                continue;
            int target = (int) edge[0];
            // An end waits at least for the active duration, unless an end time may cut it
            float wait = edge[2] != 0 ? (hasEnds[a] ? 0 : intermediateDurations[a]) : 0;
            float weight = edge[3] + wait;
            if (marks[target] == 1) {
                if (depth + weight - depths[target] <= 0) {
                    from.set(i, null);
                    broken[0]++;
                }
            } else if (marks[target] == 0) {
                visit(target, depth + weight, edges, marks, depths, broken);
            }
        }
        marks[a] = 2;
    }

    // Key times of the points (given, or paced) and the measure of a motion path
    private void prepareValues(int a, SVGAnimation animation) {
        if (animation.keyTimeCount() > 0) {
            float[] keys = new float[animation.keyTimeCount()];
            for (int i = 0; i < keys.length; i++)
                keys[i] = animation.keyTime(i);
            times[a] = keys;
        } else if (animation.calcMode() == ESVGCalcMode.PACED && animation.motionPath() == null) {
            times[a] = SVGAnimationMath.PacedTimes(animation);
        }
        VectorPath path = animation.motionPath();
        if (path == null)
            return;
        PathMeasure measure = new PathMeasure(path);
        measures[a] = measure;
        float length = measure.length();
        if (animation.keyPointCount() > 0) {
            float[] distances = new float[animation.keyPointCount()];
            for (int i = 0; i < distances.length; i++)
                distances[i] = animation.keyPoint(i) * length;
            pointDistances[a] = distances;
        } else {
            pointDistances[a] = CommandEnds(path, length);
        }
    }

    // The distance along the path at the end of each command, scaled to the measured length
    static float[] CommandEnds(VectorPath path, float length) {
        int count = path.commandCount();
        float[] ends = new float[count];
        double total = 0;
        float x = 0, y = 0, startX = 0, startY = 0;
        int c = 0;
        for (int i = 0; i < count; i++) {
            byte command = path.command(i);
            switch (command) {
                case VectorPath.MOVE_TO:
                    x = startX = path.coordinate(c);
                    y = startY = path.coordinate(c + 1);
                    break;
                case VectorPath.LINE_TO: {
                    float nx = path.coordinate(c), ny = path.coordinate(c + 1);
                    total += Math.hypot(nx - x, ny - y);
                    x = nx;
                    y = ny;
                    break;
                }
                case VectorPath.QUAD_TO:
                case VectorPath.CUBIC_TO: {
                    boolean cubic = command == VectorPath.CUBIC_TO;
                    float x1 = path.coordinate(c), y1 = path.coordinate(c + 1);
                    float x2 = cubic ? path.coordinate(c + 2) : x1, y2 = cubic ? path.coordinate(c + 3) : y1;
                    float ex = path.coordinate(c + (cubic ? 4 : 2)), ey = path.coordinate(c + (cubic ? 5 : 3));
                    double px = x, py = y;
                    for (int k = 1; k <= 64; k++) {
                        double t = k / 64.0, u = 1 - t, qx, qy;
                        if (cubic) {
                            qx = u * u * u * x + 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t * ex;
                            qy = u * u * u * y + 3 * u * u * t * y1 + 3 * u * t * t * y2 + t * t * t * ey;
                        } else {
                            qx = u * u * x + 2 * u * t * x1 + t * t * ex;
                            qy = u * u * y + 2 * u * t * y1 + t * t * ey;
                        }
                        total += Math.hypot(qx - px, qy - py);
                        px = qx;
                        py = qy;
                    }
                    x = ex;
                    y = ey;
                    break;
                }
                case VectorPath.CLOSE:
                    total += Math.hypot(startX - x, startY - y);
                    x = startX;
                    y = startY;
                    break;
                default:
                    break;
            }
            c += VectorPath.coordinatesOf(command);
            ends[i] = (float) total;
        }
        if (total > 0) {
            for (int i = 0; i < count; i++)
                ends[i] = (float) (ends[i] / total * length);
        }
        return ends;
    }

    // The pose of the file of a node
    static void BasePose(SVGNode node, float[] pose, int at) {
        Matrix3x2fc t = node.transform();
        SVGAnimationMath.Set(pose, at + POSE_TRANSFORM, t.m00(), t.m01(), t.m10(), t.m11(), t.m20(), t.m21());
        SVGStyle style = node.style();
        pose[at + POSE_OPACITY] = style.opacity();
        pose[at + POSE_FILL_OPACITY] = style.fillOpacity();
        pose[at + POSE_STROKE_OPACITY] = style.strokeOpacity();
        Paint(style.fill(), style.color(), pose, at + POSE_FILL);
        Paint(style.stroke(), style.color(), pose, at + POSE_STROKE);
        pose[at + POSE_DASH_OFFSET] = style.strokeDashOffset();
        pose[at + POSE_VISIBILITY] = style.visible() ? 1 : 0;
        pose[at + POSE_DISPLAY] = style.displayed() ? 1 : 0;
    }

    // A paint as 4 floats: its color, the current color, NaN for none or a gradient (not interpolated)
    private static void Paint(SVGPaint paint, int color, float[] pose, int at) {
        int rgba;
        if (paint.type() == ESVGPaintType.COLOR)
            rgba = paint.rgba();
        else if (paint.type() == ESVGPaintType.CURRENT_COLOR)
            rgba = color;
        else {
            Arrays.fill(pose, at, at + 4, Float.NaN);
            return;
        }
        pose[at] = (rgba >>> 24) / 255f;
        pose[at + 1] = ((rgba >>> 16) & 0xFF) / 255f;
        pose[at + 2] = ((rgba >>> 8) & 0xFF) / 255f;
        pose[at + 3] = (rgba & 0xFF) / 255f;
    }

    /** True when an animation of the file changes this attribute of the node. */
    public static boolean Animates(SVGNode node, ESVGAnimatedAttribute attribute) {
        for (SVGAnimation animation : node.animations()) {
            if (animation.attribute() == attribute)
                return true;
        }
        return false;
    }

    /*
     * The node whose animation of an inherited property reaches this one: itself when it animates it, else its
     * nearest ancestor that does with no node between them (this one included) declaring the property; null when
     * none. For a property that is not inherited: the node itself when it animates it.
     */
    public static SVGNode AnimatedSource(SVGNode node, ESVGAnimatedAttribute attribute) {
        for (SVGNode current = node; current != null; current = current.parent()) {
            if (Animates(current, attribute))
                return current;
            if (!attribute.inherited() || current.style().declares(attribute))
                return null;
        }
        return null;
    }

    // ---- Read by the states and the renderer ----

    public SVGDocument document() {
        return document;
    }

    public boolean isEmpty() {
        return animations.length == 0;
    }

    public int animationCount() {
        return animations.length;
    }

    public SVGAnimation animation(int index) {
        return animations[index];
    }

    /** The animations with this id (empty when none), in the order of the document. */
    public int[] animationsOf(String id) {
        int[] indices = byId.get(id);
        return indices == null ? new int[0] : indices;
    }

    /** Sync bases removed because their cycle could not advance in time. */
    public int brokenCycles() {
        return brokenCycles;
    }

    public int slotCount() {
        return slotNodes.length;
    }

    public SVGNode slotNode(int slot) {
        return slotNodes[slot];
    }

    /** The slot of an animated node, -1 for a node no animation changes. */
    public int slotOf(SVGNode node) {
        Integer slot = slotOf.get(node);
        return slot == null ? -1 : slot;
    }

    /** True when an animation of this attribute changes the slot. */
    public boolean animates(int slot, ESVGAnimatedAttribute attribute) {
        return sandwiches[slot * ATTRIBUTE_COUNT + attribute.ordinal()].length > 0;
    }

    /**
     * The largest scale the animated transformations give to the slot relative to its pose of the file (at least 1),
     * from their extreme values: the level of detail does not change at each frame.
     */
    public float scaleBound(int slot) {
        return scaleBounds[slot];
    }

    // ---- Envelopes ----

    private float computeScaleBound(int slot) {
        int[] transforms = sandwiches[slot * ATTRIBUTE_COUNT + ESVGAnimatedAttribute.TRANSFORM.ordinal()];
        if (transforms.length == 0)
            return 1f;
        Matrix3x2fc file = slotNodes[slot].transform();
        double fileScale = SVGAnimationMath.LargestScale(file.m00(), file.m01(), file.m10(), file.m11());
        double determinant = file.m00() * (double) file.m11() - file.m01() * (double) file.m10();
        double inverseScale = determinant == 0 ? 1 : fileScale / Math.abs(determinant);
        // Below the first replace: the file; each replace starts again from its own values
        double product = fileScale;
        double largest = fileScale;
        for (int a : transforms) {
            double scale = TransformScale(animations[a]);
            if (animations[a].additive())
                product *= scale;
            else
                product = Math.max(product, scale);
            largest = Math.max(largest, product);
        }
        return (float) Math.min(MAX_SCALE_BOUND, Math.max(1, largest * inverseScale));
    }

    // The largest scale an animated transformation reaches, its repetitions accumulated
    private static double TransformScale(SVGAnimation animation) {
        ESVGTransformType type = animation.transformType();
        if (type == ESVGTransformType.TRANSLATE || type == ESVGTransformType.ROTATE)
            return 1;
        double iterations = Iterations(animation);
        double largest = type == ESVGTransformType.SCALE ? 0 : 1;
        for (int v = 0; v < animation.valueCount(); v++) {
            if (type == ESVGTransformType.SCALE) {
                double sx = Math.abs(animation.value(v, 0)) * iterations;
                double sy = Math.abs(animation.value(v, 1)) * iterations;
                largest = Math.max(largest, Math.max(sx, sy));
            } else {
                double angle = Math.min(Math.abs(animation.value(v, 0)) * iterations, 89);
                double tan = Math.tan(Math.toRadians(angle));
                largest = Math.max(largest, SVGAnimationMath.LargestScale(1, 0, tan, 1));
            }
        }
        return Math.max(largest, 1);
    }

    // The repetitions an accumulating animation adds up to (bounded), 1 for the others
    private static double Iterations(SVGAnimation animation) {
        if (!animation.accumulate())
            return 1;
        float duration = animation.timing().duration();
        float active = SVGAnimationMath.IntermediateActiveDuration(animation.timing());
        if (Float.isInfinite(duration) || Float.isInfinite(active))
            return ACCUMULATE_BOUND;
        return Math.min(ACCUMULATE_BOUND, Math.ceil(active / duration));
    }

    /**
     * Widens a box of the slot in the space of its parent (box: min x, min y, max x, max y, the box of the node in
     * its pose of the file) to hold every pose its animated transformations and motions may give it: written into
     * out. Conservative, from the extreme values (a rotation sweeps a whole turn); for the culling of the renderer.
     */
    public void widen(int slot, float[] box, float[] out) {
        System.arraycopy(box, 0, out, 0, 4);
        int[] transforms = sandwiches[slot * ATTRIBUTE_COUNT + ESVGAnimatedAttribute.TRANSFORM.ordinal()];
        int[] motions = sandwiches[slot * ATTRIBUTE_COUNT + ESVGAnimatedAttribute.MOTION.ordinal()];
        if (transforms.length == 0 && motions.length == 0)
            return;
        float[] m = new float[6];
        float[] nodeBox = new float[4];
        Matrix3x2fc file = slotNodes[slot].transform();
        SVGAnimationMath.Set(m, 0, file.m00(), file.m01(), file.m10(), file.m11(), file.m20(), file.m21());
        float[] inverse = new float[6];
        if (!Invert(m, inverse)) {
            Union(out, InfiniteBox());
            return;
        }
        // The box in the space of the node, then each chain: from the file, and from each replace
        TransformBox(inverse, box, nodeBox);
        float[] current = new float[4];
        float[] chain = new float[4];
        for (int start = -1; start < transforms.length; start++) {
            if (start >= 0 && animations[transforms[start]].additive())
                continue;
            System.arraycopy(nodeBox, 0, chain, 0, 4);
            // Applied from the last transformation to the first (L · M1 · M2: M2 first), down to the start
            for (int k = transforms.length - 1; k > start; k--) {
                if (!animations[transforms[k]].additive())
                    continue;
                HullOfTransform(animations[transforms[k]], chain, current);
                System.arraycopy(current, 0, chain, 0, 4);
            }
            if (start < 0) {
                TransformBox(m, chain, current);
            } else {
                HullOfTransform(animations[transforms[start]], chain, current);
                // An inactive replace leaves the file: its hull holds the box of the file too
                Union(current, box);
            }
            Union(out, current);
        }
        if (motions.length > 0) {
            float[] moved = new float[4];
            System.arraycopy(out, 0, moved, 0, 4);
            for (int a : motions) {
                HullOfMotion(a, moved, current);
                Union(moved, current);
            }
            Union(out, moved);
        }
    }

    // The hull of a box under every value of a transformation, and under the identity (inactive)
    private static void HullOfTransform(SVGAnimation animation, float[] box, float[] out) {
        System.arraycopy(box, 0, out, 0, 4);
        if (animation.transformType() == ESVGTransformType.ROTATE) {
            // Any angle: the circle around each center that holds the box
            for (int v = 0; v < animation.valueCount(); v++)
                Union(out, CircleBox(box, animation.value(v, 1), animation.value(v, 2)));
            return;
        }
        double iterations = Iterations(animation);
        float[] m = new float[6];
        float[] moved = new float[4];
        for (int v = 0; v < animation.valueCount(); v++) {
            for (int k = 1; k <= (iterations > 1 ? 2 : 1); k++) {
                float factor = k == 1 ? 1 : (float) iterations;
                float p0 = animation.value(v, 0) * factor, p1 = animation.value(v, 1) * factor;
                if (animation.transformType() == ESVGTransformType.SKEW_X
                        || animation.transformType() == ESVGTransformType.SKEW_Y)
                    p0 = Math.max(-89, Math.min(89, p0));
                SVGAnimationMath.Transform(animation.transformType(), p0, p1, 0, m, 0);
                TransformBox(m, box, moved);
                Union(out, moved);
            }
        }
    }

    // The hull of a box (space of the parent) moved along a motion, turned as it turns, and not moved (inactive)
    private void HullOfMotion(int a, float[] box, float[] out) {
        SVGAnimation animation = animations[a];
        float minX, minY, maxX, maxY;
        if (animation.motionPath() != null) {
            VectorPath path = animation.motionPath();
            minX = path.minX();
            minY = path.minY();
            maxX = path.maxX();
            maxY = path.maxY();
        } else {
            minX = minY = Float.POSITIVE_INFINITY;
            maxX = maxY = Float.NEGATIVE_INFINITY;
            for (int v = 0; v < animation.valueCount(); v++) {
                minX = Math.min(minX, animation.value(v, 0));
                maxX = Math.max(maxX, animation.value(v, 0));
                minY = Math.min(minY, animation.value(v, 1));
                maxY = Math.max(maxY, animation.value(v, 1));
            }
            // A to motion starts from the motion below it (none: the origin)
            minX = Math.min(minX, 0);
            minY = Math.min(minY, 0);
            maxX = Math.max(maxX, 0);
            maxY = Math.max(maxY, 0);
        }
        float iterations = (float) Iterations(animation);
        if (iterations > 1) {
            minX = Math.min(minX, minX * iterations);
            minY = Math.min(minY, minY * iterations);
            maxX = Math.max(maxX, maxX * iterations);
            maxY = Math.max(maxY, maxY * iterations);
        }
        float[] turned = new float[4];
        if (animation.motionRotate() == ESVGMotionRotate.ANGLE) {
            float[] m = new float[6];
            SVGAnimationMath.Transform(ESVGTransformType.ROTATE, animation.motionAngle(), 0, 0, m, 0);
            TransformBox(m, box, turned);
        } else {
            System.arraycopy(CircleBox(box, 0, 0), 0, turned, 0, 4);
        }
        out[0] = turned[0] + minX;
        out[1] = turned[1] + minY;
        out[2] = turned[2] + maxX;
        out[3] = turned[3] + maxY;
        Union(out, box);
    }

    private static float[] CircleBox(float[] box, float cx, float cy) {
        double radius = 0;
        for (int corner = 0; corner < 4; corner++) {
            float x = (corner & 1) == 0 ? box[0] : box[2];
            float y = (corner & 2) == 0 ? box[1] : box[3];
            radius = Math.max(radius, Math.hypot(x - cx, y - cy));
        }
        float r = (float) radius;
        return new float[]{cx - r, cy - r, cx + r, cy + r};
    }

    private static float[] InfiniteBox() {
        return new float[]{-Float.MAX_VALUE, -Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
    }

    static void TransformBox(float[] m, float[] box, float[] out) {
        out[0] = out[1] = Float.POSITIVE_INFINITY;
        out[2] = out[3] = Float.NEGATIVE_INFINITY;
        for (int corner = 0; corner < 4; corner++) {
            float x = (corner & 1) == 0 ? box[0] : box[2];
            float y = (corner & 2) == 0 ? box[1] : box[3];
            float tx = m[0] * x + m[2] * y + m[4], ty = m[1] * x + m[3] * y + m[5];
            out[0] = Math.min(out[0], tx);
            out[1] = Math.min(out[1], ty);
            out[2] = Math.max(out[2], tx);
            out[3] = Math.max(out[3], ty);
        }
    }

    static void Union(float[] box, float[] other) {
        box[0] = Math.min(box[0], other[0]);
        box[1] = Math.min(box[1], other[1]);
        box[2] = Math.max(box[2], other[2]);
        box[3] = Math.max(box[3], other[3]);
    }

    static boolean Invert(float[] m, float[] out) {
        float determinant = m[0] * m[3] - m[1] * m[2];
        if (determinant == 0 || !Float.isFinite(determinant))
            return false;
        float inverse = 1f / determinant;
        out[0] = m[3] * inverse;
        out[1] = -m[1] * inverse;
        out[2] = -m[2] * inverse;
        out[3] = m[0] * inverse;
        out[4] = -(out[0] * m[4] + out[2] * m[5]);
        out[5] = -(out[1] * m[4] + out[3] * m[5]);
        return true;
    }

    /** A new play of this timeline, at no time yet (the first advance resolves it). */
    public SVGTimelineState newState() {
        return new SVGTimelineState(this);
    }
}
