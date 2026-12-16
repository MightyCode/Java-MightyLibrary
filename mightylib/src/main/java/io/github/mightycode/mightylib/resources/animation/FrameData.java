package io.github.mightycode.mightylib.resources.animation;

import org.joml.Vector2i;
import org.joml.Vector4i;

/**
 * A frame of a clip, immutable: its rectangle in the texture, its origin, its duration, its named points and boxes and
 * its events. Built by {@link AnimationClip.Builder}.
 * <p>
 * Pixels of the image: the origin from the top left corner of the frame, the points and boxes from the origin, y
 * downwards like the sheet. A point or a box is read by its index in the clip ({@link AnimationClip#pointIndex}): a
 * frame may not have every point of its clip ({@link #hasPoint}).
 */
public final class FrameData {
    private final Vector4i rectangle;
    private final Vector2i origin;
    private final float duration;
    // x, y of each point of the clip, by index; hasPoints[index] false when this frame has not that point
    private final int[] points;
    private final boolean[] hasPoints;
    // x, y, width, height of each box of the clip, by index
    private final int[] boxes;
    private final boolean[] hasBoxes;
    private final String[] events;

    FrameData(Vector4i rectangle, Vector2i origin, float duration, int[] points, boolean[] hasPoints, int[] boxes,
              boolean[] hasBoxes, String[] events) {
        this.rectangle = rectangle;
        this.origin = origin;
        this.duration = duration;
        this.points = points;
        this.hasPoints = hasPoints;
        this.boxes = boxes;
        this.hasBoxes = hasBoxes;
        this.events = events;
    }

    /** x, y, width, height of the frame in the texture, pixels; never changed (read only). */
    public Vector4i getFramePositionReference() {
        return rectangle;
    }

    public int width() {
        return rectangle.z;
    }

    public int height() {
        return rectangle.w;
    }

    /** The origin, pixels from the top left corner of the frame: placed at the position of the renderer. Read only. */
    public Vector2i getOriginReference() {
        return origin;
    }

    /** Seconds, &gt; 0. */
    public float duration() {
        return duration;
    }

    /** True if this frame has the point of this index of its clip (false for an index out of the clip). */
    public boolean hasPoint(int index) {
        return index >= 0 && index < hasPoints.length && hasPoints[index];
    }

    /** x of the point of this index, pixels from the origin; 0 if the frame has not that point. */
    public int pointX(int index) {
        return hasPoint(index) ? points[2 * index] : 0;
    }

    /** y of the point of this index, pixels from the origin (downwards); 0 if the frame has not that point. */
    public int pointY(int index) {
        return hasPoint(index) ? points[2 * index + 1] : 0;
    }

    /** True if this frame has the box of this index of its clip (false for an index out of the clip). */
    public boolean hasBox(int index) {
        return index >= 0 && index < hasBoxes.length && hasBoxes[index];
    }

    /**
     * The box of this index written in out: x, y of its top left corner from the origin, width, height, pixels; out
     * unchanged if the frame has not that box.
     * @return out
     */
    public Vector4i box(int index, Vector4i out) {
        if (hasBox(index))
            out.set(boxes[4 * index], boxes[4 * index + 1], boxes[4 * index + 2], boxes[4 * index + 3]);

        return out;
    }

    /** Number of events of the frame, sent when it is entered. */
    public int eventCount() {
        return events.length;
    }

    /** The event of this index (from 0): an interned name. */
    public String event(int index) {
        return events[index];
    }
}
