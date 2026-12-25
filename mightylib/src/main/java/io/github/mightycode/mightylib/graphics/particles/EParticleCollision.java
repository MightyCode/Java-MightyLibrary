package io.github.mightycode.mightylib.graphics.particles;

/** What the center of a particle does when it meets a solid cell of the grid of its particles. */
public enum EParticleCollision {
    /** Nothing: the grid is not read. */
    NONE,
    /** The particle ends there (and starts the emitter its own names as its follow-up). */
    DIE,
    /** The particle stays where it touched, without speed, until the end of its life. */
    STOP,
    /** The particle bounces back. */
    BOUNCE
}
