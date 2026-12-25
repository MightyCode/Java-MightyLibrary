package io.github.mightycode.mightylib.graphics.particles;

/**
 * What a game adds to the life of the particles of an emitter: a wind, an attraction, a wave. Run at each step of
 * the simulation, after the speed, the gravity and the collisions of the engine, on the main thread of the engine:
 * allocate nothing, and neither play an effect nor clear the particles there. One instance serves every group of particles of its emitter: keep no state per particle in it.
 * A behavior that throws is reported once and its particles are removed.
 */
@FunctionalInterface
public interface IParticleBehavior {
    /**
     * @param particles every particle of one group of the emitter, from the oldest to the newest
     * @param seconds   the duration of the step
     */
    void update(ParticleBuffer particles, float seconds);
}
