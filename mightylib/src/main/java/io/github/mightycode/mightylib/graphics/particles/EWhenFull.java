package io.github.mightycode.mightylib.graphics.particles;

/** What an emitter does with a particle to be born when all its places are taken. */
public enum EWhenFull {
    /** The particle is not born; counted in the statistics. */
    REFUSE,
    /** The oldest particle leaves its place to the new one. */
    REPLACE_OLDEST
}
