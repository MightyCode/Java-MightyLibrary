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
    // The one-way boxes of a cell of both kinds, carved apart (made at the first one)
    private CutoutCarver oneWayCarver;
    private final CutoutCarver.IBaseBoxes baseBoxes;
    private final int[] scratch = new int[4];

    // The last cell read: its place, the version of the set then, its kind and whether its boxes are carved
    private int memoColumn;
    private int memoRow;
    private int memoVersion;
    private boolean memoValid;
    private EArcadeCell memoKind;
    private boolean memoCarved;
    // Carved from boxes of both kinds: those of carver, solid, then those of oneWayCarver
    private boolean memoMixed;
    // Whether the set had an enabled zone at its version enabledVersion (hasBoxes is read for each box tested: the
    // count of the set goes through all its zones)
    private boolean enabledValid;
    private int enabledVersion;
    private boolean anyEnabled;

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
        baseBoxes = base::box;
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
        if (base.hasBoxes())
            return true;
        int version = set.version();
        if (!enabledValid || enabledVersion != version) {
            anyEnabled = set.enabledCount() > 0;
            enabledVersion = version;
            enabledValid = true;
        }
        return anyEnabled;
    }

    @Override
    public int boxCount(int column, int row) {
        if (!memoValid || column != memoColumn || row != memoRow || memoVersion != set.version())
            read(column, row);
        if (memoKind == EArcadeCell.EMPTY)
            return 0;
        if (memoMixed)
            return carver.boxCount() + oneWayCarver.boxCount();
        if (memoCarved)
            return carver.boxCount();
        return base.hasBoxes() ? base.boxCount(column, row) : 0;
    }

    @Override
    public void box(int column, int row, int index, int[] out) {
        if (!memoValid || column != memoColumn || row != memoRow || memoVersion != set.version())
            read(column, row);
        if (memoMixed && index >= carver.boxCount())
            oneWayCarver.box(index - carver.boxCount(), out);
        else if (memoCarved)
            carver.box(index, out);
        else
            base.box(column, row, index, out);
    }

    @Override
    public EArcadeCell boxKind(int column, int row, int index) {
        if (!memoValid || column != memoColumn || row != memoRow || memoVersion != set.version())
            read(column, row);
        if (memoMixed)
            return index < carver.boxCount() ? EArcadeCell.SOLID : EArcadeCell.ONE_WAY;
        // Not carved, a solid cell of the base may have boxes of both kinds
        return memoCarved || memoKind != EArcadeCell.SOLID ? memoKind : base.boxKind(column, row, index);
    }

    // Reads and carves a cell: always again (a tile changed under the zone is seen at once)
    private void read(int column, int row) {
        memoColumn = column;
        memoRow = row;
        memoVersion = set.version();
        memoValid = true;
        memoCarved = false;
        memoMixed = false;
        EArcadeCell kind = base.cell(column, row);
        memoKind = kind;
        if (kind == EArcadeCell.EMPTY)
            return;

        if (carver.beginCell(set, base.originX(), base.originY(), column, row, base.cellSize()) == 0) {
            // Far from the zones: the cell of the base outside them, nothing inside them
            if (kept == ECutoutSide.INSIDE)
                memoKind = EArcadeCell.EMPTY;
            return;
        }

        int count = base.hasBoxes() ? base.boxCount(column, row) : 0;
        int solids = kind == EArcadeCell.SOLID ? countSolids(column, row, count) : 0;
        if (solids > 0 && solids < count) {
            carveBothKinds(column, row, count, solids);
            return;
        }
        carver.copyBaseBoxes(baseBoxes, column, row, count);

        int state = carver.carve(kept, kind == EArcadeCell.ONE_WAY);
        if (state == CutoutCarver.EMPTY)
            memoKind = EArcadeCell.EMPTY;
        else if (state == CutoutCarver.CARVED)
            memoCarved = true;
    }

    private int countSolids(int column, int row, int count) {
        int solids = 0;
        for (int i = 0; i < count; ++i) {
            if (base.boxKind(column, row, i) == EArcadeCell.SOLID)
                ++solids;
        }
        return solids;
    }

    // The solid boxes carved by all their pixels, the one-way ones along their top, then put end to end
    private void carveBothKinds(int column, int row, int count, int solids) {
        if (oneWayCarver == null)
            oneWayCarver = new CutoutCarver();
        oneWayCarver.beginCell(set, base.originX(), base.originY(), column, row, base.cellSize());
        copyBoxes(carver, EArcadeCell.SOLID, column, row, count, solids);
        copyBoxes(oneWayCarver, EArcadeCell.ONE_WAY, column, row, count, count - solids);
        int solidState = carver.carve(kept, false);
        int oneWayState = oneWayCarver.carve(kept, true);
        if (solidState == CutoutCarver.INTACT && oneWayState == CutoutCarver.INTACT)
            return;

        // An intact kind has its boxes in its carver too
        memoCarved = true;
        memoMixed = true;
        if (carver.boxCount() == 0)
            memoKind = oneWayCarver.boxCount() == 0 ? EArcadeCell.EMPTY : EArcadeCell.ONE_WAY;
    }

    // The boxes of this kind of the cell of the base, as the matter of a carver
    private void copyBoxes(CutoutCarver target, EArcadeCell kind, int column, int row, int count, int ofKind) {
        int[] filled = target.baseBoxes(ofKind);
        int copied = 0;
        for (int i = 0; i < count && copied < ofKind; ++i) {
            if (base.boxKind(column, row, i) != kind)
                continue;
            base.box(column, row, i, scratch);
            System.arraycopy(scratch, 0, filled, copied * 4, 4);
            ++copied;
        }
    }

    @Override
    public String toString() {
        return "CutoutArcadeGrid(" + base + ", " + kept + ", " + set.zones().size() + " zones)";
    }
}
