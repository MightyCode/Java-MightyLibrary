package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.physics.cutout.internal.CutoutCarver;

import java.util.Objects;

/**
 * An {@link IArcadeGrid} cut by the zones of a {@link CutoutSet2D}: a cell met by a zone blocks only by the pixels
 * of its matter left on the kept side, as boxes (a {@link EArcadeCell#ONE_WAY} cell or box only along its top row);
 * a cell far from the zones reads as the cell of the base. Read live: a zone moved, or a tile changed under it,
 * acts at the next read, without cache. The solid bodies (doors, platforms) are never cut. To cut only some layers,
 * stack this grid with the grid of the others ({@link StackedArcadeGrid}). Not thread-safe: the thread of the steps.
 */
public final class CutoutArcadeGrid implements IArcadeGrid {
    private final IArcadeGrid base;
    private final CutoutSet2D set;
    private final ECutoutSide kept;
    private final CutoutCarver carver = new CutoutCarver();
    private final int[] baseBox = new int[4];

    // The last cell read: its place, the version of the set then, its kind and whether its boxes are carved
    private int memoColumn;
    private int memoRow;
    private int memoVersion;
    private boolean memoValid;
    private EArcadeCell memoKind;
    private boolean memoCarved;

    /**
     * @param base the grid cut
     * @param set  the zones that cut it
     * @param kept the side of the zones where the matter of the base stays: {@link ECutoutSide#OUTSIDE} for a
     *             hollow wall, {@link ECutoutSide#INSIDE} for a bridge that exists only in the zones
     */
    public CutoutArcadeGrid(IArcadeGrid base, CutoutSet2D set, ECutoutSide kept) {
        this.base = Objects.requireNonNull(base, "base");
        this.set = Objects.requireNonNull(set, "set");
        this.kept = Objects.requireNonNull(kept, "kept");
    }

    public IArcadeGrid base() {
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
    public EArcadeCell cell(int column, int row) {
        read(column, row);
        return memoKind;
    }

    @Override
    public boolean hasBoxes() {
        return base.hasBoxes() || set.enabledCount() > 0;
    }

    @Override
    public int boxCount(int column, int row) {
        if (!memoValid || column != memoColumn || row != memoRow || memoVersion != set.version())
            read(column, row);
        if (memoKind == EArcadeCell.EMPTY)
            return 0;
        if (memoCarved)
            return carver.boxCount();
        return base.hasBoxes() ? base.boxCount(column, row) : 0;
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

    // Reads and carves a cell: always again (a tile changed under the zone is seen at once)
    private void read(int column, int row) {
        memoColumn = column;
        memoRow = row;
        memoVersion = set.version();
        memoValid = true;
        memoCarved = false;
        EArcadeCell kind = base.cell(column, row);
        memoKind = kind;
        if (kind == EArcadeCell.EMPTY)
            return;

        int size = base.cellSize();
        long left = base.originX() + (long) column * size;
        long top = base.originY() + (long) row * size;
        if (left < Integer.MIN_VALUE || left + size > Integer.MAX_VALUE || top < Integer.MIN_VALUE
                || top + size > Integer.MAX_VALUE || carver.begin(set, (int) left, (int) top, size) == 0) {
            // Far from the zones: the cell of the base outside them, nothing inside them
            if (kept == ECutoutSide.INSIDE)
                memoKind = EArcadeCell.EMPTY;
            return;
        }

        int count = base.hasBoxes() ? base.boxCount(column, row) : 0;
        int[] boxes = carver.baseBoxes(count);
        for (int i = 0; i < count; ++i) {
            base.box(column, row, i, baseBox);
            System.arraycopy(baseBox, 0, boxes, i * 4, 4);
        }

        int state = carver.carve(kept, kind == EArcadeCell.ONE_WAY);
        if (state == CutoutCarver.EMPTY)
            memoKind = EArcadeCell.EMPTY;
        else if (state == CutoutCarver.CARVED)
            memoCarved = true;
    }

    @Override
    public String toString() {
        return "CutoutArcadeGrid(" + base + ", " + kept + ", " + set.zones().size() + " zones)";
    }
}
