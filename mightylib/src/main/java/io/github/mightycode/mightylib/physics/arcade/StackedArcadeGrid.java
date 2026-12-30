package io.github.mightycode.mightylib.physics.arcade;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Several {@link IArcadeGrid} read as one, of the same cell size and origin: a cell is {@link EArcadeCell#SOLID}
 * as a whole when a layer is, which hides the other layers; otherwise it has the boxes of all its layers, each of its
 * own kind ({@link #boxKind}), a whole {@link EArcadeCell#ONE_WAY} cell being a box of the size of the cell. For a
 * layer cut by zones ({@link CutoutArcadeGrid}) over a layer that is not: planks behind a hollow floor carry the
 * bodies where the floor is open.
 */
public final class StackedArcadeGrid implements IArcadeGrid {
    private final IArcadeGrid[] layers;
    private final List<IArcadeGrid> readOnly;
    private final int cellSize;
    private final int originX;
    private final int originY;
    private final int columns;
    private final int rows;

    // The last cell read by cell or boxCount: its kind, the layers that give its boxes and the count of each one (0: a
    // whole one-way cell, one box)
    private int memoColumn;
    private int memoRow;
    private boolean memoValid;
    private EArcadeCell memoKind;
    private boolean memoWhole;
    private final int[] memoLayers;
    private final int[] memoCounts;
    private int memoLayerCount;

    /**
     * @param layers the grids, one at least; the boxes of a cell are those of the first layer, then of the next ones
     * @throws IllegalArgumentException without layer, or for layers of different cell sizes or origins
     */
    public StackedArcadeGrid(IArcadeGrid... layers) {
        if (layers.length == 0)
            throw new IllegalArgumentException("A stacked grid needs one layer at least");
        this.layers = layers.clone();
        for (IArcadeGrid layer : this.layers)
            Objects.requireNonNull(layer, "layer");

        IArcadeGrid first = this.layers[0];
        int maxColumns = 0;
        int maxRows = 0;
        for (IArcadeGrid layer : this.layers) {
            if (layer.cellSize() != first.cellSize() || layer.originX() != first.originX()
                    || layer.originY() != first.originY())
                throw new IllegalArgumentException("Layers of different cells: " + layer.cellSize() + " px at "
                        + layer.originX() + ", " + layer.originY() + " against " + first.cellSize() + " px at "
                        + first.originX() + ", " + first.originY());
            maxColumns = Math.max(maxColumns, layer.columns());
            maxRows = Math.max(maxRows, layer.rows());
        }
        cellSize = first.cellSize();
        originX = first.originX();
        originY = first.originY();
        columns = maxColumns;
        rows = maxRows;
        readOnly = Collections.unmodifiableList(Arrays.asList(this.layers));
        memoLayers = new int[this.layers.length];
        memoCounts = new int[this.layers.length];
    }

    /** The layers, in their order (read only). */
    public List<IArcadeGrid> layers() {
        return readOnly;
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
        read(column, row);
        return memoKind;
    }

    @Override
    public boolean hasBoxes() {
        for (IArcadeGrid layer : layers) {
            if (layer.hasBoxes())
                return true;
        }
        return false;
    }

    @Override
    public int boxCount(int column, int row) {
        // Read again even for the cell of the memo: a layer may have changed since (a zone moved, a cell set); the
        // boxes then follow this count, the index of box being given by it
        read(column, row);
        if (memoWhole || memoKind == EArcadeCell.EMPTY)
            return 0;

        int count = 0;
        for (int i = 0; i < memoLayerCount; ++i)
            count += Math.max(1, memoCounts[i]);
        return count;
    }

    @Override
    public void box(int column, int row, int index, int[] out) {
        if (!memoValid || column != memoColumn || row != memoRow)
            read(column, row);
        int left = index;
        for (int i = 0; i < memoLayerCount; ++i) {
            int count = memoCounts[i];
            if (left < Math.max(1, count)) {
                if (count > 0)
                    layers[memoLayers[i]].box(column, row, left, out);
                else
                    IArcadeGrid.super.box(column, row, left, out);
                return;
            }
            left -= Math.max(1, count);
        }
        throw noBox(column, row, index);
    }

    @Override
    public EArcadeCell boxKind(int column, int row, int index) {
        if (!memoValid || column != memoColumn || row != memoRow)
            read(column, row);
        // A one-way cell has one-way boxes only
        if (memoWhole || memoKind == EArcadeCell.ONE_WAY)
            return memoKind;
        int left = index;
        for (int i = 0; i < memoLayerCount; ++i) {
            int count = memoCounts[i];
            if (left < Math.max(1, count))
                return count > 0 ? layers[memoLayers[i]].boxKind(column, row, left) : EArcadeCell.ONE_WAY;
            left -= Math.max(1, count);
        }
        throw noBox(column, row, index);
    }

    private static IndexOutOfBoundsException noBox(int column, int row, int index) {
        return new IndexOutOfBoundsException("Box " + index + " of the cell (" + column + ", " + row + ")");
    }

    private void read(int column, int row) {
        memoColumn = column;
        memoRow = row;
        memoValid = true;
        memoWhole = false;
        memoLayerCount = 0;
        memoKind = EArcadeCell.EMPTY;
        boolean wholeOneWay = false;
        for (int i = 0; i < layers.length; ++i) {
            IArcadeGrid layer = layers[i];
            EArcadeCell kind = layer.cell(column, row);
            if (kind == EArcadeCell.EMPTY)
                continue;
            int count = layer.hasBoxes() ? Math.max(0, layer.boxCount(column, row)) : 0;
            if (count == 0) {
                if (kind == EArcadeCell.SOLID) {
                    memoKind = EArcadeCell.SOLID;
                    memoWhole = true;
                    memoLayerCount = 0;
                    return;
                }
                // The same box as the one of a layer before
                if (wholeOneWay)
                    continue;
                wholeOneWay = true;
            }
            if (memoKind != EArcadeCell.SOLID)
                memoKind = kind;
            memoLayers[memoLayerCount] = i;
            memoCounts[memoLayerCount++] = count;
        }
        // Alone, a whole one-way cell stays whole
        memoWhole = wholeOneWay && memoLayerCount == 1;
    }

    @Override
    public String toString() {
        return "StackedArcadeGrid(" + layers.length + " layers)";
    }
}
