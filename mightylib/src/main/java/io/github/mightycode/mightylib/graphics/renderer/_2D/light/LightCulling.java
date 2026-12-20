package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.joml.Vector4f;

/*
 * The lights out of the view of the camera of a lighting are not drawn, without GL. The box of the view: its center
 * and size in world units, a turned camera taking the circle around it, one pixel larger (the rounding of the view).
 */
final class LightCulling {
    private final Vector2f center = new Vector2f();
    private final Vector4f bounds = new Vector4f();
    private float minX;
    private float minY;
    private float maxX;
    private float maxY;

    // The view of the camera now (before the lights are tested)
    void viewOf(Camera2D camera) {
        camera.getViewCenter(center);
        float halfWidth = camera.getViewWidth() * 0.5f;
        float halfHeight = camera.getViewHeight() * 0.5f;
        if (camera.getRotation() != 0f) {
            float radius = (float) Math.sqrt(halfWidth * halfWidth + halfHeight * halfHeight);
            halfWidth = radius;
            halfHeight = radius;
        }
        float pixel = 1f / camera.getPixelsPerUnit();
        minX = center.x - halfWidth - pixel;
        maxX = center.x + halfWidth + pixel;
        minY = center.y - halfHeight - pixel;
        maxY = center.y + halfHeight + pixel;
    }

    // A light drawn at (x, y) touches the view (or has no box)
    boolean visible(Light2D light, float x, float y) {
        if (!light.bounds(x, y, bounds))
            return true;
        return bounds.z >= minX && bounds.x <= maxX && bounds.w >= minY && bounds.y <= maxY;
    }
}
