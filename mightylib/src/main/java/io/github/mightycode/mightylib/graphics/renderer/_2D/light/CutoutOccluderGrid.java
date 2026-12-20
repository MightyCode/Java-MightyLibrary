package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.physics.cutout.internal.CutoutCarver;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.Objects;

/**
 * An {@link IOccluderGrid2D} cut by the zones of a {@link CutoutSet2D}: a cell met by a zone stops the light only by
 * the pixels of its matter left on the kept side, the same pixels as a {@code CutoutArcadeGrid} of the same layer
 * and zones. Read live, without cache. Its pixels per unit are those of the set (a grid of others is refused; if
 * they change later, the grid is read uncut, with a warning once). Main thread.
 */
public final class CutoutOccluderGrid implements IOccluderGrid2D {
    private final IOccluderGrid2D base;
    private final CutoutSet2D set;
    private final ECutoutSide kept;
    private final CutoutCarver carver = new CutoutCarver();
    private final CutoutCarver.IBaseBoxes baseBoxes;
    private boolean warned;

    // The last cell read: its place, the version of the set then, its kind and whether its boxes are carved
    private int memoColumn;
    private int memoRow;
    private int memoVersion;
    private boolean memoValid;
    private EOccluderCell memoKind;
    private boolean memoCarved;

    /**
     * @param base the grid cut
     * @param set  the zones that cut it, of the pixels per unit of the grid
     * @param kept the side of the zones where the matter of the base stays
     * @throws IllegalArgumentException when the pixels per unit of the grid and of the set differ
     */
    public CutoutOccluderGrid(IOccluderGrid2D base, CutoutSet2D set, ECutoutSide kept) {
        this.base = Objects.requireNonNull(base, "base");
        this.set = Objects.requireNonNull(set, "set");
        this.kept = Objects.requireNonNull(kept, "kept");
        baseBoxes = base::box;
        if (base.pixelsPerUnit() != set.pixelsPerUnit())
            throw new IllegalArgumentException("The grid has " + base.pixelsPerUnit() + " pixels per unit, the set "
                    + set.pixelsPerUnit());
    }

    public IOccluderGrid2D base() {
        return base;
    }

    public CutoutSet2D set() {
        return set;
    }

    public ECutoutSide kept() {
        return kept;
    }

    @Override
    public int cellSize() {
        return base.cellSize();
    }

    @Override
    public float pixelsPerUnit() {
        return base.pixelsPerUnit();
    }

    @Override
    public int originX() {
        return base.originX();
    }

    @Override
    public int originY() {
        return base.originY();
    }

    @Override
    public int columns() {
        return base.columns();
    }

    @Override
    public int rows() {
        return base.rows();
    }

    @Override
    public EOccluderCell cell(int column, int row) {
        read(column, row);
        return memoKind;
    }

    @Override
    public int boxCount(int column, int row) {
        if (!memoValid || column != memoColumn || row != memoRow || memoVersion != set.version())
            read(column, row);
        if (memoCarved)
            return carver.boxCount();
        return memoKind == EOccluderCell.BOXES ? base.boxCount(column, row) : 0;
    }

    @Override
    public void box(int column, int row, int index, int[] out) {
        if (!memoValid || column != memoColumn || row != memoRow || memoVersion != set.version())
            read(column, row);
        if (memoCarved)
            carver.box(index, out);
        else
            base.box(column, row, index, out);
    }

    private void read(int column, int row) {
        memoColumn = column;
        memoRow = row;
        memoVersion = set.version();
        memoValid = true;
        memoCarved = false;
        EOccluderCell kind = base.cell(column, row);
        memoKind = kind;
        int count = kind == EOccluderCell.BOXES ? base.boxCount(column, row) : 0;
        if (kind == EOccluderCell.CLEAR || (kind == EOccluderCell.BOXES && count <= 0)) {
            memoKind = EOccluderCell.CLEAR;
            return;
        }
        if (base.pixelsPerUnit() != set.pixelsPerUnit()) {
            if (!warned) {
                warned = true;
                Logger.Warn(Logger.CATEGORY_GL, "Cutout occluder grid: the grid has now " + base.pixelsPerUnit()
                        + " pixels per unit, its set " + set.pixelsPerUnit() + ": read uncut");
            }
            return;
        }

        if (carver.beginCell(set, base.originX(), base.originY(), column, row, base.cellSize()) == 0) {
            if (kept == ECutoutSide.INSIDE)
                memoKind = EOccluderCell.CLEAR;
            return;
        }

        carver.copyBaseBoxes(baseBoxes, column, row, count);

        int state = carver.carve(kept, false);
        if (state == CutoutCarver.EMPTY) {
            memoKind = EOccluderCell.CLEAR;
        } else if (state == CutoutCarver.CARVED) {
            memoKind = EOccluderCell.BOXES;
            memoCarved = true;
        }
    }
}
