package io.github.mightycode.mightylib.physics.arcade;

/**
 * A grid of square cells that blocks the bodies of an {@link ArcadeWorld2D}, read at each step (a cell changed
 * between two steps acts at the next one). Implemented by {@link ArrayArcadeGrid} and {@link TileMapArcadeGrid}, or by
 * the game over its own map.
 */
public interface IArcadeGrid {
    /** Size of a cell, in physics pixels (more than 0). */
    int cellSize();

    /** Physics pixel of the left side of the cell column 0. */
    default int originX() {
        return 0;
    }

    /** Physics pixel of the top side of the cell row 0. */
    default int originY() {
        return 0;
    }

    /** Number of columns of the grid, for the debug drawing ({@link #cell} is also asked outside). */
    int columns();

    /** Number of rows of the grid, for the debug drawing ({@link #cell} is also asked outside). */
    int rows();

    /**
     * Kind of the cell at this column and row, any of them, outside the grid included; never {@code null}. Called on
     * the thread of the step, many times per step: no allocation.
     */
    EArcadeCell cell(int column, int row);
}
