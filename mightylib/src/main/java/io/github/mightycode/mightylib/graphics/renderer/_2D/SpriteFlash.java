package io.github.mightycode.mightylib.graphics.renderer._2D;

import io.github.mightycode.mightylib.graphics.renderer.IFlashable;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.Tweening;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

import java.util.Objects;

/**
 * The flash of a sprite over time: one flash of a duration (a hit), or blinks (an invincibility). The game updates it
 * at each tick, then gives it to what it draws ({@link #applyTo}); {@code FlashComponent} does both for an entity.
 * A new flash replaces the one going on.
 */
public final class SpriteFlash {
    // Rounding of the times added at each tick: a flash of 6 ticks ends at the 6th
    private static final double ROUNDING = 1e-5;

    private final Color4f color = new Color4f(1f, 1f, 1f, 1f);
    private boolean active;
    // Seconds since the flash started
    private double elapsed;
    // Seconds it lasts, infinite until stop
    private double duration;
    // Seconds of one blink, 0 for a flash of a duration
    private double period;
    private ETweeningType curveType;
    private ETweeningBehaviour curveBehaviour;

    /**
     * Flashes once: the color alone during these seconds (or faded by the curve), then the sprite unchanged.
     * @param color in sRGB, copied, its alpha ignored
     * @param seconds more than 0
     * @throws IllegalArgumentException for seconds that are 0, negative or not finite
     */
    public void play(Color4f color, float seconds) {
        start(color, 0, checked(seconds, "A flash lasts"));
    }

    /**
     * Blinks until {@link #stop}: the color alone during the first half of each period, from now on, the sprite
     * unchanged during the other half.
     * @param color in sRGB, copied, its alpha ignored
     * @param period the seconds of one blink, more than 0
     * @throws IllegalArgumentException for a period that is 0, negative or not finite
     */
    public void blink(Color4f color, float period) {
        start(color, checked(period, "A blink lasts"), Double.POSITIVE_INFINITY);
    }

    /** {@link #blink(Color4f, float)} during these seconds (more than 0), then the sprite unchanged. */
    public void blink(Color4f color, float period, float seconds) {
        start(color, checked(period, "A blink lasts"), checked(seconds, "The blinks last"));
    }

    private static float checked(float seconds, String what) {
        if (!(seconds > 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException(what + " more than 0 seconds, got " + seconds);
        return seconds;
    }

    private void start(Color4f color, double period, double duration) {
        Objects.requireNonNull(color, "color");
        this.color.set(color.x, color.y, color.z, 1f);
        this.period = period;
        this.duration = duration;
        elapsed = 0;
        active = true;
    }

    /**
     * How the flashes of {@link #play} fade: from the color alone to the sprite unchanged over their duration, along
     * this curve. The blinks have none.
     * @param type {@code null} for no fade: the color alone until the end (the default)
     * @param behaviour ignored without type
     * @return this
     */
    public SpriteFlash setCurve(ETweeningType type, ETweeningBehaviour behaviour) {
        if (type != null)
            Objects.requireNonNull(behaviour, "behaviour");
        curveType = type;
        curveBehaviour = behaviour;
        return this;
    }

    /** Ends the flash at once. */
    public void stop() {
        active = false;
    }

    /** Moves the flash by this time, in seconds; allocates nothing. */
    public void update(float seconds) {
        if (!active)
            return;

        elapsed += seconds;
        if (elapsed >= duration - ROUNDING)
            active = false;
    }

    /** Whether a flash is going on, the normal half of its blinks included. */
    public boolean isActive() {
        return active;
    }

    /** How much of the color is seen now, from 0 (the sprite unchanged) to 1 (the color alone). */
    public float amount() {
        if (!active)
            return 0f;
        if (period > 0)
            return (elapsed + ROUNDING) % period < period / 2 ? 1f : 0f;
        if (curveType == null)
            return 1f;

        float faded = Tweening.Evaluate(curveType, curveBehaviour, (float) elapsed, 0f, 1f, (float) duration);
        return Math.max(0f, Math.min(1f, 1f - faded));
    }

    /** The color of the last flash, white before the first; not to be modified. */
    public Color4f color() {
        return color;
    }

    /** Gives the color and the amount of now to what is drawn: after each update, before the draw. */
    public void applyTo(IFlashable target) {
        float amount = amount();
        if (amount > 0f)
            target.setFlash(color, amount);
        else
            target.clearFlash();
    }
}
