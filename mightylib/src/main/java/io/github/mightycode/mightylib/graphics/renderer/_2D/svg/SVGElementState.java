package io.github.mightycode.mightylib.graphics.renderer._2D.svg;

import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/**
 * The state of the element of an id in the file of one {@link SVGRenderer}, given by {@link SVGRenderer#element}: its
 * transformation, opacity, visibility and colors, changed by the game without touching the file nor the other
 * renderers of the file. Every node of the id is reached: the element itself and its copies made by {@code <use>} (to
 * reach one copy only, give an id to its {@code <use>}). Main thread; setters allocate nothing and return this handle.
 * <p>
 * The transformation is relative to the pose of the file, in the space of the parent of the node, in user units of
 * the file: {@code translate(position) · translate(pivot) · rotate(rotation) · scale(scale) · translate(-pivot) ·}
 * {@link #setTransform matrix}, as if written in front of the transform of the node in the file. The pivot is the
 * center of the box of the node in the space of its parent unless {@link #setPivot} is called. A handle inside a
 * moved one moves with it. A clip path of a group above a moved node stays where the file puts it (a WARNING says so).
 * <p>
 * Opacity and tint multiply the colors of the file, of the groups, of the renderer and of the handles around; a fill
 * or stroke color replaces the paint of the shapes that have one ({@code none} stays {@code none}; a gradient or
 * {@code currentColor} becomes the color), the innermost handle winning. A handle keeps its state when the renderer
 * draws another file or the file is reloaded: it then reaches the nodes of its id in the new document.
 */
public final class SVGElementState {
    static final byte VISIBILITY_FILE = 0;
    static final byte VISIBILITY_SHOWN = 1;
    static final byte VISIBILITY_HIDDEN = 2;

    private final String id;
    private final SVGElementStates owner;
    // Its place among the handles of its owner
    private final int index;

    private float x, y;
    private float rotation;
    private float scaleX = 1f, scaleY = 1f;
    private boolean pivotSet;
    private float pivotX, pivotY;
    private final Matrix3x2f matrix = new Matrix3x2f();
    private boolean matrixSet;
    private float opacity = 1f;
    private byte visibility = VISIBILITY_FILE;
    private boolean fillSet, strokeSet, tintSet;
    private int fillColor, strokeColor;
    private float tintRed = 1f, tintGreen = 1f, tintBlue = 1f, tintAlpha = 1f;

    SVGElementState(String id, SVGElementStates owner, int index) {
        this.id = id;
        this.owner = owner;
        this.index = index;
    }

    /** The id of the element this handle reaches. */
    public String id() {
        return id;
    }

    /**
     * True when the file drawn last by the renderer has a node with this id; false before its first draw and for an
     * id it lacks (the handle then does nothing, with one WARNING by document).
     */
    public boolean isResolved() {
        return owner.isResolved(this);
    }

    /** Moves the element by (x, y) from its pose in the file, in user units of the file, in the space of its parent. */
    public SVGElementState setPosition(float x, float y) {
        if (this.x != x || this.y != y) {
            this.x = x;
            this.y = y;
            owner.changed();
        }
        return this;
    }

    /** Turns the element around its pivot, in radians (clockwise on screen, as SVG with its y axis down). */
    public SVGElementState setRotation(float radians) {
        if (rotation != radians) {
            rotation = radians;
            owner.changed();
        }
        return this;
    }

    /** Scales the element around its pivot, the same on both axes (1: its size in the file). */
    public SVGElementState setScale(float scale) {
        return setScale(scale, scale);
    }

    /** Scales the element around its pivot (1: its size in the file; negative: mirrored). */
    public SVGElementState setScale(float scaleX, float scaleY) {
        if (this.scaleX != scaleX || this.scaleY != scaleY) {
            this.scaleX = scaleX;
            this.scaleY = scaleY;
            owner.changed();
        }
        return this;
    }

    /** The point of rotation and scale, in user units of the file, in the space of the parent of the node. */
    public SVGElementState setPivot(float x, float y) {
        if (!pivotSet || pivotX != x || pivotY != y) {
            pivotSet = true;
            pivotX = x;
            pivotY = y;
            owner.changed();
        }
        return this;
    }

    /** The pivot back to its default: the center of the box of the node in the space of its parent. */
    public SVGElementState resetPivot() {
        if (pivotSet) {
            pivotSet = false;
            pivotX = pivotY = 0f;
            owner.changed();
        }
        return this;
    }

    /**
     * A transformation of the element in the space of its parent (copied), applied after the file pose and before the
     * position, rotation and scale, which it sets back to none; null: none.
     */
    public SVGElementState setTransform(Matrix3x2fc transform) {
        boolean same = x == 0f && y == 0f && rotation == 0f && scaleX == 1f && scaleY == 1f
                && (transform == null ? !matrixSet : matrixSet && matrix.equals(transform, 0f));
        if (same)
            return this;
        x = y = rotation = 0f;
        scaleX = scaleY = 1f;
        matrixSet = transform != null;
        if (transform == null)
            matrix.identity();
        else
            matrix.set(transform);
        owner.changed();
        return this;
    }

    /** Multiplied into the alpha of every color of the element, from 0 to 1 (1 by default). */
    public SVGElementState setOpacity(float opacity) {
        if (!(opacity >= 0f && opacity <= 1f))
            throw new IllegalArgumentException("The opacity of an SVG element is from 0 to 1, not " + opacity);
        if (this.opacity != opacity) {
            this.opacity = opacity;
            owner.changed();
        }
        return this;
    }

    /**
     * Shows or hides the element and its content, whatever the file says ({@code display: none} or
     * {@code visibility: hidden} of the element); a hidden group hides its descendants.
     */
    public SVGElementState setVisible(boolean visible) {
        byte value = visible ? VISIBILITY_SHOWN : VISIBILITY_HIDDEN;
        if (visibility != value) {
            visibility = value;
            owner.changed();
        }
        return this;
    }

    /** The visibility of the file back. */
    public SVGElementState clearVisible() {
        if (visibility != VISIBILITY_FILE) {
            visibility = VISIBILITY_FILE;
            owner.changed();
        }
        return this;
    }

    /** Replaces the fill of the shapes of the element that have one by this color (a copy); null: the file's fill. */
    public SVGElementState setFillColor(Color4f color) {
        if (color == null)
            return clearFillColor();
        int packed = Pack(color);
        if (!fillSet || fillColor != packed) {
            fillSet = true;
            fillColor = packed;
            owner.changed();
        }
        return this;
    }

    /** The fill of the file back. */
    public SVGElementState clearFillColor() {
        if (fillSet) {
            fillSet = false;
            owner.changed();
        }
        return this;
    }

    /** Replaces the stroke of the shapes of the element that have one by this color (a copy); null: the file's. */
    public SVGElementState setStrokeColor(Color4f color) {
        if (color == null)
            return clearStrokeColor();
        int packed = Pack(color);
        if (!strokeSet || strokeColor != packed) {
            strokeSet = true;
            strokeColor = packed;
            owner.changed();
        }
        return this;
    }

    /** The stroke of the file back. */
    public SVGElementState clearStrokeColor() {
        if (strokeSet) {
            strokeSet = false;
            owner.changed();
        }
        return this;
    }

    /** Multiplies every color of the element, gradients included, by this color (a copy); null: none. */
    public SVGElementState setTint(Color4f color) {
        if (color == null)
            return clearTint();
        if (!tintSet || tintRed != color.x || tintGreen != color.y || tintBlue != color.z || tintAlpha != color.w) {
            tintSet = true;
            tintRed = color.x;
            tintGreen = color.y;
            tintBlue = color.z;
            tintAlpha = color.w;
            owner.changed();
        }
        return this;
    }

    /** No tint. */
    public SVGElementState clearTint() {
        if (tintSet) {
            tintSet = false;
            tintRed = tintGreen = tintBlue = tintAlpha = 1f;
            owner.changed();
        }
        return this;
    }

    /** Everything back to the file: no move, opacity 1, the visibility and colors of the file. */
    public SVGElementState reset() {
        if (x == 0f && y == 0f && rotation == 0f && scaleX == 1f && scaleY == 1f && !pivotSet && !matrixSet
                && opacity == 1f && visibility == VISIBILITY_FILE && !fillSet && !strokeSet && !tintSet)
            return this;
        x = y = rotation = 0f;
        scaleX = scaleY = 1f;
        pivotSet = false;
        pivotX = pivotY = 0f;
        matrixSet = false;
        matrix.identity();
        opacity = 1f;
        visibility = VISIBILITY_FILE;
        fillSet = strokeSet = tintSet = false;
        tintRed = tintGreen = tintBlue = tintAlpha = 1f;
        owner.changed();
        return this;
    }

    /** In user units of the file. */
    public float getX() {
        return x;
    }

    /** In user units of the file. */
    public float getY() {
        return y;
    }

    /** In radians. */
    public float getRotation() {
        return rotation;
    }

    public float getScaleX() {
        return scaleX;
    }

    public float getScaleY() {
        return scaleY;
    }

    /** False while the pivot is the center of the box of the node. */
    public boolean isPivotSet() {
        return pivotSet;
    }

    /** The pivot given to {@link #setPivot}, 0 when none. */
    public float getPivotX() {
        return pivotX;
    }

    /** The pivot given to {@link #setPivot}, 0 when none. */
    public float getPivotY() {
        return pivotY;
    }

    /** The matrix of {@link #setTransform} (read only), the identity when none. */
    public Matrix3x2fc getTransform() {
        return matrix;
    }

    public float getOpacity() {
        return opacity;
    }

    /**
     * The visibility given to {@link #setVisible}, else the one of the file for the first node of the id (true while
     * not resolved).
     */
    public boolean isVisible() {
        if (visibility != VISIBILITY_FILE)
            return visibility == VISIBILITY_SHOWN;
        return owner.visibleInFile(this);
    }

    /** The fill color given, null for the fill of the file. A new object. */
    public Color4f getFillColor() {
        return fillSet ? Unpack(fillColor) : null;
    }

    /** The stroke color given, null for the stroke of the file. A new object. */
    public Color4f getStrokeColor() {
        return strokeSet ? Unpack(strokeColor) : null;
    }

    /** The tint given, null when none. A new object. */
    public Color4f getTint() {
        return tintSet ? new Color4f(tintRed, tintGreen, tintBlue, tintAlpha) : null;
    }

    @Override
    public String toString() {
        return "SVGElementState(#" + id + ")";
    }

    // ---- Read by SVGElementStates ----

    // The transformation T of the node in the space of its parent, its default pivot given: written into out (m00, m01,
    // m10, m11, m20, m21); false for the identity
    boolean transform(float defaultPivotX, float defaultPivotY, float[] out, int at) {
        boolean moved = x != 0f || y != 0f || rotation != 0f || scaleX != 1f || scaleY != 1f;
        if (!moved && !matrixSet)
            return false;
        float px = pivotSet ? pivotX : defaultPivotX, py = pivotSet ? pivotY : defaultPivotY;
        float cos = (float) Math.cos(rotation), sin = (float) Math.sin(rotation);
        // R·S as columns (a, b) and (c, d), then translate(position + pivot) · R·S · translate(-pivot)
        float a = cos * scaleX, b = sin * scaleX, c = -sin * scaleY, d = cos * scaleY;
        float e = x + px - (a * px + c * py), f = y + py - (b * px + d * py);
        // · matrix
        Matrix3x2f m = matrix;
        out[at] = a * m.m00() + c * m.m01();
        out[at + 1] = b * m.m00() + d * m.m01();
        out[at + 2] = a * m.m10() + c * m.m11();
        out[at + 3] = b * m.m10() + d * m.m11();
        out[at + 4] = a * m.m20() + c * m.m21() + e;
        out[at + 5] = b * m.m20() + d * m.m21() + f;
        return true;
    }

    int index() {
        return index;
    }

    byte visibility() {
        return visibility;
    }

    boolean fillSet() {
        return fillSet;
    }

    int fillColor() {
        return fillColor;
    }

    boolean strokeSet() {
        return strokeSet;
    }

    int strokeColor() {
        return strokeColor;
    }

    float tintRed() {
        return tintRed;
    }

    float tintGreen() {
        return tintGreen;
    }

    float tintBlue() {
        return tintBlue;
    }

    // The tint alpha times the opacity
    float alphaFactor() {
        return tintAlpha * opacity;
    }

    // As the file has it: no transformation, opacity, visibility, color nor tint set (a pivot alone changes nothing)
    boolean atFileState() {
        return x == 0f && y == 0f && rotation == 0f && scaleX == 1f && scaleY == 1f && !matrixSet && opacity == 1f
                && visibility == VISIBILITY_FILE && !fillSet && !strokeSet && !tintSet;
    }

    private static int Pack(Color4f color) {
        return (Byte(color.x) << 24) | (Byte(color.y) << 16) | (Byte(color.z) << 8) | Byte(color.w);
    }

    private static int Byte(float value) {
        return Math.round(Math.max(0f, Math.min(1f, value)) * 255f);
    }

    private static Color4f Unpack(int rgba) {
        return new Color4f(((rgba >>> 24) & 0xFF) / 255f, ((rgba >>> 16) & 0xFF) / 255f,
                ((rgba >>> 8) & 0xFF) / 255f, (rgba & 0xFF) / 255f);
    }
}
