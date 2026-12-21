package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;

/**
 * The part of the world a camera shows, in units: the box of the four corners of the screen, so a camera moved, zoomed
 * or turned. For what a scene shows or hides by its place in the view.
 */
public final class WorldView {
    private final Vector2f corner = new Vector2f();
    private final Vector2f center = new Vector2f();
    private float left;
    private float top;
    private float right;
    private float bottom;

    /** Reads the view of this camera now. */
    public void read(Camera2D camera) {
        float width = camera.getViewWidth() * camera.getZoomLevelX() * camera.getPixelsPerUnit();
        float height = camera.getViewHeight() * camera.getZoomLevelY() * camera.getPixelsPerUnit();
        left = Float.POSITIVE_INFINITY;
        top = Float.POSITIVE_INFINITY;
        right = Float.NEGATIVE_INFINITY;
        bottom = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < 4; ++i) {
            camera.screenToWorld((i & 1) * width, (i >> 1) * height, corner);
            left = Math.min(left, corner.x);
            top = Math.min(top, corner.y);
            right = Math.max(right, corner.x);
            bottom = Math.max(bottom, corner.y);
        }
        center.set((left + right) * 0.5f, (top + bottom) * 0.5f);
    }

    /** The point of the world in the middle of the screen. */
    public Vector2f center() {
        return center;
    }

    /** Whether this box of the world touches the view. */
    public boolean touches(float boxLeft, float boxTop, float boxRight, float boxBottom) {
        return boxRight >= left && boxLeft <= right && boxBottom >= top && boxTop <= bottom;
    }
}
