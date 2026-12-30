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
     * Kind of the cell at this column and row, any of them, outside the grid included; never {@code null}. A cell of
     * boxes of both kinds ({@link #boxKind}) is {@link EArcadeCell#SOLID}. Called on the thread of the step, many times
     * per step: no allocation.
     */
    EArcadeCell cell(int column, int row);

    /**
     * Whether some cell may have boxes ({@link #boxCount} more than 0): false (the default) lets the bodies check
     * the cells only at their sides.
     */
    default boolean hasBoxes() {
        return false;
    }

    /**
     * Number of boxes of a cell: 0 (the default) for the whole cell; otherwise only its boxes block, each like a cell
     * of its kind ({@link #boxKind}; a {@link EArcadeCell#ONE_WAY} box by its top). Same calls as {@link #cell}: no
     * allocation.
     */
    default int boxCount(int column, int row) {
        return 0;
    }

    /**
     * Kind of a box of a cell that is not {@link EArcadeCell#EMPTY}: {@link EArcadeCell#SOLID} or
     * {@link EArcadeCell#ONE_WAY}, the kind of the cell by default. A grid that mixes both in a cell (a plank behind
     * a wall with a hole) gives the kind of each box here, and {@link EArcadeCell#SOLID} by {@link #cell} as soon as
     * one box is; the boxes of a {@link EArcadeCell#ONE_WAY} cell are all one-way. Same calls as {@link #cell}: no
     * allocation.
     * @param index from 0 to {@link #boxCount} - 1; 0 for a cell without boxes: the cell itself
     */
    default EArcadeCell boxKind(int column, int row, int index) {
        return cell(column, row);
    }

    /**
     * Writes a box of a cell into {@code out}: left, top, width, height, in physics pixels from the top left corner of
     * the cell, inside the cell, width and height more than 0. Same calls as {@link #cell}: no allocation.
     * @param index from 0 to {@link #boxCount} - 1
     */
    default void box(int column, int row, int index, int[] out) {
        out[0] = 0;
        out[1] = 0;
        out[2] = cellSize();
        out[3] = cellSize();
    }
}
