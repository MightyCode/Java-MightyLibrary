package io.github.mightycode.mightylib.graphics.utils;

import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.physics.tweenings.type.Vector2fTweening;
import io.github.mightycode.mightylib.random.internal.EngineRandom;
import org.joml.Vector2f;

import java.util.Objects;
import java.util.Random;

/**
 * A shake of the screen or of an object: an offset drawn at random at each update, each axis between minus and plus
 * the current value of a tweening of a 2D vector (its amplitude). Given a seeded {@link Random}, the same updates give
 * the same offsets.
 */
public final class Shaking2D {
    private final Vector2fTweening tweening;
    private final Random random;
    private final Vector2f amplitude;
    private final Vector2f value;

    /** A shake drawn from the stream {@code effects()} of the current engine ({@code Engine.random()}). */
    public Shaking2D(Vector2fTweening tweening){
        this(tweening, EngineRandom.Effects());
    }

    /** A shake drawn from this random, kept and used by each update (a seeded one replays the same offsets). */
    public Shaking2D(Vector2fTweening tweening, Random random){
        this.tweening = Objects.requireNonNull(tweening, "tweening");
        this.random = Objects.requireNonNull(random, "random");
        amplitude = new Vector2f();
        value = new Vector2f();
    }

    /** Moves by the duration of the last tick of the engine of the current thread ({@link GameTime#DeltaTime()}). */
    public void update(){
        update(GameTime.DeltaTime());
    }

    /** Moves the tweening by this time, in seconds, and draws a new offset; allocates nothing. */
    public void update(float seconds){
        tweening.update(seconds);
        tweening.value(amplitude);

        value.x = (random.nextFloat() - 0.5f) * amplitude.x * 2f;
        value.y = (random.nextFloat() - 0.5f) * amplitude.y * 2f;
    }

    /** Writes the offset drawn by the last update (zero before the first) into out and returns it; allocates nothing. */
    public Vector2f value(Vector2f out){
        return out.set(value);
    }

    public boolean isFinished(){
        return tweening.finished();
    }
}
