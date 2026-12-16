package io.github.mightycode.mightylib.physics.arcade;

import java.util.Arrays;
import java.util.Objects;

/**
 * An {@link IArcadeGrid} held in an array, for the tests and the games without a tile map: every cell
 * {@link EArcadeCell#EMPTY} at the creation, the cells outside the grid of the kind {@link #setOutside} gives
 * ({@link EArcadeCell#EMPTY} by default). A cell blocks as a whole, or by the boxes {@link #setBoxes} gives it.
 */
public final class ArrayArcadeGrid implements IArcadeGrid {
    private final int columns;
    private final int rows;
    private final int cellSize;
    private final EArcadeCell[] cells;
    // The boxes of each cell (left, top, width, height after each other), null for the whole cell
    private final int[][] boxes;
    private boolean hasBoxes;

    private int originX;
    private int originY;
    private EArcadeCell outside;

    /**
     * @param columns  number of columns (0 or more)
     * @param rows     number of rows (0 or more)
     * @param cellSize size of a cell in physics pixels (more than 0)
     */
    public ArrayArcadeGrid(int columns, int rows, int cellSize) {
        if (columns < 0 || rows < 0)
            throw new IllegalArgumentException("Negative grid size: " + columns + " x " + rows);
        if (cellSize <= 0)
            throw new IllegalArgumentException("The size of a cell must be more than 0, got " + cellSize);

        this.columns = columns;
        this.rows = rows;
        this.cellSize = cellSize;
        this.cells = new EArcadeCell[columns * rows];
        this.boxes = new int[columns * rows][];
        this.outside = EArcadeCell.EMPTY;
        Arrays.fill(cells, EArcadeCell.EMPTY);
    }

    /** Places the left side of the column 0 and the top side of the row 0, in physics pixels. */
    public ArrayArcadeGrid setOrigin(int x, int y) {
        originX = x;
        originY = y;
        return this;
    }

    /** Kind of every cell outside the grid. */
    public ArrayArcadeGrid setOutside(EArcadeCell kind) {
        outside = Objects.requireNonNull(kind, "kind");
        return this;
    }

    /**
     * Changes one cell.
     * @throws IndexOutOfBoundsException outside the grid
     */
    public ArrayArcadeGrid set(int column, int row, EArcadeCell kind) {
        Objects.requireNonNull(kind, "kind");
        checkInside(column, row);
        cells[row * columns + column] = kind;
        boxes[row * columns + column] = null;
        return this;
    }

    /**
     * Changes one cell into boxes of this kind: only they block, each like a cell of its kind (a
     * {@link EArcadeCell#ONE_WAY} box by its top).
     * @param boxes left, top, width, height of each box after each other, in physics pixels from the top left corner
     *              of the cell; none: the whole cell
     * @throws IndexOutOfBoundsException outside the grid
     * @throws IllegalArgumentException if a box is empty or goes out of its cell
     */
    public ArrayArcadeGrid setBoxes(int column, int row, EArcadeCell kind, int... boxes) {
        Objects.requireNonNull(kind, "kind");
        checkInside(column, row);
        if (boxes.length % 4 != 0)
            throw new IllegalArgumentException("4 values per box, got " + boxes.length);
        for (int i = 0; i < boxes.length; i += 4) {
            if (boxes[i + 2] <= 0 || boxes[i + 3] <= 0 || boxes[i] < 0 || boxes[i + 1] < 0
                    || boxes[i] + boxes[i + 2] > cellSize || boxes[i + 1] + boxes[i + 3] > cellSize)
                throw new IllegalArgumentException("Box (" + boxes[i] + ", " + boxes[i + 1] + ", " + boxes[i + 2]
                        + ", " + boxes[i + 3] + ") out of a cell of " + cellSize);
        }

        cells[row * columns + column] = kind;
        this.boxes[row * columns + column] = boxes.length == 0 ? null : boxes.clone();
        hasBoxes |= boxes.length > 0;
        return this;
    }

    /**
     * Changes a rectangle of cells.
     * @throws IndexOutOfBoundsException if a cell of the rectangle is outside the grid
     */
    public ArrayArcadeGrid fill(int column, int row, int width, int height, EArcadeCell kind) {
        Objects.requireNonNull(kind, "kind");
        if (width <= 0 || height <= 0)
            return this;

        checkInside(column, row);
        checkInside(column + width - 1, row + height - 1);
        for (int y = row; y < row + height; ++y) {
            Arrays.fill(cells, y * columns + column, y * columns + column + width, kind);
            Arrays.fill(boxes, y * columns + column, y * columns + column + width, null);
        }

        return this;
    }

    /** Empties every cell of the grid. */
    public ArrayArcadeGrid clear() {
        Arrays.fill(cells, EArcadeCell.EMPTY);
        Arrays.fill(boxes, null);
        return this;
    }

    private void checkInside(int column, int row) {
        if (column < 0 || row < 0 || column >= columns || row >= rows)
            throw new IndexOutOfBoundsException("Cell (" + column + ", " + row + ") outside the grid of "
                    + columns + " x " + rows);
    }

    @Override
    public int cellSize() {
        return cellSize;
    }

    @Override
    public int originX() {
        return originX;
    }

    @Override
    public int originY() {
        return originY;
    }

    @Override
    public int columns() {
        return columns;
    }

    @Override
    public int rows() {
        return rows;
    }

    @Override
    public EArcadeCell cell(int column, int row) {
        if (column < 0 || row < 0 || column >= columns || row >= rows)
            return outside;

        return cells[row * columns + column];
    }

    @Override
    public boolean hasBoxes() {
        return hasBoxes;
    }

    @Override
    public int boxCount(int column, int row) {
        if (column < 0 || row < 0 || column >= columns || row >= rows)
            return 0;

        int[] cell = boxes[row * columns + column];
        return cell == null ? 0 : cell.length / 4;
    }

    @Override
    public void box(int column, int row, int index, int[] out) {
        int[] cell = boxes[row * columns + column];
        System.arraycopy(cell, index * 4, out, 0, 4);
    }
}
