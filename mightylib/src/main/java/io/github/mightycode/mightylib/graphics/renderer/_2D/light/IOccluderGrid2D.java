package io.github.mightycode.mightylib.graphics.renderer._2D.light;

/**
 * A grid of square cells that stops the light of the lights with shadows of a {@link Lighting2D}
 * (Lighting2D.addOccluderGrid), read each time the occlusion image is drawn (once per frame while a light with shadows
 * is in the view): a cell changed is seen at the next frame, nothing to rebuild. Apart from the solidity of the
 * physics: a glass wall blocks and lets the light through, a curtain stops the light and is crossed. Implemented by
 * {@link TileMapOccluderGrid}, by {@link OccluderGrids} over an arcade grid, or by the game over its own map. Main
 * thread.
 * <p>
 * The grid has its own pixels: {@link #pixelsPerUnit} of them in one world unit, y down like Camera2D. A grid at the
 * pixels per unit of the camera of the lighting has the pixels of the occlusion image; another one is scaled to it,
 * each side rounded to the nearest pixel.
 */
public interface IOccluderGrid2D {
    /** Size of a cell, in pixels of the grid (more than 0). */
    int cellSize();

    /** Pixels of the grid in one world unit (more than 0). */
    float pixelsPerUnit();

    /** Pixel of the grid of the left side of the cell column 0. */
    default int originX() {
        return 0;
    }

    /** Pixel of the grid of the top side of the cell row 0. */
    default int originY() {
        return 0;
    }

    /** Number of columns: only the cells from 0 to columns - 1 are read, the others are clear. */
    int columns();

    /** Number of rows: only the cells from 0 to rows - 1 are read, the others are clear. */
    int rows();

    /**
     * Kind of the cell at this column and row, inside the grid; never {@code null}. Called for each cell in the
     * occlusion image at each of its drawings: no allocation.
     */
    EOccluderCell cell(int column, int row);

    /** Number of boxes of a {@link EOccluderCell#BOXES} cell (0, the default: clear). Same calls as {@link #cell}. */
    default int boxCount(int column, int row) {
        return 0;
    }

    /**
     * Writes a box of a {@link EOccluderCell#BOXES} cell into {@code out}: left, top, width, height, in pixels of the
     * grid from the top left corner of the cell, inside the cell, width and height more than 0. Same calls as
     * {@link #cell}: no allocation.
     * @param index from 0 to {@link #boxCount} - 1
     */
    default void box(int column, int row, int index, int[] out) {
        out[0] = 0;
        out[1] = 0;
        out[2] = cellSize();
        out[3] = cellSize();
    }
}
