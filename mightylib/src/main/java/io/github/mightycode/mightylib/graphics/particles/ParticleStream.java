package io.github.mightycode.mightylib.graphics.particles;

import io.github.mightycode.mightylib.utils.internal.Durations;

/**
 * An effect that emits continuously ({@link Particles2D#stream}): the game moves it, changes its rate, stops and
 * starts it, and closes it when it no longer needs it. Main thread of the engine.
 */
public final class ParticleStream {
    // What an emitter of the effect keeps from one step to the next
    static final class Run {
        EmitterState state;
        // What is left to emit before its next birth, in particles born on average; 0 when not drawn yet
        double untilBirth;
        // Seconds it has emitted for since its start
        double elapsed;
        // The particles that follow this stream (local space)
        ParticlePool local;

        // Whether it has emitted for the whole duration of its emitter
        boolean isOver() {
            return Durations.IsOver(state.emitter.duration() - elapsed);
        }
    }

    final Particles2D particles;
    // Written in its particles; 0 for a stream of a burst
    final int number;
    EffectState effect;
    int generation = -1;
    Run[] runs = new Run[0];
    int runCount;
    final ParticleOptions options = new ParticleOptions();

    private float x;
    private float y;
    float previousX;
    float previousY;
    private int jumps;
    private float rate = 1f;
    private float timeScale = 1f;
    // Its particles have left those of the other streams, at the last step
    boolean apart;
    boolean emitting;
    boolean closed;
    // Made by a burst for its emitters that last: closed by itself when they are done
    boolean ofBurst;

    ParticleStream(Particles2D particles, int number) {
        this.particles = particles;
        this.number = number;
    }

    void place(float x, float y) {
        this.x = x;
        this.y = y;
        previousX = x;
        previousY = y;
    }

    /**
     * Moves the emitter: its next particles are born along the way from where it was at the last step, and those
     * placed from it ({@link EParticleSpace#LOCAL}) move with it.
     *
     * @throws IllegalArgumentException when the position is not finite
     */
    public ParticleStream setPosition(float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y))
            throw new IllegalArgumentException("a finite position expected, got " + x + ", " + y);
        this.x = x;
        this.y = y;
        return this;
    }

    /**
     * Moves the emitter at once: no particle is born on the way, and those placed from it jump with it.
     *
     * @throws IllegalArgumentException when the position is not finite
     */
    public ParticleStream teleport(float x, float y) {
        setPosition(x, y);
        previousX = x;
        previousY = y;
        ++jumps;
        return this;
    }

    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    int jumps() {
        return jumps;
    }

    /**
     * Multiplies the rates of the emitters of the effect: 1 (by default) for those of the effect, 0 for no birth.
     *
     * @throws IllegalArgumentException when the scale is negative or not finite
     */
    public ParticleStream setRate(float scale) {
        if (!(scale >= 0) || Float.isInfinite(scale))
            throw new IllegalArgumentException("a rate scale of 0 or more expected, got " + scale);
        rate = scale;
        return this;
    }

    /** What multiplies the rates of the emitters of the effect. */
    public float rate() {
        return rate;
    }

    /**
     * Slows down or speeds up this stream alone, over the speed of its particles: its births, and the life and the
     * moves of its particles, those already born included; at 0 they stand still. Once closed, its particles end
     * their life at its speed, at the normal one if it was 0.
     *
     * @param scale 1 by default, 0 or more, from the next step
     * @throws IllegalArgumentException when the scale is negative or not finite
     */
    public ParticleStream setTimeScale(float scale) {
        if (!(scale >= 0) || Float.isInfinite(scale))
            throw new IllegalArgumentException("a time scale of 0 or more expected, got " + scale);
        timeScale = scale;
        return this;
    }

    /** The speed of the time of this stream alone, 1 by default ({@link #setTimeScale}). */
    public float timeScale() {
        return timeScale;
    }

    /**
     * Added to the speed of each particle at its birth, in units per second: the speed of what carries the emitter.
     *
     * @throws IllegalArgumentException when the velocity is not finite
     */
    public ParticleStream setVelocity(float x, float y) {
        options.velocity(x, y);
        return this;
    }

    /**
     * The rectangle its next particles are born in, centered on the emitter, as {@link ParticleOptions#fill}: the
     * rates and the bursts of the effect count for one square unit.
     *
     * @throws IllegalArgumentException when a size is negative or not finite
     */
    public ParticleStream setFill(float width, float height) {
        options.fill(width, height);
        return this;
    }

    /** Its next particles are born in the shape of their emitter again, after a {@link #setFill}. */
    public ParticleStream noFill() {
        options.noFill();
        return this;
    }

    /**
     * The layer its next particles are born at (the layers of the emitters are added to it); those alive keep
     * theirs, but those placed from it ({@link EParticleSpace#LOCAL}) follow it.
     */
    public ParticleStream setLayer(int layer) {
        options.layer(layer);
        return this;
    }

    /**
     * The depth its next particles are born at; those alive keep theirs, but those placed from it
     * ({@link EParticleSpace#LOCAL}) follow it.
     *
     * @throws IllegalArgumentException when the depth is not finite
     */
    public ParticleStream setDepth(float depth) {
        options.depth(depth);
        return this;
    }

    /**
     * Starts to emit again after a {@link #stop()}: the bursts of the emitters are born at once, their durations
     * start again, without warm-up. Does nothing while it emits, or once closed.
     */
    public ParticleStream start() {
        if (!emitting && !closed)
            particles.start(this, false);
        return this;
    }

    /** Stops the births; the particles alive end their life. Does nothing when already stopped. */
    public ParticleStream stop() {
        emitting = false;
        return this;
    }

    /** Whether it gives birth to particles: started, and an emitter at least still within its duration. */
    public boolean isEmitting() {
        if (!emitting || closed)
            return false;
        for (int i = 0; i < runCount; ++i) {
            if (runs[i].state.emitter.rate() > 0 && !runs[i].isOver())
                return true;
        }
        return false;
    }

    /**
     * Stops it for good and lets its particles end their life, those placed from it where it is left. To call when
     * the game no longer needs it: a stream that is never closed is kept by its particles.
     */
    public void close() {
        if (closed)
            return;
        // Left by the next step of the simulation; its particles end their life
        emitting = false;
        closed = true;
    }

    /** {@link #close()}, and the particles placed from it ({@link EParticleSpace#LOCAL}) are removed at once. */
    public void remove() {
        close();
        particles.removeLocal(this);
    }

    public boolean isClosed() {
        return closed;
    }
}
