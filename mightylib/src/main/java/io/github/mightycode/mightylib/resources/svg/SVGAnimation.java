package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.graphics.path.VectorPath;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Immutable animation of an SVG file (SMIL: {@code <animate>}, {@code <set>}, {@code <animateTransform>},
 * {@code <animateMotion>}), its values already read into numbers: what it changes, on which nodes, when and how. The
 * same object for the original of its target and its copies made by {@code <use>} (each copy is animated as the
 * original). Played by a renderer, never by the tree, which keeps the pose of the file.
 */
public final class SVGAnimation {
    private final ESVGAnimationType type;
    private final String id;
    private final ESVGAnimatedAttribute attribute;
    private final SVGTiming timing;
    private final ESVGValueMode valueMode;
    private final float[] values;
    // Start of each value in values, and their end, for a list of any length (stroke-dasharray); null otherwise
    private final int[] valueStarts;
    // The values of a path attribute, null otherwise
    private final VectorPath[] paths;
    private final ESVGTransformType transformType;
    private final ESVGCalcMode calcMode;
    private final float[] keyTimes;
    private final float[] keySplines;
    private final float[] keyPoints;
    private final boolean additive;
    private final boolean accumulate;
    private final VectorPath motionPath;
    private final ESVGMotionRotate motionRotate;
    private final float motionAngle;
    // Set once by the tree builder, before the document is published
    private List<SVGNode> targets = Collections.emptyList();
    private List<SVGGradient> gradients = Collections.emptyList();
    private int stop = -1;
    private int index;

    SVGAnimation(ESVGAnimationType type, String id, ESVGAnimatedAttribute attribute, SVGTiming timing,
                 ESVGValueMode valueMode, float[] values, int[] valueStarts, VectorPath[] paths,
                 ESVGTransformType transformType, ESVGCalcMode calcMode,
                 float[] keyTimes, float[] keySplines, float[] keyPoints, boolean additive, boolean accumulate,
                 VectorPath motionPath, ESVGMotionRotate motionRotate, float motionAngle) {
        this.type = type;
        this.id = id;
        this.attribute = attribute;
        this.timing = timing;
        this.valueMode = valueMode;
        this.values = values;
        this.valueStarts = valueStarts;
        this.paths = paths;
        this.transformType = transformType;
        this.calcMode = calcMode;
        this.keyTimes = keyTimes;
        this.keySplines = keySplines;
        this.keyPoints = keyPoints;
        this.additive = additive;
        this.accumulate = accumulate;
        this.motionPath = motionPath;
        this.motionRotate = motionRotate;
        this.motionAngle = motionAngle;
    }

    void setTargets(List<SVGNode> targets, int index) {
        this.targets = Collections.unmodifiableList(targets);
        this.index = index;
    }

    void setGradientTargets(List<SVGGradient> gradients, int stop, int index) {
        this.gradients = Collections.unmodifiableList(gradients);
        this.stop = stop;
        this.index = index;
    }

    public ESVGAnimationType type() {
        return type;
    }

    /** The {@code id} of the animation element, null when none. */
    public String id() {
        return id;
    }

    public ESVGAnimatedAttribute attribute() {
        return attribute;
    }

    /**
     * The nodes animated (unmodifiable): those of the target element (its {@code href}, else the parent of the
     * animation), the original first when it is drawn where it is, then its copies made by {@code <use>}. Empty for
     * an animation of a gradient or of one of its stops ({@link #gradients()}), never otherwise.
     */
    public List<SVGNode> targets() {
        return targets;
    }

    /**
     * The gradients animated (unmodifiable), empty for an animation of nodes: the gradient of the target element (or
     * of the target stop) and those that take the animated attribute, or their stops, from it through {@code href}.
     */
    public List<SVGGradient> gradients() {
        return gradients;
    }

    /** The stop animated in each of {@link #gradients()}, -1 when the animation is not one of a stop. */
    public int stop() {
        return stop;
    }

    /** Place of this animation in {@link SVGDocument#animations()}. */
    public int index() {
        return index;
    }

    public SVGTiming timing() {
        return timing;
    }

    public ESVGValueMode valueMode() {
        return valueMode;
    }

    /**
     * Number of values: at least 1, except for a motion along a path given by {@code path} or {@code <mpath>} (0).
     * Each one of {@link ESVGAnimatedAttribute#stride()} floats, of {@link #valueLength(int)} for a list of dashes,
     * or a path ({@link #pathValue(int)}).
     */
    public int valueCount() {
        if (paths != null)
            return paths.length;
        if (valueStarts != null)
            return valueStarts.length - 1;
        return values.length / attribute.stride();
    }

    /** Number of floats of a value: the stride of the attribute, the length of the list for dashes, 0 for a path. */
    public int valueLength(int value) {
        if (paths != null)
            return 0;
        return valueStarts != null ? valueStarts[value + 1] - valueStarts[value] : attribute.stride();
    }

    /** Value {@code value} of an animation of {@link ESVGAnimatedAttribute#PATH}, null for the other attributes. */
    public VectorPath pathValue(int value) {
        return paths == null ? null : paths[value];
    }

    /**
     * Float {@code component} of value {@code value} (meaning by {@link ESVGAnimatedAttribute} and, for a
     * transformation, by {@link #transformType()}); lengths in user units of the target, angles in degrees.
     */
    public float value(int value, int component) {
        return values[(valueStarts != null ? valueStarts[value] : value * attribute.stride()) + component];
    }

    /** The transformation of an {@code <animateTransform>}, null for the other types. */
    public ESVGTransformType transformType() {
        return transformType;
    }

    public ESVGCalcMode calcMode() {
        return calcMode;
    }

    /** Number of {@code keyTimes}: 0 when not given, else {@link #valueCount()} (or the points of the path). */
    public int keyTimeCount() {
        return keyTimes.length;
    }

    /** Key time i, a fraction of the simple duration, increasing from 0. */
    public float keyTime(int i) {
        return keyTimes[i];
    }

    /** Number of {@code keySplines} curves (one by interval of a {@link ESVGCalcMode#SPLINE}), 0 otherwise. */
    public int keySplineCount() {
        return keySplines.length / 4;
    }

    /** Control point coordinate k (x1, y1, x2, y2) of the curve of interval i, from 0 to 1. */
    public float keySpline(int i, int k) {
        return keySplines[i * 4 + k];
    }

    /** Number of {@code keyPoints} of an {@code <animateMotion>}: 0 when not given, else {@link #keyTimeCount()}. */
    public int keyPointCount() {
        return keyPoints.length;
    }

    /** Key point i: a fraction of the length of the path, from 0 to 1. */
    public float keyPoint(int i) {
        return keyPoints[i];
    }

    /** True for {@code additive="sum"}: added to the value below; false ({@code replace}) by default. */
    public boolean additive() {
        return additive;
    }

    /** True for {@code accumulate="sum"}: each repetition starts from the last value of the previous one. */
    public boolean accumulate() {
        return accumulate;
    }

    /**
     * The path of an {@code <animateMotion>} ({@code <mpath>}, else {@code path}, else the polyline of its values when
     * it has {@code keyPoints}) in user units of the target, null when it moves between the points of its values.
     */
    public VectorPath motionPath() {
        return motionPath;
    }

    public ESVGMotionRotate motionRotate() {
        return motionRotate;
    }

    /** Angle in degrees of a {@link ESVGMotionRotate#ANGLE} rotation, 0 by default. */
    public float motionAngle() {
        return motionAngle;
    }

    long estimatedBytes() {
        long bytes = 160L + values.length * 4L + keyTimes.length * 4L + keySplines.length * 4L
                + keyPoints.length * 4L + targets.size() * 8L + gradients.size() * 8L;
        if (valueStarts != null)
            bytes += valueStarts.length * 4L;
        if (paths != null) {
            for (VectorPath path : paths)
                bytes += 64L + path.commandCount() + path.coordinateCount() * 4L;
        }
        if (motionPath != null)
            bytes += motionPath.commandCount() + motionPath.coordinateCount() * 4L;
        return bytes;
    }

    long coordinateCount() {
        long count = values.length + keyTimes.length + keySplines.length + keyPoints.length
                + (motionPath == null ? 0 : motionPath.coordinateCount());
        if (paths != null) {
            for (VectorPath path : paths)
                count += path.coordinateCount();
        }
        return count;
    }

    /** "animate #id opacity: values 3, dur 1s..." on one line. */
    @Override
    public String toString() {
        StringBuilder builder = new StringBuilder(type.name().toLowerCase(Locale.ROOT));
        if (id != null)
            builder.append(" #").append(id);
        builder.append(' ').append(attribute.name().toLowerCase(Locale.ROOT));
        if (transformType != null)
            builder.append(' ').append(transformType.name().toLowerCase(Locale.ROOT));
        builder.append(": ").append(valueMode.name().toLowerCase(Locale.ROOT)).append(' ')
                .append(paths != null ? paths.length + " paths" : Arrays.toString(values)).append("; ")
                .append(timing);
        if (calcMode != ESVGCalcMode.LINEAR)
            builder.append("; calcMode ").append(calcMode.name().toLowerCase(Locale.ROOT));
        if (additive)
            builder.append("; additive sum");
        if (accumulate)
            builder.append("; accumulate sum");
        return builder.toString();
    }
}
