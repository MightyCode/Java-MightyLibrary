package io.github.mightycode.mightylib.physics.arcade;

/**
 * Receives the events of an {@link ArcadeWorld2D} ({@link ArcadeWorld2D#setListener}), at the end of each step, in the
 * order they happened, on the thread of the step. The bodies are already at their place of the end of the step; a
 * method may change them, remove or add bodies, but not step the world. Every method does nothing by default.
 */
public interface IArcadeListener {
    /**
     * A body hit something on one of its sides that it did not touch at the end of the previous step (a body that
     * stays against a wall or on the ground is not hit again at each step).
     * @param body   the body that moved
     * @param side   its side that hit
     * @param speed  its speed toward that side before the hit, in units per second (0 or more)
     * @param other  the body hit, {@code null} for a cell of the grid
     * @param column column of the cell hit when {@code other} is {@code null}
     * @param row    row of the cell hit when {@code other} is {@code null}
     */
    default void onHit(ArcadeBody body, EArcadeSide side, float speed, ArcadeBody other, int column, int row) {
        // Nothing by default
    }

    /** A body touches the ground at the end of this step and did not at the end of the previous one. */
    default void onLand(ArcadeBody body) {
        // Nothing by default
    }

    /** A body no longer touches the ground at the end of this step (it jumped, fell, or the ground went away). */
    default void onLeaveGround(ArcadeBody body) {
        // Nothing by default
    }

    /**
     * A kinematic solid pushed an actor against something it cannot cross (a wall, another solid) and went on through
     * it: the actor now overlaps the solid, which ignores it until they are apart (the game kills the player, or lets
     * it out). Never for an incompressible actor, which stops the solid instead ({@link ArcadeBody#setIncompressible}).
     * @param body  the actor crushed
     * @param solid the kinematic solid that crushed it
     */
    default void onCrush(ArcadeBody body, ArcadeBody solid) {
        // Nothing by default
    }

    /**
     * An actor is caught in the grid at the end of this step and was not at the end of the previous one
     * ({@link ArcadeBody#isEmbedded}): once, when it goes from free to caught. The grid changed under it (a tile set, a
     * cutout zone moved, switched off or resized, {@link ArcadeWorld2D#setGrid}), or the game placed it there. Comes
     * after the other events of the same body in this step. The game decides: move it out
     * ({@link ArcadeWorld2D#findFreePlace} then {@link ArcadeBody#setPosition}; {@link ArcadeBody#move} is refused
     * during the step), kill it, restart the room, or leave it (it moves through what it overlaps).
     */
    default void onEmbed(ArcadeBody body) {
        // Nothing by default
    }
}
