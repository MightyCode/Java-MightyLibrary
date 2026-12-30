package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.IArcadeGrid;

import java.util.Objects;

/**
 * Occluder grids over the grids of the arcade physics, for a game whose walls stop the light where they block the
 * bodies: a {@link EArcadeCell#SOLID} cell is opaque (by its solid boxes when it has some),
 * {@link EArcadeCell#ONE_WAY} cells and boxes and {@link EArcadeCell#EMPTY} cells are clear.
 * Read live, like the grid they adapt.
 */
public final class OccluderGrids {
    private OccluderGrids() {}

    /** The grid of the world, read at each drawing (none, or another one set later, is followed), at its pixels. */
    public static IOccluderGrid2D of(ArcadeWorld2D world) {
        Objects.requireNonNull(world, "world");
        return new ArcadeOccluders(null, world, 0f);
    }

    /**
     * This arcade grid, its physics pixels at {@code pixelsPerUnit} in a world unit.
     * @throws IllegalArgumentException when pixelsPerUnit is not more than 0
     */
    public static IOccluderGrid2D of(IArcadeGrid grid, float pixelsPerUnit) {
        Objects.requireNonNull(grid, "grid");
        if (!(pixelsPerUnit > 0f) || Float.isInfinite(pixelsPerUnit))
            throw new IllegalArgumentException("The pixels per unit of a grid are more than 0: " + pixelsPerUnit);
        return new ArcadeOccluders(grid, null, pixelsPerUnit);
    }

    // A fixed grid, or the one of a world
    private static final class ArcadeOccluders implements IOccluderGrid2D {
        private final IArcadeGrid fixed;
        private final ArcadeWorld2D world;
        private final float pixelsPerUnit;
        // The solid boxes of the last cell counted, by their index in the arcade grid
        private int[] solids = new int[8];
        private int solidCount;
        private int solidColumn;
        private int solidRow;

        ArcadeOccluders(IArcadeGrid fixed, ArcadeWorld2D world, float pixelsPerUnit) {
            this.fixed = fixed;
            this.world = world;
            this.pixelsPerUnit = pixelsPerUnit;
        }

        private IArcadeGrid grid() {
            return fixed != null ? fixed : world.grid();
        }

        @Override
        public int cellSize() {
            IArcadeGrid grid = grid();
            return grid == null ? 1 : grid.cellSize();
        }

        @Override
        public float pixelsPerUnit() {
            return world != null ? world.pixelsPerUnit() : pixelsPerUnit;
        }

        @Override
        public int originX() {
            IArcadeGrid grid = grid();
            return grid == null ? 0 : grid.originX();
        }

        @Override
        public int originY() {
            IArcadeGrid grid = grid();
            return grid == null ? 0 : grid.originY();
        }

        @Override
        public int columns() {
            IArcadeGrid grid = grid();
            return grid == null ? 0 : grid.columns();
        }

        @Override
        public int rows() {
            IArcadeGrid grid = grid();
            return grid == null ? 0 : grid.rows();
        }

        @Override
        public EOccluderCell cell(int column, int row) {
            IArcadeGrid grid = grid();
            if (grid == null || grid.cell(column, row) != EArcadeCell.SOLID)
                return EOccluderCell.CLEAR;
            return grid.hasBoxes() && grid.boxCount(column, row) > 0 ? EOccluderCell.BOXES : EOccluderCell.OPAQUE;
        }

        @Override
        public int boxCount(int column, int row) {
            IArcadeGrid grid = grid();
            solidCount = 0;
            solidColumn = column;
            solidRow = row;
            if (grid == null || !grid.hasBoxes() || grid.cell(column, row) != EArcadeCell.SOLID)
                return 0;
            int count = grid.boxCount(column, row);
            if (count > solids.length)
                solids = new int[Math.max(count, solids.length * 2)];
            for (int i = 0; i < count; ++i) {
                if (grid.boxKind(column, row, i) == EArcadeCell.SOLID)
                    solids[solidCount++] = i;
            }
            return solidCount;
        }

        @Override
        public void box(int column, int row, int index, int[] out) {
            IArcadeGrid grid = grid();
            if (grid == null) {
                IOccluderGrid2D.super.box(column, row, index, out);
                return;
            }
            if (column != solidColumn || row != solidRow || index >= solidCount)
                boxCount(column, row);
            // A cell without boxes: the whole cell
            grid.box(column, row, index < solidCount ? solids[index] : index, out);
        }
    }
}
