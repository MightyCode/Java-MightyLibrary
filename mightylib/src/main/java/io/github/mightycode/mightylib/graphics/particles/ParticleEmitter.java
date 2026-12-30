package io.github.mightycode.mightylib.graphics.particles;

import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.utils.math.FloatCurve;
import io.github.mightycode.mightylib.utils.math.FloatRange;
import io.github.mightycode.mightylib.utils.math.color.ColorGradient;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * One emitter of a {@link ParticleEffect}: how many particles it gives birth to, where, and how each one lives
 * (speed, gravity, size, color, image, collisions). Read from a file or built by the code ({@link #builder()}).
 * Immutable. Lengths in units of the world, y downwards; times in seconds; angles in radians, 0 to the right, a
 * quarter turn downwards.
 */
public final class ParticleEmitter {
    /** The longest {@link #warmUp()}, in seconds. */
    public static final float MAX_WARM_UP = 10;

    private static final float TURN = (float) (2 * Math.PI);

    private final FloatRange burst;
    private final float rate;
    private final boolean regular;
    private final float duration;
    private final float warmUp;
    private final IEmissionShape shape;
    private final FloatRange lifetime;
    private final FloatRange speed;
    private final FloatRange direction;
    private final FloatRange gravityX;
    private final FloatRange gravityY;
    private final float drag;
    private final FloatRange size;
    private final FloatCurve scale;
    private final ColorGradient color;
    private final FloatCurve alpha;
    private final FloatRange rotation;
    private final FloatRange spin;
    private final String texture;
    private final int[] regions;
    private final String animation;
    private final String clip;
    private final EBlendMode blend;
    private final ELightReception2D light;
    private final int layer;
    private final EParticleSpace space;
    private final int capacity;
    private final EWhenFull whenFull;
    private final EParticleCollision collision;
    private final float bounce;
    private final String then;
    private final List<IParticleBehavior> behaviors;

    private ParticleEmitter(Builder builder) {
        burst = builder.burst;
        rate = builder.rate;
        regular = builder.regular;
        duration = builder.duration;
        warmUp = builder.warmUp;
        shape = builder.shape;
        lifetime = builder.lifetime;
        speed = builder.speed;
        direction = builder.direction;
        gravityX = builder.gravityX;
        gravityY = builder.gravityY;
        drag = builder.drag;
        size = builder.size;
        scale = builder.scale;
        color = builder.color;
        alpha = builder.alpha;
        rotation = builder.rotation;
        spin = builder.spin;
        texture = builder.texture;
        regions = new int[builder.regions.size()];
        for (int i = 0; i < regions.length; ++i)
            regions[i] = builder.regions.get(i);
        animation = builder.animation;
        clip = builder.clip;
        blend = builder.blend;
        light = builder.light;
        layer = builder.layer;
        space = builder.space;
        capacity = builder.capacity;
        whenFull = builder.whenFull;
        collision = builder.collision;
        bounce = builder.bounce;
        then = builder.then;
        behaviors = List.copyOf(builder.behaviors);
    }

    public static Builder builder() {
        return new Builder();
    }

    /** How many particles are born at once when the emitter starts, rounded; 0 for none. */
    public FloatRange burst() {
        return burst;
    }

    /** Particles born per second on average while the emitter emits; 0 for none. */
    public float rate() {
        return rate;
    }

    /** Whether its particles are born at equal intervals instead of by chance. */
    public boolean isRegular() {
        return regular;
    }

    /** How long the emitter emits at its {@link #rate()}, in seconds; infinite by default. */
    public float duration() {
        return duration;
    }

    /** Seconds simulated at once when a continuous emitter starts, so that it looks already running. */
    public float warmUp() {
        return warmUp;
    }

    public IEmissionShape shape() {
        return shape;
    }

    /** How long a particle lives, in seconds; {@code null} for a particle that never ends by itself. */
    public FloatRange lifetime() {
        return lifetime;
    }

    /** The speed of a particle at its birth, in units per second. */
    public FloatRange speed() {
        return speed;
    }

    /** Where a particle goes at its birth, in radians; {@code null} for the directions of the {@link #shape()}. */
    public FloatRange direction() {
        return direction;
    }

    /** The gravity of a particle, drawn at its birth, in units per second squared. */
    public FloatRange gravityX() {
        return gravityX;
    }

    /** The gravity of a particle, drawn at its birth, in units per second squared, downwards. */
    public FloatRange gravityY() {
        return gravityY;
    }

    /** The part of its speed a particle loses per second by friction; 0 for none. */
    public float drag() {
        return drag;
    }

    /**
     * The width of a particle at its birth, its height following the shape of its image; {@code null} for the size
     * of its image in pixels, 1 without image.
     */
    public FloatRange size() {
        return size;
    }

    /** What multiplies the size of a particle over its life. */
    public FloatCurve scale() {
        return scale;
    }

    /** The color of a particle over its life, which tints its image. */
    public ColorGradient color() {
        return color;
    }

    /** What multiplies the alpha of the {@link #color()} over the life of a particle. */
    public FloatCurve alpha() {
        return alpha;
    }

    /** The turn of a particle at its birth, in radians. */
    public FloatRange rotation() {
        return rotation;
    }

    /** How fast a particle turns, in radians per second. */
    public FloatRange spin() {
        return spin;
    }

    /** The name of the texture of the particles; {@code null} for a plain color or the texture of an animation. */
    public String texture() {
        return texture;
    }

    /** How many regions of the {@link #texture()} a particle draws its image from; 0 for the whole texture. */
    public int regionCount() {
        return regions.length / 4;
    }

    /** The left of region {@code index}, in pixels of the texture. */
    public int regionX(int index) {
        return regions[index * 4];
    }

    /** The top of region {@code index}, in pixels of the texture. */
    public int regionY(int index) {
        return regions[index * 4 + 1];
    }

    public int regionWidth(int index) {
        return regions[index * 4 + 2];
    }

    public int regionHeight(int index) {
        return regions[index * 4 + 3];
    }

    /** The name of the set of animations of the {@link #clip()}; {@code null} without clip. */
    public String animation() {
        return animation;
    }

    /** The name of the clip each particle plays from its birth; {@code null} without clip. */
    public String clip() {
        return clip;
    }

    public EBlendMode blend() {
        return blend;
    }

    public ELightReception2D light() {
        return light;
    }

    /** Added to the layer given by the game when the effect is played. */
    public int layer() {
        return layer;
    }

    public EParticleSpace space() {
        return space;
    }

    /** How many particles of this emitter live together, in each of its groups of the same layer, depth and frame. */
    public int capacity() {
        return capacity;
    }

    public EWhenFull whenFull() {
        return whenFull;
    }

    public EParticleCollision collision() {
        return collision;
    }

    /** The part of its speed a particle keeps when it bounces, from 0 to 1. */
    public float bounce() {
        return bounce;
    }

    /** The name of the emitter of the same effect that starts where a particle ends; {@code null} for none. */
    public String then() {
        return then;
    }

    /** Read-only. */
    public List<IParticleBehavior> behaviors() {
        return behaviors;
    }

    // What tells two emitters apart, in the order of the fields
    private Object[] fields() {
        return new Object[]{burst, rate, regular, duration, warmUp, shape, lifetime, speed, direction, gravityX,
                gravityY, drag, size, scale, color, alpha, rotation, spin, texture, animation, clip, blend, light,
                layer, space, capacity, whenFull, collision, bounce, then, behaviors};
    }

    @Override
    public boolean equals(Object other) {
        if (this == other)
            return true;
        if (!(other instanceof ParticleEmitter))
            return false;
        ParticleEmitter emitter = (ParticleEmitter) other;
        return Arrays.equals(regions, emitter.regions) && Arrays.equals(fields(), emitter.fields());
    }

    @Override
    public int hashCode() {
        return 31 * Arrays.hashCode(fields()) + Arrays.hashCode(regions);
    }

    @Override
    public String toString() {
        return "ParticleEmitter" + Arrays.toString(fields()) + " regions " + Arrays.toString(regions);
    }

    /**
     * Builds a {@link ParticleEmitter}; every setter refuses a value out of its bounds by an
     * {@link IllegalArgumentException}.
     */
    public static final class Builder {
        private FloatRange burst = FloatRange.of(0);
        private float rate;
        private boolean regular;
        private float duration = Float.POSITIVE_INFINITY;
        private float warmUp;
        private IEmissionShape shape = EmissionShapes.point();
        private FloatRange lifetime = FloatRange.of(1);
        private FloatRange speed = FloatRange.of(0);
        private FloatRange direction;
        private FloatRange gravityX = FloatRange.of(0);
        private FloatRange gravityY = FloatRange.of(0);
        private float drag;
        private FloatRange size;
        private FloatCurve scale = FloatCurve.constant(1);
        private ColorGradient color = ColorGradient.constant(new Vector4f(1));
        private FloatCurve alpha = FloatCurve.constant(1);
        private FloatRange rotation = FloatRange.of(0);
        private FloatRange spin = FloatRange.of(0);
        private String texture;
        private final List<Integer> regions = new ArrayList<>();
        private String animation;
        private String clip;
        private EBlendMode blend = EBlendMode.ALPHA;
        private ELightReception2D light = ELightReception2D.INHERIT;
        private int layer;
        private EParticleSpace space = EParticleSpace.WORLD;
        private int capacity = 256;
        private EWhenFull whenFull = EWhenFull.REFUSE;
        private EParticleCollision collision = EParticleCollision.NONE;
        private float bounce = 0.5f;
        private String then;
        private final List<IParticleBehavior> behaviors = new ArrayList<>();

        private Builder() {}

        /** {@link #burst(float, float)} of an exact count. */
        public Builder burst(int count) {
            return burst(count, count);
        }

        /** How many particles are born at once when the emitter starts, drawn between the two and rounded. */
        public Builder burst(float min, float max) {
            if (!(min >= 0))
                throw new IllegalArgumentException("a burst of 0 particles or more expected, got " + min);
            burst = FloatRange.of(min, max);
            return this;
        }

        /**
         * How likely a birth is at each moment while the emitter emits: the particles born per second on average, at
         * irregular intervals drawn at random; 0 (by default) for none.
         */
        public Builder rate(float perSecond) {
            rate = AtLeastZero(perSecond, "a rate of 0 or more");
            return this;
        }

        /** Its particles are born at equal intervals, exactly at its rate: tracks left on the way, a beat. */
        public Builder regular() {
            regular = true;
            return this;
        }

        /**
         * How long the emitter emits at its rate, in seconds; without one (by default) it emits until stopped, and
         * only a continuous emitter plays it.
         */
        public Builder duration(float seconds) {
            duration = AboveZero(seconds, "a duration above 0");
            return this;
        }

        /** Seconds simulated at once when a continuous emitter starts, {@link #MAX_WARM_UP} at most; 0 by default. */
        public Builder warmUp(float seconds) {
            if (!(seconds >= 0 && seconds <= MAX_WARM_UP))
                throw new IllegalArgumentException("a warm-up from 0 to " + MAX_WARM_UP + " seconds expected, got "
                        + seconds);
            warmUp = seconds;
            return this;
        }

        /** Where the particles are born; on the emitter by default ({@link EmissionShapes#point()}). */
        public Builder shape(IEmissionShape shape) {
            this.shape = Objects.requireNonNull(shape, "shape");
            return this;
        }

        /** {@link #lifetime(float, float)} of an exact time. */
        public Builder lifetime(float seconds) {
            return lifetime(seconds, seconds);
        }

        /** How long a particle lives, in seconds, drawn between the two; 1 by default. */
        public Builder lifetime(float min, float max) {
            AboveZero(min, "a lifetime above 0");
            lifetime = FloatRange.of(min, max);
            return this;
        }

        /** The particles never end by themselves: marks left on the ground, replaced by the newer ones. */
        public Builder infiniteLifetime() {
            lifetime = null;
            return this;
        }

        /** {@link #speed(float, float)} of an exact speed. */
        public Builder speed(float unitsPerSecond) {
            return speed(unitsPerSecond, unitsPerSecond);
        }

        /** The speed of a particle at its birth, drawn between the two; 0 by default. */
        public Builder speed(float min, float max) {
            speed = FloatRange.of(min, max);
            return this;
        }

        /**
         * Where a particle goes at its birth, an angle drawn between the two (a cone), in radians: 0 to the right, a
         * quarter turn downwards. By default, the direction its shape gives.
         */
        public Builder direction(float minRadians, float maxRadians) {
            direction = FloatRange.of(minRadians, maxRadians);
            return this;
        }

        /** {@link #gravity(FloatRange, FloatRange)} of the same gravity for every particle. */
        public Builder gravity(float x, float y) {
            if (!Float.isFinite(x) || !Float.isFinite(y))
                throw new IllegalArgumentException("a finite gravity expected, got " + x + ", " + y);
            return gravity(FloatRange.of(x), FloatRange.of(y));
        }

        /**
         * The gravity of a particle, each axis drawn on its own at its birth: grains of dust that fall each at its own
         * pace. In units per second squared, y downwards; none by default.
         */
        public Builder gravity(FloatRange x, FloatRange y) {
            gravityX = Objects.requireNonNull(x, "x");
            gravityY = Objects.requireNonNull(y, "y");
            return this;
        }

        /** The part of its speed a particle loses per second by friction; 0 (by default) for none. */
        public Builder drag(float perSecond) {
            drag = AtLeastZero(perSecond, "a drag of 0 or more");
            return this;
        }

        /** {@link #size(float, float)} of an exact size. */
        public Builder size(float width) {
            return size(width, width);
        }

        /**
         * The width of a particle at its birth, drawn between the two, its height following the shape of its image.
         * By default, the size of its image in pixels, 1 without image.
         */
        public Builder size(float min, float max) {
            AtLeastZero(min, "a size of 0 or more");
            size = FloatRange.of(min, max);
            return this;
        }

        /** What multiplies the size of a particle over its life; 1 by default. */
        public Builder scale(FloatCurve scale) {
            this.scale = Objects.requireNonNull(scale, "scale");
            return this;
        }

        /** {@link #color(ColorGradient)} of one color. */
        public Builder color(Vector4f color) {
            return color(ColorGradient.constant(color));
        }

        /** The color of a particle over its life, which tints its image; white by default. */
        public Builder color(ColorGradient color) {
            this.color = Objects.requireNonNull(color, "color");
            return this;
        }

        /** What multiplies the alpha of the color over the life of a particle; 1 by default. */
        public Builder alpha(FloatCurve alpha) {
            this.alpha = Objects.requireNonNull(alpha, "alpha");
            return this;
        }

        /** The turn of a particle at its birth, drawn between the two, in radians; 0 by default. */
        public Builder rotation(float minRadians, float maxRadians) {
            rotation = FloatRange.of(minRadians, maxRadians);
            return this;
        }

        /** How fast a particle turns, drawn between the two, in radians per second; 0 by default. */
        public Builder spin(float minRadiansPerSecond, float maxRadiansPerSecond) {
            spin = FloatRange.of(minRadiansPerSecond, maxRadiansPerSecond);
            return this;
        }

        /**
         * The texture of the particles, by its name in the resources: the whole of it, or the regions added by
         * {@link #region}. Without texture nor animation, a particle is a square of its color.
         */
        public Builder texture(String name) {
            texture = Name(name, "texture");
            return this;
        }

        /**
         * Adds a region of the texture, in pixels from its top left corner; each particle draws one of the regions
         * at random at its birth.
         */
        public Builder region(int x, int y, int width, int height) {
            if (x < 0 || y < 0 || width < 1 || height < 1)
                throw new IllegalArgumentException("a region inside its texture, of 1 pixel or more, expected, got "
                        + x + ", " + y + ", " + width + ", " + height);
            regions.add(x);
            regions.add(y);
            regions.add(width);
            regions.add(height);
            return this;
        }

        /**
         * Each particle plays this clip of a set of animations of the resources from its birth, on the texture of
         * the set; a clip that ends keeps its last frame.
         */
        public Builder animation(String set, String clip) {
            animation = Name(set, "set of animations");
            this.clip = Name(clip, "clip");
            return this;
        }

        /** {@link EBlendMode#ALPHA} (by default) or {@link EBlendMode#ADDITIVE}. */
        public Builder blend(EBlendMode blend) {
            if (blend != EBlendMode.ALPHA && blend != EBlendMode.ADDITIVE)
                throw new IllegalArgumentException("particles blend by ALPHA or ADDITIVE, got " + blend);
            this.blend = blend;
            return this;
        }

        /** How the particles receive the 2D light; {@link ELightReception2D#INHERIT} by default, as a sprite. */
        public Builder light(ELightReception2D light) {
            this.light = Objects.requireNonNull(light, "light");
            return this;
        }

        /** Added to the layer given by the game when the effect is played; 0 by default. */
        public Builder layer(int offset) {
            layer = offset;
            return this;
        }

        /** {@link EParticleSpace#WORLD} by default. */
        public Builder space(EParticleSpace space) {
            this.space = Objects.requireNonNull(space, "space");
            return this;
        }

        /**
         * How many particles of this emitter live together, in each of its groups of the same layer, depth and
         * frame; 256 by default. Their memory is taken at once. A group grows above it for the particles born over
         * an area ({@link ParticleOptions#fill}).
         */
        public Builder capacity(int particles) {
            if (particles < 1)
                throw new IllegalArgumentException("a capacity of 1 particle or more expected, got " + particles);
            capacity = particles;
            return this;
        }

        /** {@link EWhenFull#REFUSE} by default. */
        public Builder whenFull(EWhenFull whenFull) {
            this.whenFull = Objects.requireNonNull(whenFull, "whenFull");
            return this;
        }

        /** {@link EParticleCollision#NONE} by default. */
        public Builder collision(EParticleCollision collision) {
            this.collision = Objects.requireNonNull(collision, "collision");
            return this;
        }

        /** The part of its speed a particle keeps when it bounces, from 0 to 1; 0.5 by default. */
        public Builder bounce(float kept) {
            if (!(kept >= 0 && kept <= 1))
                throw new IllegalArgumentException("a bounce from 0 to 1 expected, got " + kept);
            bounce = kept;
            return this;
        }

        /**
         * The emitter of the same effect that starts where each particle ends, by its burst: its particles take the
         * place, the turn and the tint of the one that ended, and its size and its image unless they have their own.
         * {@code null} (by default) for none.
         */
        public Builder then(String emitter) {
            then = emitter == null ? null : Name(emitter, "emitter");
            return this;
        }

        /** Adds a behavior run at each step on the particles, after the ones before it. */
        public Builder behavior(IParticleBehavior behavior) {
            behaviors.add(Objects.requireNonNull(behavior, "behavior"));
            return this;
        }

        /**
         * @throws IllegalArgumentException when the emitter gives birth to nothing (no burst nor rate), or names
         *                                  both a texture and an animation, or regions without texture
         */
        public ParticleEmitter build() {
            if (burst.max() < 0.5f && rate == 0)
                throw new IllegalArgumentException("an emitter needs a burst or a rate: it gives birth to nothing");
            if (texture != null && animation != null)
                throw new IllegalArgumentException("an emitter draws a texture (" + texture + ") or an animation ("
                        + animation + "), not both");
            if (texture == null && !regions.isEmpty())
                throw new IllegalArgumentException("regions without the texture they are read from");
            if (direction != null && direction.max() - direction.min() > TURN + 1e-3f)
                throw new IllegalArgumentException("directions of more than a full turn: " + direction);
            return new ParticleEmitter(this);
        }

        private static float AtLeastZero(float value, String expected) {
            if (!(value >= 0) || Float.isInfinite(value))
                throw new IllegalArgumentException(expected + " expected, got " + value);
            return value;
        }

        private static float AboveZero(float value, String expected) {
            if (!(value > 0) || Float.isInfinite(value))
                throw new IllegalArgumentException(expected + " expected, got " + value);
            return value;
        }

        private static String Name(String name, String what) {
            if (name == null || name.isEmpty())
                throw new IllegalArgumentException("the name of a " + what + " expected, got " + name);
            return name;
        }
    }
}
