package io.github.mightycode.mightylib.physics.arcade;

/**
 * Kind of a cell of an {@link IArcadeGrid}.
 */
public enum EArcadeCell {
    /** Crossed by every body. */
    EMPTY,
    /** Blocks every body, from every side. */
    SOLID,
    /**
     * Blocks only a body that moves down onto its top (its bottom was at or above the top of the cell before the
     * pixel): crossed from below and from the sides, stood on from above.
     */
    ONE_WAY
}
