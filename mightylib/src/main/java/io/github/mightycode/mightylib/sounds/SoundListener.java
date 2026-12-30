package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Vector2f;

import java.util.Objects;

/** The listener of the sounds of a scene, or of those of the engine without scene (no camera). */
final class SoundListener implements ISoundListener {
    // Whose sounds it hears; null once it is forgotten
    Object owner;
    // In units, without the zoom of the camera; the last known one while there is no camera
    float viewWidth;
    // The horizontal axis of the view in the world, the last known one too
    private float axisX = 1;
    private float axisY;

    private final Vector2f position = new Vector2f();
    private final Vector2f read = new Vector2f();
    private boolean onCamera = true;
    // Null: the camera, or a point
    private ITarget2D target;
    private boolean targetReported;

    SoundListener(Object owner, float viewWidth) {
        this.owner = owner;
        this.viewWidth = viewWidth;
    }

    // The camera of its scene, null while it has none: the listener stays where it is, unless it follows a target
    void update(Camera2D camera) {
        if (camera != null) {
            float width = camera.getViewWidth() * camera.getZoomLevelX();
            if (width > 0)
                viewWidth = width;
            float rotation = camera.getRotation();
            float cos = (float) Math.cos(rotation);
            float sin = (float) Math.sin(rotation);
            axisX = cos;
            axisY = -sin;
            if (onCamera) {
                // The center kept by the camera ignores its rotation, which turns the world around its origin
                camera.getViewCenter(position);
                position.set(cos * position.x + sin * position.y, cos * position.y - sin * position.x);
            }
        }
        ITarget2D followed = target;
        if (followed == null)
            return;
        followed.position(read.set(position));
        if (read.isFinite()) {
            position.set(read);
        } else if (!targetReported) {
            targetReported = true;
            Logger.Warn(Logger.CATEGORY_SOUND, "The target of the listener gives " + read
                    + ": the listener stays at its last position");
        }
    }

    float gapToX(float x) {
        return x - position.x;
    }

    float gapToY(float y) {
        return y - position.y;
    }

    // The part of a gap of the world that the player sees along the width of the view
    float across(float gapX, float gapY) {
        return gapX * axisX + gapY * axisY;
    }

    void forget() {
        owner = null;
        target = null;
    }

    @Override
    public SoundListener setPosition(float x, float y) {
        SoundSettings.CheckPosition(x, y);
        onCamera = false;
        target = null;
        position.set(x, y);
        return this;
    }

    @Override
    public SoundListener follow(ITarget2D target) {
        this.target = Objects.requireNonNull(target, "The target of the listener");
        targetReported = false;
        onCamera = false;
        return this;
    }

    @Override
    public ITarget2D target() { return target; }

    @Override
    public SoundListener followCamera() {
        onCamera = true;
        target = null;
        return this;
    }

    @Override
    public boolean isOnCamera() { return onCamera; }

    @Override
    public Vector2f position(Vector2f out) {
        return out.set(position);
    }
}
