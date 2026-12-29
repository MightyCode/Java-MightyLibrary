package io.github.mightycode.mightylib.graphics.particles;

import org.joml.Vector4f;

/**
 * The options of an effect played by {@link Particles2D#burst} or {@link Particles2D#stream}: its place in the
 * drawing order, its turn, its size, its tint, the image of its particles, the area they fill, the speed added to them
 * and the frame that carries them. Read at each call: one instance can serve many effects.
 */
public final class ParticleOptions {
    // The options of an effect played without any
    static final ParticleOptions NONE = new ParticleOptions();

    private int layer;
    private float depth;
    private float rotation;
    private float scaleX = 1f;
    private float scaleY = 1f;
    private int tint = -1;
    private float velocityX;
    private float velocityY;
    private ParticleFrame2D frame;
    private String clip;
    private int region = -1;
    // Below 0 for none
    private float fillWidth = -1;
    private float fillHeight = -1;

    /** The layer the layers of the emitters are added to; 0 by default. */
    public ParticleOptions layer(int layer) {
        this.layer = layer;
        return this;
    }

    /**
     * The depth of the particles in their layer; 0 by default. At the same layer and depth, particles are drawn
     * after the entities.
     *
     * @throws IllegalArgumentException when the depth is not finite
     */
    public ParticleOptions depth(float depth) {
        if (!Float.isFinite(depth))
            throw new IllegalArgumentException("a finite depth expected, got " + depth);
        this.depth = depth;
        return this;
    }

    /**
     * Turns the effect around its point: the places of birth, the directions and the particles themselves, in
     * radians (a quarter turn brings the right downwards); 0 by default.
     *
     * @throws IllegalArgumentException when the angle is not finite
     */
    public ParticleOptions rotation(float radians) {
        if (!Float.isFinite(radians))
            throw new IllegalArgumentException("a finite rotation expected, got " + radians);
        rotation = radians;
        return this;
    }

    /** {@link #scale(float, float)}, the same on both axes. */
    public ParticleOptions scale(float scale) {
        return scale(scale, scale);
    }

    /**
     * Multiplies the size of the particles and of the shapes they are born in, 1 by default.
     *
     * @throws IllegalArgumentException when a scale is not above 0 or not finite
     */
    public ParticleOptions scale(float x, float y) {
        if (!(x > 0) || !(y > 0) || Float.isInfinite(x) || Float.isInfinite(y))
            throw new IllegalArgumentException("a scale above 0 expected, got " + x + ", " + y);
        scaleX = x;
        scaleY = y;
        return this;
    }

    /** {@link #tint(float, float, float, float)} of a color, copied. */
    public ParticleOptions tint(Vector4f color) {
        return tint(color.x, color.y, color.z, color.w);
    }

    /**
     * Multiplies the color of the particles, each component from 0 to 1 (clamped), kept with a precision of 1/255;
     * white by default.
     */
    public ParticleOptions tint(float red, float green, float blue, float alpha) {
        tint = ParticleBuffer.Pack(red, green, blue, alpha);
        return this;
    }

    /**
     * Added to the speed of each particle at its birth, in units per second: the speed of what throws them;
     * (0, 0) by default.
     *
     * @throws IllegalArgumentException when the velocity is not finite
     */
    public ParticleOptions velocity(float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y))
            throw new IllegalArgumentException("a finite velocity expected, got " + x + ", " + y);
        velocityX = x;
        velocityY = y;
        return this;
    }

    /**
     * The frame that carries the particles of the emitters placed in {@link EParticleSpace#FRAME}; required by an
     * effect that has one.
     *
     * @param frame null for none
     */
    public ParticleOptions frame(ParticleFrame2D frame) {
        this.frame = frame;
        return this;
    }

    /**
     * The clip the particles play instead of the one of their emitter: one effect for many images, each burst choosing
     * its own. Each emitter with a set of animations that has this clip plays it, the others keep their image; a
     * follow-up without image of its own keeps the clip of the particle it follows.
     *
     * @param name {@code null} (by default) for the clip of the emitter
     */
    public ParticleOptions clip(String name) {
        clip = name;
        return this;
    }

    /**
     * The region all the particles draw instead of one drawn at random for each: its index, from 0, in the regions of
     * their emitter. An emitter without this region keeps its image.
     *
     * @param index -1 (by default) for a region drawn at random
     * @throws IllegalArgumentException when the index is below -1
     */
    public ParticleOptions region(int index) {
        if (index < -1)
            throw new IllegalArgumentException("the index of a region, or -1, expected, got " + index);
        region = index;
        return this;
    }

    /**
     * Fills a rectangle centered on the point of the effect, in units: the particles are born all over it instead of
     * in the shape of their emitter, and the rates and the bursts of the emitters count for one square unit. Turned by
     * {@link #rotation(float)}, not scaled; a follow-up keeps its shape and its burst. The groups of these particles
     * grow beyond the capacity of their emitter, up to 16 384, unless they never end by themselves.
     *
     * @param width  0 for no birth
     * @param height 0 for no birth
     * @throws IllegalArgumentException when a size is negative or not finite
     */
    public ParticleOptions fill(float width, float height) {
        if (!(width >= 0) || !(height >= 0) || Float.isInfinite(width) || Float.isInfinite(height))
            throw new IllegalArgumentException("an area of 0 or more expected, got " + width + " by " + height);
        fillWidth = width;
        fillHeight = height;
        return this;
    }

    /** The particles are born in the shape of their emitter again (the default), after a {@link #fill}. */
    public ParticleOptions noFill() {
        fillWidth = -1;
        fillHeight = -1;
        return this;
    }

    int layer() { return layer; }
    float depth() { return depth; }
    float rotation() { return rotation; }
    float scaleX() { return scaleX; }
    float scaleY() { return scaleY; }
    int tint() { return tint; }
    float velocityX() { return velocityX; }
    float velocityY() { return velocityY; }
    ParticleFrame2D frame() { return frame; }
    String clip() { return clip; }
    int region() { return region; }
    boolean fills() { return fillWidth >= 0; }
    float fillWidth() { return fillWidth; }
    float fillHeight() { return fillHeight; }
    // In square units
    float area() { return Math.min(fillWidth * fillHeight, Float.MAX_VALUE); }

    void copy(ParticleOptions other) {
        layer = other.layer;
        depth = other.depth;
        rotation = other.rotation;
        scaleX = other.scaleX;
        scaleY = other.scaleY;
        tint = other.tint;
        velocityX = other.velocityX;
        velocityY = other.velocityY;
        frame = other.frame;
        clip = other.clip;
        region = other.region;
        fillWidth = other.fillWidth;
        fillHeight = other.fillHeight;
    }
}
