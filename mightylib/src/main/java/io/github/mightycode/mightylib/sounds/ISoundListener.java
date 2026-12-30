package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Vector2f;

/**
 * Where the placed sounds of a scene are heard from ({@link ISoundService#getListener}): the center of its 2D camera by
 * default, a target (the player) or a point given by the game. One per scene, forgotten with it. A change is heard from
 * the next tick on, without glide. Main thread.
 */
public interface ISoundListener {
    /** A point that stays where it is, in units of the world; finite numbers. */
    ISoundListener setPosition(float x, float y);

    /** On a target, read at each tick, even while the time of the game is paused. */
    ISoundListener follow(ITarget2D target);

    /** What it follows, {@code null} on the camera or on a point. */
    ITarget2D target();

    /**
     * Back to the center of the 2D camera of the scene, the default. Its zoom changes nothing; turned, the sounds are
     * heard on the side where the player sees them, whatever the listener is on.
     */
    ISoundListener followCamera();

    boolean isOnCamera();

    /** Writes the point heard from at the last tick, in units of the world, into out and returns it. */
    Vector2f position(Vector2f out);
}
