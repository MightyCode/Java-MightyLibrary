package io.github.mightycode.mightylib.sounds;

/** Which variant of a described sound the next launch plays, whoever launches it. */
public enum ESoundOrder {
    /** Drawn by the weights, never the same sound twice in a row. */
    RANDOM,
    /** One after the other as they are written, then from the first one again; the weights do not count. */
    SEQUENCE,
    /**
     * Drawn by the weights among those not heard yet, until all are: each is heard once per round, and a round does not
     * start with the sound that ended the previous one.
     */
    SHUFFLE
}
