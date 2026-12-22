package io.github.mightycode.mightylib.sounds;

import org.joml.Vector2f;

/**
 * Where the placed sounds of a scene are heard from ({@link ISoundService#getListener}): the center of its 2D camera by
 * default, or a point given by the game. One per scene, forgotten with it. A change is heard from the next tick on,
 * without glide. Main thread.
 */
public interface ISoundListener {
    /** A point that stays where it is, in units of the world; finite numbers. */
    ISoundListener setPosition(float x, float y);

    /** Back to the center of the 2D camera of the scene (its zoom and its rotation change nothing): the default. */
    ISoundListener followCamera();

    boolean isOnCamera();

    /** Writes the point heard from at the last tick, in units of the world, into out and returns it. */
    Vector2f position(Vector2f out);
}
