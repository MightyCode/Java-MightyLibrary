package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector2fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * A rectangle of the world where the ambient light of a lighting (Lighting2D.addAmbientZone) is replaced by another
 * one: a dark room, a cellar, a lit clearing. The lights are added to it as elsewhere, and the draws that receive the
 * ambient light alone (AMBIENT) are darkened too. Centered on its position, its size in world units, along the axes of
 * the world unless turned (setRotation). Its edges are sharp by default, on the pixels of the same rectangle drawn in
 * the world; an edge can fade inward (setEdgeFade: the open side of a passage). Where two zones overlap, the largest
 * order wins, then the last added. Main thread.
 */
public final class AmbientLightZone2D {
    private final Vector2f position = new Vector2f();
    private float width;
    private float height;
    private float rotation;
    private final Color4f color = new Color4f(0f, 0f, 0f, 1f);
    private final Vector3f linear = new Vector3f();
    private int order;
    private float fadeLeft;
    private float fadeTop;
    private float fadeRight;
    private float fadeBottom;
    private boolean enabled = true;
    private IAmbientLightZoneAnchor2D anchor;
    // The zones of the lighting it is in, null when none
    private AmbientLightZoneList list;
    private final Vector2f drawnPosition = new Vector2f();

    /** A black zone of width x height world units, centered on (0, 0) until placed. */
    public AmbientLightZone2D(float width, float height) {
        setSize(width, height);
    }

    /** Its center in world units, used when it has no anchor. */
    public AmbientLightZone2D setPosition(float x, float y) {
        position.set(x, y);
        return this;
    }

    public Vector2fc getPosition() {
        return position;
    }

    /** Its size in world units, 0 or more (0: it changes nothing). */
    public AmbientLightZone2D setSize(float width, float height) {
        if (!(width >= 0f) || !(height >= 0f) || Float.isInfinite(width) || Float.isInfinite(height))
            throw new IllegalArgumentException("The size of a zone of ambient light is 0 or more: " + width + " x "
                    + height);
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

    /** Its ambient light, given in sRGB as Lighting2D.setAmbient (the alpha ignored); black by default. */
    public AmbientLightZone2D setColor(Color4f color) {
        if (color == null)
            throw new IllegalArgumentException("The color of a zone of ambient light is not null");
        this.color.set(color.x, color.y, color.z, color.w);
        linear.set(Light2D.ToLinear(color.x), Light2D.ToLinear(color.y), Light2D.ToLinear(color.z));
        return this;
    }

    /** A copy of its ambient light, in sRGB. */
    public Color4f getColor() {
        return new Color4f(color.x, color.y, color.z, color.w);
    }

    /** Where zones overlap, the largest order wins, and of the same order the last added; 0 by default. */
    public AmbientLightZone2D setOrder(int order) {
        if (this.order != order) {
            this.order = order;
            if (list != null)
                list.orderChanged();
        }
        return this;
    }

    public int getOrder() {
        return order;
    }

    /** The same fade on its four edges (setEdgeFade(left, top, right, bottom)). */
    public AmbientLightZone2D setEdgeFade(float width) {
        return setEdgeFade(width, width, width, width);
    }

    /**
     * How wide each edge fades, in world units, inward: from what is under the zone (the ambient light of the view, or
     * a zone of a smaller order) at the edge to the color of the zone at that distance; 0 (the default) for a sharp
     * edge. The sides are those of the rectangle before its rotation. The fade looks even on the screen; two of them
     * multiply (a corner), and a zone narrower than its fades never reaches its color.
     */
    public AmbientLightZone2D setEdgeFade(float left, float top, float right, float bottom) {
        CheckFade(left);
        CheckFade(top);
        CheckFade(right);
        CheckFade(bottom);
        fadeLeft = left;
        fadeTop = top;
        fadeRight = right;
        fadeBottom = bottom;
        return this;
    }

    private static void CheckFade(float width) {
        if (!(width >= 0f) || Float.isInfinite(width))
            throw new IllegalArgumentException("The fade of an edge is 0 or more: " + width);
    }

    /** How wide its left edge fades, in world units. */
    public float getEdgeFadeLeft() {
        return fadeLeft;
    }

    /** How wide its top edge fades, in world units. */
    public float getEdgeFadeTop() {
        return fadeTop;
    }

    /** How wide its right edge fades, in world units. */
    public float getEdgeFadeRight() {
        return fadeRight;
    }

    /** How wide its bottom edge fades, in world units. */
    public float getEdgeFadeBottom() {
        return fadeBottom;
    }

    /** Its turn around its center, in radians, the way of Occluder2D.setRotation; 0 by default. */
    public AmbientLightZone2D setRotation(float radians) {
        if (Float.isNaN(radians) || Float.isInfinite(radians))
            throw new IllegalArgumentException("The rotation of a zone of ambient light is a finite number: "
                    + radians);
        rotation = radians;
        return this;
    }

    public float getRotation() {
        return rotation;
    }

    /** A zone turned off changes nothing, and stays in its lighting (a room whose lamp is on). */
    public AmbientLightZone2D setEnabled(boolean enabled) {
        this.enabled = enabled;
        return this;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** What gives its center when the light image is drawn (null: its own position). */
    public AmbientLightZone2D setAnchor(IAmbientLightZoneAnchor2D anchor) {
        this.anchor = anchor;
        return this;
    }

    public IAmbientLightZoneAnchor2D getAnchor() {
        return anchor;
    }

    /** The lighting it is in, null when none. */
    public Lighting2D getLighting() {
        return list == null ? null : list.owner();
    }

    /** Its center at the last drawing of the light image of its lighting, in world units. */
    public Vector2fc getDrawnPosition() {
        return drawnPosition;
    }

    // ---- Lighting ----

    void setList(AmbientLightZoneList list) {
        this.list = list;
    }

    AmbientLightZoneList list() {
        return list;
    }

    Vector3fc linearColor() {
        return linear;
    }

    // Before it is drawn into the light image: its anchor read once
    void placeForDrawing() {
        if (anchor != null)
            anchor.position(this, drawnPosition);
        else
            drawnPosition.set(position);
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
