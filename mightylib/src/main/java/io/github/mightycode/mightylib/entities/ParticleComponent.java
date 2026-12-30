package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.particles.ParticleOptions;
import io.github.mightycode.mightylib.graphics.particles.ParticleStream;
import io.github.mightycode.mightylib.graphics.particles.internal.ParticlesAccess;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.Objects;

/**
 * Carries a particle effect with its entity: a stream of the particles of its world ({@link EntityWorld#particles})
 * that follows the entity at each update, from its middle or an offset. An inactive entity no longer emits; active
 * again, its effect goes on as if it had not stopped: the particles that would have been born in the last seconds, up
 * to the warm-up of their emitter, are there. A removed one no longer emits: its particles end their life where they
 * are, but those placed from the emitter leave with it. The stream starts once the effect is loaded, the entity active
 * and the component not stopped. It goes at the speed of its entity ({@link Entity#setTimeScale},
 * {@link ParticleStream#setTimeScale}).
 */
public final class ParticleComponent extends EntityComponent {
    private final ParticleEffectData effect;
    // null: at the layer and the depth of the entity, followed at each update
    private final ParticleOptions options;
    // From the top left corner of the entity, units; centered: the middle of the entity
    private float offsetX;
    private float offsetY;
    private boolean centered = true;
    // Its particles are born all over the box of the entity
    private boolean fills;
    private boolean emitting = true;
    private float rate = 1f;
    // The world it joined (onAdded), to leave it at onRemoved
    private EntityWorld world;
    private ParticleStream stream;
    // Stopped because its entity is inactive, not by the game
    private boolean asleep;
    // Seconds of its entity since then
    private double absence;
    // Stopped and started again by the game meanwhile: its effect starts at the beginning
    private boolean restarts;
    // The version of the effect the particles refused, told once; -1 for none
    private int refusedVersion = -1;

    /**
     * Carries this effect, at the layer and the depth of the entity.
     *
     * @throws NullPointerException when the effect is null
     */
    public ParticleComponent(ParticleEffectData effect) {
        this.effect = Objects.requireNonNull(effect, "effect");
        options = null;
    }

    /**
     * Carries this effect, played with these options (read when the stream starts): its own layer and depth, a
     * tint, a frame.
     *
     * @throws NullPointerException when the effect or the options are null
     */
    public ParticleComponent(ParticleEffectData effect, ParticleOptions options) {
        this.effect = Objects.requireNonNull(effect, "effect");
        this.options = Objects.requireNonNull(options, "options");
    }

    public ParticleEffectData effect() {
        return effect;
    }

    /**
     * The stream that follows the entity; {@code null} out of a world, and until it first emits. One closed by the
     * game ({@link io.github.mightycode.mightylib.graphics.particles.Particles2D#clear}) is made again at the next
     * update: {@link #stop()} to no longer emit.
     */
    public ParticleStream stream() {
        return stream;
    }

    /** Places the emitter at this offset from the top left corner of the entity, in units, instead of its middle. */
    public ParticleComponent setOffset(float offsetX, float offsetY) {
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        centered = false;
        return this;
    }

    /** Places the emitter at the middle of the entity again (the default). */
    public ParticleComponent centerOnEntity() {
        centered = true;
        return this;
    }

    /**
     * Fills the box of the entity, whatever its offset: the particles are born all over it, and the rates and the
     * bursts of the effect count for one square unit ({@link ParticleOptions#fill}). Read again at each update: an
     * entity that grows has more particles, at the same density.
     *
     * @param fills false (by default) for the shape of the emitters
     */
    public ParticleComponent setFill(boolean fills) {
        if (this.fills && !fills && stream != null)
            stream.noFill();
        this.fills = fills;
        return this;
    }

    /** Whether the particles are born all over the box of the entity. */
    public boolean isFilling() {
        return fills;
    }

    /** Emits again after a {@link #stop()}: the bursts of the effect are born again. Emits by default. */
    public ParticleComponent start() {
        if (stream != null && !asleep)
            stream.start();
        else if (!emitting)
            restarts = true;
        emitting = true;
        return this;
    }

    /** Stops the births; the particles alive end their life. */
    public ParticleComponent stop() {
        emitting = false;
        if (stream != null)
            stream.stop();
        return this;
    }

    /** Whether the game lets it emit ({@link #start}, {@link #stop}), whatever its entity does. */
    public boolean isEmitting() {
        return emitting;
    }

    /**
     * Multiplies the rates of the emitters of the effect: 1 by default, 0 for no birth.
     *
     * @throws IllegalArgumentException when the scale is negative or not finite
     */
    public ParticleComponent setRate(float scale) {
        if (!(scale >= 0) || Float.isInfinite(scale))
            throw new IllegalArgumentException("a rate scale of 0 or more expected, got " + scale);
        rate = scale;
        if (stream != null)
            stream.setRate(scale);
        return this;
    }

    public float rate() {
        return rate;
    }

    @Override
    protected void onAdded(Entity entity) {
        world = Objects.requireNonNull(entity.world(), "world");
        world.addParticles(this);
    }

    @Override
    protected void onRemoved() {
        if (world != null) {
            world.removeParticles(this);
            world = null;
        }
        if (stream != null) {
            stream.remove();
            stream = null;
        }
        asleep = false;
        restarts = false;
    }

    // Called by its world after each update of its entities, active or not: the stream goes where the entity is
    void follow(float seconds) {
        Entity entity = entity();
        if (entity == null || world == null)
            return;
        float x = entity.x() + (centered || fills ? entity.width() * 0.5f : offsetX);
        float y = entity.y() + (centered || fills ? entity.height() * 0.5f : offsetY);
        float timeScale = entity.totalTimeScale();
        if (stream != null && stream.isClosed()) {
            stream = null;
            asleep = false;
        }
        if (stream == null) {
            // Made when it first emits: its bursts are born and its warm-up runs at once
            if (!emitting || !entity.isActive() || effect.effect() == null || effect.hasFailed()
                    || effect.getVersion() == refusedVersion)
                return;
            ParticleOptions played = options != null ? options
                    : new ParticleOptions().layer(entity.layer()).depth(entity.depth());
            try {
                stream = ParticlesAccess.particles().stream(world.particles(), effect, x, y, played, rate, timeScale,
                        fills ? entity.width() : -1, fills ? entity.height() : -1);
            } catch (IllegalArgumentException e) {
                // The entity lives without them, until a new version of the effect
                refusedVersion = effect.getVersion();
                Logger.Error(Logger.CATEGORY_ENTITIES, "Entity " + entity + ": it emits no particles, "
                        + e.getMessage());
                return;
            }
            restarts = false;
        }
        stream.setTimeScale(timeScale);
        stream.setPosition(x, y);
        if (fills)
            stream.setFill(entity.width(), entity.height());
        if (options == null)
            stream.setLayer(entity.layer()).setDepth(entity.depth());
        // Out of the active area: nothing is born until it comes back
        boolean sleeps = !entity.isActive();
        if (sleeps != asleep) {
            asleep = sleeps;
            if (sleeps) {
                stream.stop();
                absence = 0;
                restarts = false;
            } else if (emitting && restarts) {
                stream.start();
            } else if (emitting) {
                ParticlesAccess.particles().wake(stream, absence);
            }
        }
        if (sleeps)
            absence += seconds * timeScale;
    }
}
