package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.graphics.path.VectorPath;
import io.github.mightycode.mightylib.resources.svg.ESVGBasicShape;
import io.github.mightycode.mightylib.resources.svg.SVGBasicShape;

import java.util.Arrays;

/*
 * What the handles of one renderer change in the geometry of its elements, beyond what the table of a draw holds
 * (SVGElementStates fills it at each composition, the instance geometry reads it): the elements that need their own
 * geometry ("instance" elements), the trim that cuts their stroke (the node of the table whose handle sets it, its
 * fractions as given and its mode) and their dash offset; and what the animations of the file change in it: the width
 * and the dashes of their stroke, the lengths of their basic shape or their path (arrays of the play of the renderer,
 * read at the build that follows the composition). Main thread; flat arrays grown with the geometry, nothing allocated
 * per frame.
 *
 * The key of the composition: every value an instance geometry is built from, element by element, plus the values the
 * composer adds (key); version increases only when the key differs from the one of the composition before, so a
 * composition that gives the same values (a moved node that no clip watches, a setter given the same value) rebuilds
 * nothing.
 */
public final class SVGInstanceOverrides {
    private int elementCount;
    private boolean[] instance = new boolean[0];
    private int instanceCount;
    private int[] trimNodes = new int[0];
    // Start, end, offset by element
    private float[] trims = new float[0];
    private boolean[] trimEach = new boolean[0];
    private boolean[] dashSet = new boolean[0];
    private float[] dashOffsets = new float[0];
    // Animated: stroke width (NaN: the file's); dashes (count -1: the file's); lengths of the basic shape (kind null:
    // the file's) read in an array at an offset; path (commands null: the file's)
    private float[] widths = new float[0];
    private float[][] dashArrays = new float[0][];
    private int[] dashCounts = new int[0];
    private ESVGBasicShape[] shapeKinds = new ESVGBasicShape[0];
    private float[][] shapeValues = new float[0][];
    private int[] shapeValueStarts = new int[0];
    private byte[][] pathCommands = new byte[0][];
    private float[][] pathCoordinates = new float[0][];
    private boolean animatedGeometry;

    // By node of the table: P · T · P^-1 of its handle, 6 floats (a clip path or a shape of one: its T alone)
    private float[] nodeLocals = new float[0];
    private int nodeCount;

    private int[] keys = new int[64];
    private int keyCount;
    private int[] previousKeys = new int[64];
    private int previousKeyCount = -1;
    private int version;

    // Starts a composition of a geometry of elementCount elements: nothing overridden
    public void begin(int elementCount) {
        this.elementCount = elementCount;
        if (instance.length < elementCount) {
            int capacity = Math.max(elementCount, instance.length * 2);
            instance = new boolean[capacity];
            trimNodes = new int[capacity];
            trims = new float[capacity * 3];
            trimEach = new boolean[capacity];
            dashSet = new boolean[capacity];
            dashOffsets = new float[capacity];
            widths = new float[capacity];
            dashArrays = new float[capacity][];
            dashCounts = new int[capacity];
            shapeKinds = new ESVGBasicShape[capacity];
            shapeValues = new float[capacity][];
            shapeValueStarts = new int[capacity];
            pathCommands = new byte[capacity][];
            pathCoordinates = new float[capacity][];
            animatedGeometry = true;
        }
        Arrays.fill(instance, 0, elementCount, false);
        Arrays.fill(trimNodes, 0, elementCount, -1);
        Arrays.fill(dashSet, 0, elementCount, false);
        if (animatedGeometry) {
            Arrays.fill(widths, 0, elementCount, Float.NaN);
            Arrays.fill(dashCounts, 0, elementCount, -1);
            Arrays.fill(dashArrays, 0, elementCount, null);
            Arrays.fill(shapeKinds, 0, elementCount, null);
            Arrays.fill(shapeValues, 0, elementCount, null);
            Arrays.fill(pathCommands, 0, elementCount, null);
            Arrays.fill(pathCoordinates, 0, elementCount, null);
            animatedGeometry = false;
        }
        instanceCount = 0;
        keyCount = 0;
        nodeCount = 0;
    }

    // The transformations of the handles of the nodes (m00, m01, m10, m11, m20, m21 by node), copied
    public void setNodeLocals(float[] locals, int count) {
        if (nodeLocals.length < count * 6)
            nodeLocals = new float[Math.max(count * 6, nodeLocals.length * 2)];
        System.arraycopy(locals, 0, nodeLocals, 0, count * 6);
        nodeCount = count;
    }

    // The element needs its own geometry
    public void markInstance(int element) {
        if (!instance[element]) {
            instance[element] = true;
            ++instanceCount;
        }
    }

    // The trim of the stroke of the element, set by the handle of a node of the table
    public void setTrim(int element, int node, float start, float end, float offset, boolean each) {
        trimNodes[element] = node;
        trims[element * 3] = start;
        trims[element * 3 + 1] = end;
        trims[element * 3 + 2] = offset;
        trimEach[element] = each;
    }

    // The dash offset of the stroke of the element, in the units of its shape
    public void setDashOffset(int element, float offset) {
        dashSet[element] = true;
        dashOffsets[element] = offset;
    }

    // The animated width of the stroke of the element, in the units of its shape
    public void setStrokeWidth(int element, float width) {
        widths[element] = width;
        animatedGeometry = true;
    }

    // The animated dashes of the stroke of the element: the first count lengths (even; 0: no dashes) of an array read
    // at the build
    public void setDashes(int element, float[] dashes, int count) {
        dashArrays[element] = dashes;
        dashCounts[element] = count;
        animatedGeometry = true;
    }

    // The animated lengths of the basic shape of the element: SVGBasicShape.VALUE_COUNT floats read at the build in
    // values from start
    public void setShapeValues(int element, ESVGBasicShape kind, float[] values, int start) {
        shapeKinds[element] = kind;
        shapeValues[element] = values;
        shapeValueStarts[element] = start;
        animatedGeometry = true;
    }

    // The animated path of the element: all of commands, their coordinates read at the build
    public void setPath(int element, byte[] commands, float[] coordinates) {
        pathCommands[element] = commands;
        pathCoordinates[element] = coordinates;
        animatedGeometry = true;
    }

    // A value the instance geometry of the elements depends on, beyond the trims and dash offsets
    public void key(float value) {
        key(Float.floatToIntBits(value));
    }

    public void key(int value) {
        if (keyCount == keys.length)
            keys = Arrays.copyOf(keys, keys.length * 2);
        keys[keyCount++] = value;
    }

    // Ends the composition: the version increases when the key changed
    public void end() {
        for (int e = 0; e < elementCount; ++e) {
            if (!instance[e])
                continue;
            key(e);
            key(trimNodes[e]);
            if (trimNodes[e] >= 0) {
                key(trims[e * 3]);
                key(trims[e * 3 + 1]);
                key(trims[e * 3 + 2]);
                key(trimEach[e] ? 1 : 0);
            }
            key(dashSet[e] ? 1 : 0);
            if (dashSet[e])
                key(dashOffsets[e]);
            key(widths[e]);
            key(dashCounts[e]);
            for (int k = 0; k < dashCounts[e]; ++k)
                key(dashArrays[e][k]);
            if (shapeKinds[e] != null) {
                key(shapeKinds[e].ordinal());
                for (int k = 0; k < SVGBasicShape.VALUE_COUNT; ++k)
                    key(shapeValues[e][shapeValueStarts[e] + k]);
            }
            if (pathCommands[e] != null) {
                key(System.identityHashCode(pathCommands[e]));
                int coordinates = CoordinateCount(pathCommands[e]);
                for (int k = 0; k < coordinates; ++k)
                    key(pathCoordinates[e][k]);
            }
        }
        if (keyCount != previousKeyCount || !Arrays.equals(keys, 0, keyCount, previousKeys, 0, keyCount))
            ++version;
        int[] swap = previousKeys;
        previousKeys = keys;
        keys = swap;
        previousKeyCount = keyCount;
    }

    // Increased when what an instance geometry is built from changed
    public int version() {
        return version;
    }

    public int elementCount() {
        return elementCount;
    }

    public boolean isInstance(int element) {
        return instance[element];
    }

    // The number of instance elements
    public int instanceCount() {
        return instanceCount;
    }

    // The node of the table whose handle trims the stroke of the element, -1 when none
    public int trimNode(int element) {
        return trimNodes[element];
    }

    // The fractions as the handle gives them (PolylineTrim clamps and swaps them)
    public float trimStart(int element) {
        return trims[element * 3];
    }

    public float trimEnd(int element) {
        return trims[element * 3 + 1];
    }

    public float trimOffset(int element) {
        return trims[element * 3 + 2];
    }

    // True for ESVGTrimMode.EACH: each stroke cut at the same fractions of its own length
    public boolean trimEach(int element) {
        return trimEach[element];
    }

    public boolean dashOffsetSet(int element) {
        return dashSet[element];
    }

    public float dashOffset(int element) {
        return dashOffsets[element];
    }

    // The animated stroke width of the element, NaN when no animation gives one
    public float strokeWidth(int element) {
        return widths[element];
    }

    // The number of animated dash lengths of the element (0: no dashes), -1 when no animation gives any
    public int dashCount(int element) {
        return dashCounts[element];
    }

    public float[] dashes(int element) {
        return dashArrays[element];
    }

    // The kind of the basic shape whose animated lengths make the path of the element, null when none are
    public ESVGBasicShape shapeKind(int element) {
        return shapeKinds[element];
    }

    public float[] shapeValues(int element) {
        return shapeValues[element];
    }

    public int shapeValueStart(int element) {
        return shapeValueStarts[element];
    }

    // The commands of the animated path of the element, null when no animation gives one
    public byte[] pathCommands(int element) {
        return pathCommands[element];
    }

    public float[] pathCoordinates(int element) {
        return pathCoordinates[element];
    }

    // The coordinates the commands of a path read
    public static int CoordinateCount(byte[] commands) {
        int count = 0;
        for (byte command : commands)
            count += VectorPath.coordinatesOf(command);
        return count;
    }

    // The nodes whose matrices were given (0 when no clip path is used)
    public int nodeCount() {
        return nodeCount;
    }

    // P · T · P^-1 of the handle of each node (a clip path or a shape of one: its T alone), 6 floats by node
    public float[] nodeLocals() {
        return nodeLocals;
    }

    /*
     * The transformation of node relative to holder (holder an ancestor of node in the table or node itself, -1: the
     * root), the product of the locals from below holder down to node, written at out[at] (6 floats)
     */
    public void relative(SVGGeometry geometry, int holder, int node, float[] out, int at) {
        out[at] = 1f;
        out[at + 1] = 0f;
        out[at + 2] = 0f;
        out[at + 3] = 1f;
        out[at + 4] = 0f;
        out[at + 5] = 0f;
        for (int n = node; n >= 0 && n != holder; n = geometry.node(n).parent()) {
            // out = L(n) · out
            int l = n * 6;
            float a = nodeLocals[l], b = nodeLocals[l + 1], c = nodeLocals[l + 2], d = nodeLocals[l + 3];
            float e = nodeLocals[l + 4], f = nodeLocals[l + 5];
            float m00 = out[at], m01 = out[at + 1], m10 = out[at + 2], m11 = out[at + 3];
            float m20 = out[at + 4], m21 = out[at + 5];
            out[at] = a * m00 + c * m01;
            out[at + 1] = b * m00 + d * m01;
            out[at + 2] = a * m10 + c * m11;
            out[at + 3] = b * m10 + d * m11;
            out[at + 4] = a * m20 + c * m21 + e;
            out[at + 5] = b * m20 + d * m21 + f;
        }
    }

    // The span of a trim once clamped into [0, 1] and swapped: under 1 the stroke loses a part
    public static float TrimSpan(float start, float end) {
        float from = Math.min(Math.max(start, 0f), 1f), to = Math.min(Math.max(end, 0f), 1f);
        return Math.abs(to - from);
    }
}
