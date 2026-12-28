package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import org.joml.Vector2f;
import org.joml.Vector2fc;

/**
 * A rectangle that stops the light of the lights with shadows of a lighting (Lighting2D.addOccluder): a door, a crate,
 * a moving platform. Centered on its position, its size in world units, along the axes of the world unless turned
 * (setRotation); another shape is drawn by an IOcclusionDrawer. Its anchor, when it has one, gives its center once per
 * drawing of the occlusion image. Main thread.
 */
public final class Occluder2D {
    private final Vector2f position = new Vector2f();
    private float width;
    private float height;
    private float rotation;
    private boolean enabled = true;
    private IOccluderAnchor2D anchor;
    // The occluders of the lighting it is in, null when none
    private OccluderList list;
    private final Vector2f drawnPosition = new Vector2f();

    /** An occluder of width x height world units, centered on (0, 0) until placed. */
    public Occluder2D(float width, float height) {
        setSize(width, height);
    }

    /** Its center in world units, used when it has no anchor. */
    public Occluder2D setPosition(float x, float y) {
        position.set(x, y);
        return this;
    }

    public Vector2fc getPosition() {
        return position;
    }

    /** Its size in world units, 0 or more (0: it stops nothing). */
    public Occluder2D setSize(float width, float height) {
        if (!(width >= 0f) || !(height >= 0f) || Float.isInfinite(width) || Float.isInfinite(height))
            throw new IllegalArgumentException("The size of an occluder is 0 or more: " + width + " x " + height);
        this.width = width;
        this.height = height;
        return this;
    }

    public float getWidth() {
        return width;
    }

    public float getHeight() {
        return height;
    }

    /** Its turn around its center, in radians, the way of PointLight2D.setRotation; 0 by default. */
    public Occluder2D setRotation(float radians) {
        if (Float.isNaN(radians) || Float.isInfinite(radians))
            throw new IllegalArgumentException("The rotation of an occluder is a finite number: " + radians);
        rotation = radians;
        return this;
    }

    public float getRotation() {
        return rotation;
    }

    /** An occluder turned off stops nothing, and stays in its lighting (an open door). */
    public Occluder2D setEnabled(boolean enabled) {
        this.enabled = enabled;
        return this;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** What gives its center when the occlusion image is drawn (null: its own position). */
    public Occluder2D setAnchor(IOccluderAnchor2D anchor) {
        this.anchor = anchor;
        return this;
    }

    public IOccluderAnchor2D getAnchor() {
        return anchor;
    }

    /** The lighting it is in, null when none. */
    public Lighting2D getLighting() {
        return list == null ? null : list.owner();
    }

    /** Its center at the last drawing of the occlusion image of its lighting, in world units. */
    public Vector2fc getDrawnPosition() {
        return drawnPosition;
    }

    // ---- Lighting ----

    void setList(OccluderList list) {
        this.list = list;
    }

    OccluderList list() {
        return list;
    }

    // Before it is drawn into the occlusion image: its anchor read once
    Vector2fc placeForDrawing() {
        if (anchor != null)
            anchor.position(this, drawnPosition);
        else
            drawnPosition.set(position);
        return drawnPosition;
    }

    // Its four corners where it is drawn, x then y, from its top left one and clockwise when it is not turned; without
    // a turn, the sides of its box exactly
    void drawnCorners(float[] out) {
        float halfWidth = width * 0.5f;
        float halfHeight = height * 0.5f;
        float cos = rotation == 0f ? 1f : (float) Math.cos(rotation);
        float sin = rotation == 0f ? 0f : (float) Math.sin(rotation);
        for (int i = 0; i < 4; ++i) {
            float x = i == 0 || i == 3 ? -halfWidth : halfWidth;
            float y = i < 2 ? -halfHeight : halfHeight;
            out[i * 2] = drawnPosition.x + (x * cos - y * sin);
            out[i * 2 + 1] = drawnPosition.y + (x * sin + y * cos);
        }
    }
}
