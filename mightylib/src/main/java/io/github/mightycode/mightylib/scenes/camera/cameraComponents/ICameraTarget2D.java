package io.github.mightycode.mightylib.scenes.camera.cameraComponents;

import org.joml.Vector2f;

/**
 * What a {@link FollowCamera2DComponent} follows: a point of the world read at each tick, in units. Written without
 * allocation, for instance the center of a body: {@code out -> out.set(body.x() + body.width() / 2, body.y() +
 * body.height() / 2)}.
 */
@FunctionalInterface
public interface ICameraTarget2D {
    /** Writes the point followed now, in units of the world, into out. Called on the thread of the camera. */
    void position(Vector2f out);
}
