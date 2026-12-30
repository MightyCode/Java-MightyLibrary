package io.github.mightycode.mightylib.utils.math.geometry;

import org.joml.Vector2f;

/**
 * A point of the world that something follows (a camera, a sound, the listener of the sounds): read at each tick, in
 * units, and written without allocation, for instance the center of a body:
 * {@code out -> out.set(body.x() + body.width() / 2, body.y() + body.height() / 2)}. A target drawn between two ticks
 * (a body, an entity) also gives {@link #drawPosition} and {@link #steadyPosition} from theirs, or the camera that
 * follows it shows it at the state of the tick while its sprite moves on: {@code Entity.centerTarget()} and
 * {@code ArcadeBody.centerTarget()} give all three.
 */
@FunctionalInterface
public interface ITarget2D {
    /** Writes the point as it is now, in units of the world, into out. Called on the main thread of the engine. */
    void position(Vector2f out);

    /**
     * Writes the point as the frame drawn now shows it, in units, into out: {@link #position} by default (the state of
     * the tick). Called at each frame by what is drawn (a camera), never by a sound; main thread of the engine.
     */
    default void drawPosition(Vector2f out) {
        position(out);
    }

    /**
     * Writes the point the frames of this tick move toward, in units, into out: {@link #position} at the normal speed
     * and by default; in a slow motion, where the physics makes a step every few ticks, a part of the way of the last
     * step, that moves on evenly at each tick. Read at each tick by a camera; main thread of the engine.
     */
    default void steadyPosition(Vector2f out) {
        position(out);
    }
}
