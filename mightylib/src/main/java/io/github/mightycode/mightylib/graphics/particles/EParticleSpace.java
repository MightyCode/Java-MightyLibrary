package io.github.mightycode.mightylib.graphics.particles;

/** What the particles of an emitter are placed from, once born. */
public enum EParticleSpace {
    /** The world: a particle no longer follows anything. */
    WORLD,
    /**
     * The emitter: the particles of a continuous emitter move with it. In a one-shot burst, which has no emitter
     * that lasts, the same as {@link #WORLD}.
     */
    LOCAL,
    /** A frame the game moves, given with the options of the call: marks on a ground that scrolls. */
    FRAME
}
