package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.particles.ParticleFrame2D;

/**
 * The options of a one-shot effect ({@link EntityWorld#effect}): the size and the mirrors of its frames, its place in
 * the drawing order, the speed of its clip, and whether it moves, goes with a ground or follows an entity. Read at each call: one instance
 * can serve many effects.
 */
public final class EffectOptions {
    // The options of an effect made without any
    static final EffectOptions NONE = new EffectOptions();

    private float scaleX = 1f;
    private float scaleY = 1f;
    private boolean flipX;
    private boolean flipY;
    private boolean layerSet;
    private int layer;
    private boolean depthSet;
    private float depth;
    private float speed = 1f;
    private float velocityX;
    private float velocityY;
    private ParticleFrame2D frame;
    private Entity carrier;
    private Entity creator;

    /**
     * {@link #scale(float, float)}, the same on both axes.
     *
     * @throws IllegalArgumentException when the scale is not above 0 or not finite
     */
    public EffectOptions scale(float scale) {
        return scale(scale, scale);
    }

    /**
     * Multiplies the size of the frames, their points and boxes with them, 1 by default; nothing changes in an engine
     * without window.
     *
     * @throws IllegalArgumentException when a scale is not above 0 or not finite
     */
    public EffectOptions scale(float x, float y) {
        if (!(x > 0) || !(y > 0) || Float.isInfinite(x) || Float.isInfinite(y))
            throw new IllegalArgumentException("a scale above 0 expected, got " + x + ", " + y);
        scaleX = x;
        scaleY = y;
        return this;
    }

    /**
     * Mirrors the frames left to right (x) and top to bottom (y), their points and boxes with them; an engine without
     * window ignores the vertical mirror.
     */
    public EffectOptions flip(boolean x, boolean y) {
        flipX = x;
        flipY = y;
        return this;
    }

    /** The layer of the effect ({@link Entity#layer()}); by default the one of its creator, else 0. */
    public EffectOptions layer(int layer) {
        this.layer = layer;
        layerSet = true;
        return this;
    }

    /**
     * The depth of the effect in its layer ({@link Entity#depth()}); by default the one of its creator, else 0.
     *
     * @throws IllegalArgumentException when the depth is not finite
     */
    public EffectOptions depth(float depth) {
        if (!Float.isFinite(depth))
            throw new IllegalArgumentException("a finite depth expected, got " + depth);
        this.depth = depth;
        depthSet = true;
        return this;
    }

    /**
     * Multiplies the speed of the clip, 1 by default.
     *
     * @throws IllegalArgumentException when the speed is not above 0 or not finite
     */
    public EffectOptions speed(float speed) {
        if (!(speed > 0) || Float.isInfinite(speed))
            throw new IllegalArgumentException("a speed above 0 expected, got " + speed);
        this.speed = speed;
        return this;
    }

    /**
     * Moves the effect at this velocity, units per second of the clock of its world; (0, 0) by default. In a frame
     * ({@link #frame}), relative to it. An effect either moves or follows an entity ({@link #attachTo}).
     *
     * @throws IllegalArgumentException when the velocity is not finite
     */
    public EffectOptions velocity(float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y))
            throw new IllegalArgumentException("a finite velocity expected, got " + x + ", " + y);
        velocityX = x;
        velocityY = y;
        return this;
    }

    /**
     * The effect goes with this frame, from the point it is made at: an explosion on a ground that speeds up, stops or
     * wraps around ({@code Scroll2D.drive} moves the frame), as the particles of the same frame. Read at each update
     * of the world: move the frame before it. An effect goes with a frame or follows an entity ({@link #attachTo}).
     *
     * @param frame null for none
     */
    public EffectOptions frame(ParticleFrame2D frame) {
        this.frame = frame;
        return this;
    }

    /**
     * The effect follows this entity of its world, from the point it is made at ({@link Entity#attachTo}); it stays in
     * the world when the entity leaves.
     *
     * @param carrier null for none
     */
    public EffectOptions attachTo(Entity carrier) {
        this.carrier = carrier;
        return this;
    }

    /**
     * The effect is made by this entity of its world: in its group (removed with it), at its layer and its depth
     * unless given, and not made at all while this group is removed.
     *
     * @param creator null for none
     */
    public EffectOptions createdBy(Entity creator) {
        this.creator = creator;
        return this;
    }

    float scaleX() { return scaleX; }
    float scaleY() { return scaleY; }
    boolean flipX() { return flipX; }
    boolean flipY() { return flipY; }
    float speed() { return speed; }
    float velocityX() { return velocityX; }
    float velocityY() { return velocityY; }
    ParticleFrame2D frame() { return frame; }
    Entity carrier() { return carrier; }
    Entity creator() { return creator; }

    // The layer given, else the one of the creator, else 0
    int layerOr(int byDefault) { return layerSet ? layer : byDefault; }

    float depthOr(float byDefault) { return depthSet ? depth : byDefault; }
}
