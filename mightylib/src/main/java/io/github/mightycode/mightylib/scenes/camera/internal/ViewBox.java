package io.github.mightycode.mightylib.scenes.camera.internal;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;

/*
 * The box of the world a camera shows, in world units, without GL: the view drawn now (between two ticks included),
 * and for a turned camera the bounding box of its view turned back (Camera2D turns the world around its origin, not
 * around the view). What a system draws by its box is culled with it (the lights, the cutout zones).
 */
public final class ViewBox {
    private final Vector2f center = new Vector2f();
    private float minX;
    private float minY;
    private float maxX;
    private float maxY;

    // The view drawn now by the camera
    public void viewOf(Camera2D camera) {
        camera.getDrawnViewCenter(center);
        view(center.x, center.y, camera.getViewWidth(), camera.getViewHeight(), camera.getRotation());
    }

    // A view centered on (centerX, centerY) of width x height units, of a camera turned by rotation (radians)
    public void view(float centerX, float centerY, float viewWidth, float viewHeight, float rotation) {
        float x = centerX;
        float y = centerY;
        float extentX = viewWidth * 0.5f;
        float extentY = viewHeight * 0.5f;
        if (rotation != 0f) {
            // The world point p is seen where R(rotation) p is in the view: the view turned back by -rotation
            float cos = (float) Math.cos(rotation);
            float sin = (float) Math.sin(rotation);
            x = cos * centerX + sin * centerY;
            y = -sin * centerX + cos * centerY;
            extentX = (Math.abs(cos) * viewWidth + Math.abs(sin) * viewHeight) * 0.5f;
            extentY = (Math.abs(sin) * viewWidth + Math.abs(cos) * viewHeight) * 0.5f;
        }
        minX = x - extentX;
        maxX = x + extentX;
        minY = y - extentY;
        maxY = y + extentY;
    }

    // Whether a box in world units touches the view made larger by margin units on each side
    public boolean touches(float boxMinX, float boxMinY, float boxMaxX, float boxMaxY, float margin) {
        return boxMaxX >= minX - margin && boxMinX <= maxX + margin
                && boxMaxY >= minY - margin && boxMinY <= maxY + margin;
    }

    public float minX() {
        return minX;
    }

    public float minY() {
        return minY;
    }

    public float maxX() {
        return maxX;
    }

    public float maxY() {
        return maxY;
    }
}
