package io.github.mightycode.mightylib.physics.arcade;

/**
 * What moves a body of an {@link ArcadeWorld2D}.
 */
public enum EArcadeRole {
    /**
     * Moved by the physics: gravity and velocity, pixel by pixel, stopped by the grid, the kinematic solids and the
     * actors that block actors.
     */
    ACTOR,
    /**
     * Moved by the code (velocity, {@link ArcadeBody#moveBy}, {@link ArcadeBody#moveTo}): a moving platform, a door.
     * It crosses the grid and the other solids (its path is given by the code), pushes the actors it enters and
     * carries the ones standing on it.
     */
    KINEMATIC
}
