package io.github.mightycode.mightylib.graphics.particles.internal;

import io.github.mightycode.mightylib.graphics.particles.ParticleOptions;
import io.github.mightycode.mightylib.graphics.particles.ParticleStream;
import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

/** The access of the engine to the package-private members of the particles (AccessSlot). */
public final class ParticlesAccess {
    private ParticlesAccess() {}

    /** Told each group of particles, in the order they are drawn. */
    @FunctionalInterface
    public interface IGroupVisitor {
        /**
         * @param effect   the name of the resource
         * @param layer    the one it is drawn at, that of its emitter added
         * @param space    "world", "local" or "frame"
         * @param capacity the most particles alive together
         * @param peak     the most it held since its creation
         * @param refused  not born since its creation, the emitter being full
         */
        void group(String effect, String emitter, int layer, float depth, String space, int alive, int capacity,
                   int peak, long refused);
    }

    public interface IParticlesAccess {
        void visitGroups(Particles2D particles, IGroupVisitor visitor);

        /**
         * {@link Particles2D#stream}, its rates multiplied and an area filled from its warm-up on.
         *
         * @param fillWidth below 0 for the area of the options, if they have one
         */
        ParticleStream stream(Particles2D particles, ParticleEffectData effect, float x, float y,
                              ParticleOptions options, float rate, float timeScale, float fillWidth,
                              float fillHeight);

        /**
         * Starts again a stream stopped while what carries it slept, as if it had gone on: the births of the last
         * seconds of its absence, up to the warm-up of each emitter, with their age; no burst, the durations go on.
         *
         * @param absence how long it slept, in seconds
         */
        void wake(ParticleStream stream, double absence);
    }

    private static final AccessSlot<IParticlesAccess> PARTICLES = new AccessSlot<>(Particles2D.class);

    public static IParticlesAccess particles() { return PARTICLES.get(); }

    public static void setParticles(IParticlesAccess access) { PARTICLES.set(access); }
}
