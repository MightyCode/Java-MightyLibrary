package io.github.mightycode.mightylib.graphics.particles;

/**
 * A frame the game moves, which carries the particles of the emitters placed in {@link EParticleSpace#FRAME} and the
 * one-shot effects of a world ({@code EffectOptions.frame}): the ground that scrolls under the marks left on it. A
 * translation only. Given with the options of an effect; one frame can carry many effects.
 */
public final class ParticleFrame2D {
    private float x;
    private float y;
    // Counts the jumps: the particles are then drawn at once at the new place
    private int jumps;

    /**
     * Moves the frame; its particles are drawn smoothly from where it was at the last step of their simulation.
     *
     * @throws IllegalArgumentException when the position is not finite
     */
    public ParticleFrame2D setPosition(float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y))
            throw new IllegalArgumentException("a finite position expected, got " + x + ", " + y);
        this.x = x;
        this.y = y;
        return this;
    }

    /**
     * Moves the frame at once: its particles jump with it instead of sliding there (a ground that wraps around).
     *
     * @throws IllegalArgumentException when the position is not finite
     */
    public ParticleFrame2D teleport(float x, float y) {
        setPosition(x, y);
        ++jumps;
        return this;
    }

    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    /**
     * How many times the frame was moved at once ({@link #teleport}): what follows it by its own means jumps with it
     * when this number changes.
     */
    public int jumps() {
        return jumps;
    }
}
