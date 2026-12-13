package io.github.mightycode.mightylib.scenes.camera;

import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

/**
 * Where to point at a box of the world that is entirely out of the view of a 2D camera: a point on the edge of the
 * screen (the view inset by margins, in whole virtual pixels, origin at the top left, y downwards) and the side it
 * is on, among the eight directions of the screen. One object reused every frame: locate allocates nothing. A game
 * draws its own image per direction at this point (an arrow towards a player who left the frame). Main thread only.
 */
public final class OffscreenIndicator2D {
    private float marginLeft, marginTop, marginRight, marginBottom;

    private int x, y;
    private EDirection direction = EDirection.None;

    // The corners of the box on the screen, reused
    private final Vector2f corner = new Vector2f();

    /** The same inset on the four sides of the view, in virtual pixels (below 0: 0); returns this. */
    public OffscreenIndicator2D setMargin(float pixels) {
        return setMargins(pixels, pixels, pixels, pixels);
    }

    /**
     * The inset of each side of the view, in virtual pixels (below 0: 0), to keep the point away from a HUD;
     * returns this. Margins that leave nothing on an axis bring the point to the middle of their two edges.
     */
    public OffscreenIndicator2D setMargins(float left, float top, float right, float bottom) {
        marginLeft = Math.max(0f, left);
        marginTop = Math.max(0f, top);
        marginRight = Math.max(0f, right);
        marginBottom = Math.max(0f, bottom);
        return this;
    }

    public float getMarginLeft() { return marginLeft; }
    public float getMarginTop() { return marginTop; }
    public float getMarginRight() { return marginRight; }
    public float getMarginBottom() { return marginBottom; }

    /**
     * Places the indicator of this box of the world (units of the camera, min and max in any order). The box is
     * taken on the screen as the box of its 4 corners (exact without rotation, cautious with one). Returns true when
     * it is entirely out of the view (touching an edge is in view); direction is then the side or the corner of the
     * screen it is beyond, None otherwise. The point is the center of the box on the screen brought into the view
     * inset by the margins, rounded to the pixel, in view or not: along an edge at the height or abscissa of the box
     * when one side is passed, at a corner when two are. A box with a non finite coordinate is not located (false,
     * None) and keeps the point of the previous locate.
     */
    public boolean locate(Camera2D camera, float minX, float minY, float maxX, float maxY) {
        direction = EDirection.None;

        float left = Float.POSITIVE_INFINITY, top = Float.POSITIVE_INFINITY;
        float right = Float.NEGATIVE_INFINITY, bottom = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < 4; ++i) {
            camera.worldToScreen((i & 1) == 0 ? minX : maxX, (i & 2) == 0 ? minY : maxY, corner);
            left = Math.min(left, corner.x);
            right = Math.max(right, corner.x);
            top = Math.min(top, corner.y);
            bottom = Math.max(bottom, corner.y);
        }

        if (!Float.isFinite(left) || !Float.isFinite(right) || !Float.isFinite(top) || !Float.isFinite(bottom))
            return false;

        float width = camera.windowInfo.getVirtualSizeRef().x;
        float height = camera.windowInfo.getVirtualSizeRef().y;

        x = Math.round(Clamp((left + right) * 0.5f, marginLeft, width - marginRight));
        y = Math.round(Clamp((top + bottom) * 0.5f, marginTop, height - marginBottom));

        boolean beyondLeft = right < 0f, beyondRight = left > width;
        boolean beyondTop = bottom < 0f, beyondBottom = top > height;
        if (beyondTop)
            direction = beyondLeft ? EDirection.LeftUp : beyondRight ? EDirection.RightUp : EDirection.Up;
        else if (beyondBottom)
            direction = beyondLeft ? EDirection.LeftDown : beyondRight ? EDirection.RightDown : EDirection.Down;
        else if (beyondLeft)
            direction = EDirection.Left;
        else if (beyondRight)
            direction = EDirection.Right;

        return direction != EDirection.None;
    }

    // Into [low, high]; the middle of an empty range
    private static float Clamp(float value, float low, float high) {
        if (low > high)
            return (low + high) * 0.5f;

        return Math.max(low, Math.min(high, value));
    }

    /** The x of the point, in whole virtual pixels from the left of the screen (last locate). */
    public int x() { return x; }

    /** The y of the point, in whole virtual pixels from the top of the screen (last locate). */
    public int y() { return y; }

    /** The side or corner of the screen the box is beyond (last locate), None when it is in view. */
    public EDirection direction() { return direction; }
}
