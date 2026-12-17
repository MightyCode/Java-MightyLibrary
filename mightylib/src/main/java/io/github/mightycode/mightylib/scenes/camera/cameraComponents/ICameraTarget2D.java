package io.github.mightycode.mightylib.scenes.camera.cameraComponents;

import org.joml.Vector2f;

/**
 * What a {@link FollowCamera2DComponent} follows: a point of the world read at each tick, in units, and the same point
 * as the frame drawn now shows it ({@link #drawPosition}), between two ticks. Written without allocation, for
 * instance the center of a body: {@code out -> out.set(body.x() + body.width() / 2, body.y() + body.height() / 2)}; a
 * target drawn between two ticks (a body, an entity) also gives {@link #drawPosition} from their
 * {@code drawPosition}, or the camera shows it at the state of the tick while its sprite moves on.
 */
@FunctionalInterface
public interface ICameraTarget2D {
    /** Writes the point followed now, in units of the world, into out. Called on the thread of the camera. */
    void position(Vector2f out);

    /**
     * Writes the point as drawn by the frame drawn now, in units, into out: {@link #position} by default (the state
     * of the tick). Called at each frame, on the thread of the camera.
     */
    default void drawPosition(Vector2f out) {
        position(out);
    }
}
