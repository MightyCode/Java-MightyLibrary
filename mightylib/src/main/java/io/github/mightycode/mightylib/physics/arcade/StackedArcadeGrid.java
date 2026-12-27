package io.github.mightycode.mightylib.physics.arcade;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Several {@link IArcadeGrid} read as one, of the same cell size and origin: a cell is {@link EArcadeCell#SOLID}
 * as a whole when a layer is, otherwise {@link EArcadeCell#SOLID} by the boxes of all its solid layers, otherwise
 * {@link EArcadeCell#ONE_WAY} by the boxes of its first one-way layer, otherwise {@link EArcadeCell#EMPTY}. For a
 * layer cut by zones ({@link CutoutArcadeGrid}) over a layer that is not. A one-way cell of a layer is hidden by a
 * solid cell made of boxes of another one.
 */
public final class StackedArcadeGrid implements IArcadeGrid {
    private final IArcadeGrid[] layers;
    private final List<IArcadeGrid> readOnly;
    private final int cellSize;
    private final int originX;
    private final int originY;
    private final int columns;
    private final int rows;

    // The last cell read by cell or boxCount: its kind and the layers that give its boxes (those of the kind)
    private int memoColumn;
    private int memoRow;
    private boolean memoValid;
    private EArcadeCell memoKind;
    private boolean memoWhole;
    private final int[] memoLayers;
    private int memoLayerCount;

    /**
     * @param layers the grids, one at least, read in this order (the first one-way layer gives the boxes of a
     *               one-way cell)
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
            count += layers[memoLayers[i]].boxCount(column, row);
        return count;
    }

    @Override
    public void box(int column, int row, int index, int[] out) {
        if (!memoValid || column != memoColumn || row != memoRow)
            read(column, row);
        int left = index;
        for (int i = 0; i < memoLayerCount; ++i) {
            IArcadeGrid layer = layers[memoLayers[i]];
            int count = layer.boxCount(column, row);
            if (left < count) {
                layer.box(column, row, left, out);
                return;
            }
            left -= count;
        }
        throw new IndexOutOfBoundsException("Box " + index + " of the cell (" + column + ", " + row + ")");
    }

    private void read(int column, int row) {
        memoColumn = column;
        memoRow = row;
        memoValid = true;
        memoWhole = false;
        memoLayerCount = 0;
        int oneWay = -1;
        for (int i = 0; i < layers.length; ++i) {
            IArcadeGrid layer = layers[i];
            EArcadeCell kind = layer.cell(column, row);
            if (kind == EArcadeCell.SOLID) {
                if (!layer.hasBoxes() || layer.boxCount(column, row) <= 0) {
                    memoKind = EArcadeCell.SOLID;
                    memoWhole = true;
                    memoLayerCount = 0;
                    return;
                }
                memoLayers[memoLayerCount++] = i;
            } else if (kind == EArcadeCell.ONE_WAY && oneWay < 0) {
                oneWay = i;
            }
        }

        if (memoLayerCount > 0) {
            memoKind = EArcadeCell.SOLID;
        } else if (oneWay >= 0) {
            memoKind = EArcadeCell.ONE_WAY;
            if (layers[oneWay].hasBoxes() && layers[oneWay].boxCount(column, row) > 0)
                memoLayers[memoLayerCount++] = oneWay;
            else
                memoWhole = true;
        } else {
            memoKind = EArcadeCell.EMPTY;
        }
    }

    @Override
    public String toString() {
        return "StackedArcadeGrid(" + layers.length + " layers)";
    }
}
