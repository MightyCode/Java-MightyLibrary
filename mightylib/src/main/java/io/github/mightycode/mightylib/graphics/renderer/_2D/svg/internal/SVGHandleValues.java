package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import java.util.Arrays;

/*
 * The values of the handles of a renderer that are not as the file has them, by id in the order of the ids: part of
 * the key of a shared image (SVGTextureImage.Key), compared by value, so that two renderers whose handles hold the same
 * values draw the same image. Written by SVGElementStates (begin, then the values of each handle, end); copy gives an
 * immutable snapshot for a key kept by the cache. Main thread.
 */
public final class SVGHandleValues {
    private String[] ids = new String[4];
    // Where the values of each handle start in values, then the end of the last one
    private int[] starts = new int[5];
    private float[] values = new float[32];
    private int count;
    private int valueCount;
    private int hash;
    private boolean writing;

    // Starts a new signature: the previous values dropped
    public void begin() {
        count = 0;
        valueCount = 0;
        hash = 0;
        writing = true;
    }

    // The values of the handle of this id follow (ids in increasing order)
    public void handle(String id) {
        if (!writing)
            throw new IllegalStateException("handle outside of begin and end");
        if (count > 0 && ids[count - 1].compareTo(id) >= 0)
            throw new IllegalArgumentException("The handles in the increasing order of their ids: " + id + " after "
                    + ids[count - 1]);
        if (count == ids.length) {
            ids = Arrays.copyOf(ids, count * 2);
            starts = Arrays.copyOf(starts, count * 2 + 1);
        }
        ids[count] = id;
        starts[count] = valueCount;
        ++count;
    }

    public void value(float value) {
        if (!writing || count == 0)
            throw new IllegalStateException("value outside of a handle");
        if (valueCount == values.length)
            values = Arrays.copyOf(values, valueCount * 2);
        values[valueCount++] = value;
    }

    public void end() {
        writing = false;
        starts[count] = valueCount;
        int h = 1;
        for (int i = 0; i < count; ++i)
            h = 31 * h + ids[i].hashCode();
        for (int i = 0; i < valueCount; ++i)
            h = 31 * h + Float.floatToIntBits(values[i]);
        hash = h;
    }

    // No handle away from the file: the key of the image of the file
    public boolean isEmpty() {
        return count == 0;
    }

    public int count() {
        return count;
    }

    // An immutable snapshot (the arrays at their size)
    public SVGHandleValues copy() {
        if (writing)
            throw new IllegalStateException("copy before end");
        SVGHandleValues copy = new SVGHandleValues();
        copy.ids = Arrays.copyOf(ids, count);
        copy.starts = Arrays.copyOf(starts, count + 1);
        copy.values = Arrays.copyOf(values, valueCount);
        copy.count = count;
        copy.valueCount = valueCount;
        copy.hash = hash;
        return copy;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other)
            return true;
        if (!(other instanceof SVGHandleValues))
            return false;
        SVGHandleValues values = (SVGHandleValues) other;
        if (count != values.count || valueCount != values.valueCount || hash != values.hash)
            return false;
        for (int i = 0; i < count; ++i) {
            if (!ids[i].equals(values.ids[i]) || starts[i] != values.starts[i])
                return false;
        }
        for (int i = 0; i < valueCount; ++i) {
            // Bits: -0 and 0, and NaNs, as written
            if (Float.floatToIntBits(this.values[i]) != Float.floatToIntBits(values.values[i]))
                return false;
        }
        return true;
    }

    @Override
    public int hashCode() {
        return hash;
    }

    @Override
    public String toString() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < count; ++i) {
            text.append(i == 0 ? "" : ", ").append('#').append(ids[i]).append(' ')
                    .append(starts[i + 1] - starts[i]).append(" values");
        }
        return text.toString();
    }
}
