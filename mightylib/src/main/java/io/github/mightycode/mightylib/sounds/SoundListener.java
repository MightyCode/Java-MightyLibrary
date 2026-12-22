package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;

/** The listener of the sounds of a scene, or of those of the engine without scene (no camera). */
final class SoundListener implements ISoundListener {
    // Whose sounds it hears; null once it is forgotten
    Object owner;
    // In units, without the zoom of the camera; the last known one while there is no camera
    float viewWidth;

    private final Vector2f position = new Vector2f();
    private boolean onCamera = true;

    SoundListener(Object owner, float viewWidth) {
        this.owner = owner;
        this.viewWidth = viewWidth;
    }

    // The camera of its scene, null while it has none: the listener stays where it is
    void update(Camera2D camera) {
        if (camera == null)
            return;
        float width = camera.getViewWidth() * camera.getZoomLevelX();
        if (width > 0)
            viewWidth = width;
        if (onCamera)
            camera.getViewCenter(position);
    }

    float gapTo(float x) {
        return x - position.x;
    }

    float distanceTo(float x, float y) {
        return position.distance(x, y);
    }

    void forget() {
        owner = null;
    }

    @Override
    public SoundListener setPosition(float x, float y) {
        SoundSettings.CheckPosition(x, y);
        onCamera = false;
        position.set(x, y);
        return this;
    }

    @Override
    public SoundListener followCamera() {
        onCamera = true;
        return this;
    }

    @Override
    public boolean isOnCamera() { return onCamera; }

    @Override
    public Vector2f position(Vector2f out) {
        return out.set(position);
    }
}
