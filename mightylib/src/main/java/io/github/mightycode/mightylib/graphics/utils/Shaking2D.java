package io.github.mightycode.mightylib.graphics.utils;

import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.physics.tweenings.type.Vector2fTweening;
import org.joml.Vector2f;

/**
 * A shake of the screen or of an object: an offset moved by a tweening of a 2D vector.
 */
public final class Shaking2D {
    private final Vector2fTweening tweening;
    private final Vector2f value;

    public Shaking2D(Vector2fTweening tweening){
        this.tweening = tweening;
        value = new Vector2f(0, 0);
    }

    /** Moves by the duration of the last tick of the engine of the current thread ({@link GameTime#DeltaTime()}). */
    public void update(){
        update(GameTime.DeltaTime());
    }

    /** Moves the tweening by this time, in seconds, and draws a new offset. */
    public void update(float seconds){
        tweening.update(seconds);

        value.x = (float)((Math.random() - 0.5) * tweening.value().x * 2);
        value.y = (float)((Math.random() - 0.5) * tweening.value().y * 2);
    }

    public Vector2f value(){
        return new Vector2f(value);
    }

    public boolean isFinished(){
        return tweening.finished();
    }
}
