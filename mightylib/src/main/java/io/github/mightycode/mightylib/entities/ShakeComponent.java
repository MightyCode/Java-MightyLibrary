package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.utils.Shaking2D;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.Vector2fTweening;
import io.github.mightycode.mightylib.random.internal.EngineRandom;
import org.joml.Vector2f;

import java.util.Objects;
import java.util.Random;

/**
 * Shakes the drawing of its entity (hit, about to break): each {@link SpriteComponent} and {@link AnimationComponent}
 * of the entity is drawn at its place plus an offset drawn at random at each update of the entity. Only seen: the
 * entity, its body, its boxes and the points of its animation do not move. One per entity, added before or after what
 * it shakes; an entity out of the active area keeps its offset as it is. Removed from its entity, it shakes nothing any
 * more.
 */
public final class ShakeComponent extends EntityComponent {
    private final Random random;
    private final Vector2f offset = new Vector2f();
    // Null while nothing shakes
    private Shaking2D shaking;

    /** Shakes drawn from the stream {@code effects()} of the current engine ({@code Engine.random()}). */
    public ShakeComponent() {
        this(EngineRandom.Effects());
    }

    /** Shakes drawn from this random (a seeded one replays the same offsets). */
    public ShakeComponent(Random random) {
        this.random = Objects.requireNonNull(random, "random");
    }

    /**
     * Shakes for this time, from these amplitudes (units, each axis) down to 0, linearly; replaces the shake running.
     *
     * @throws IllegalArgumentException when the time is not above 0, or a value not finite
     */
    public ShakeComponent shake(float seconds, float amplitudeX, float amplitudeY) {
        if (!(seconds > 0f) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("a time above 0 expected, got " + seconds);
        if (!Float.isFinite(amplitudeX) || !Float.isFinite(amplitudeY))
            throw new IllegalArgumentException("a finite amplitude expected, got " + amplitudeX + ", " + amplitudeY);
        Vector2fTweening decay = new Vector2fTweening();
        decay.setTweeningOption(ETweeningOption.Direct)
                .setTweeningValues(ETweeningType.Linear, ETweeningBehaviour.In)
                .initTwoValue(seconds, new Vector2f(Math.abs(amplitudeX), Math.abs(amplitudeY)), new Vector2f());
        return shake(new Shaking2D(decay, random));
    }

    /**
     * Shakes as this shaking gives it (any curve, its own random kept), updated by the component; replaces the shake
     * running; null stops it.
     */
    public ShakeComponent shake(Shaking2D shaking) {
        this.shaking = shaking;
        if (shaking == null) {
            offset.zero();
            place();
        }
        return this;
    }

    /** Ends the shake at once, the drawings back at their place. */
    public void stop() {
        shake(null);
    }

    /** True while a shake runs. */
    public boolean isShaking() {
        return shaking != null;
    }

    /**
     * The offset of the drawings, units; zero without shake. For what the game draws itself with the entity. Written
     * into out and returned.
     */
    public Vector2f offset(Vector2f out) {
        return out.set(offset);
    }

    @Override
    protected void update(float seconds) {
        // 0: a paused world, the drawings stay where they are
        if (shaking == null || !(seconds > 0f))
            return;
        shaking.update(seconds);
        shaking.value(offset);
        if (shaking.isFinished())
            stop();
        else
            place();
    }

    @Override
    protected void onRemoved() {
        stop();
    }

    // The shake running, null for none
    Shaking2D shaking() {
        return shaking;
    }

    // Read by the drawings of the entity, whatever the order of the components
    private void place() {
        if (entity() != null)
            entity().setShake(offset.x, offset.y);
    }
}
