package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.Allocations;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.physics.CollisionCategories.ALL_BITS;
import static io.github.mightycode.mightylib.physics.CollisionCategories.SOLID_BIT;
import static org.junit.jupiter.api.Assertions.*;

// ArcadeWorld2D.crossesSolid: a wall crossed is one the line goes into and comes out of
class ArcadeLineTest {
    // A wall on the column 5 (x from 80 to 96), rows 0 to 9
    private static ArcadeWorld2D walled() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(20, 10, 16);
        grid.fill(5, 0, 1, 10, EArcadeCell.SOLID);
        return new ArcadeWorld2D().setGrid(grid);
    }

    @Test
    void aWallOfTheGridInEveryDirection() {
        ArcadeWorld2D world = walled();
        assertTrue(world.crossesSolid(40, 40, 120, 40, 0));
        assertTrue(world.crossesSolid(120, 40, 40, 40, 0));
        assertTrue(world.crossesSolid(40, 10, 120, 90, 0), "at an angle");
        assertFalse(world.crossesSolid(10, 10, 70, 150, 0), "beside it");
        assertFalse(world.crossesSolid(40, 40, 40, 40, 0), "a point");

        // Up to the pixel: the last free one before the wall, the first one after it
        assertFalse(world.crossesSolid(40, 40, 79.9f, 40, 0));
        assertTrue(world.crossesSolid(79.9f, 40, 96, 40, 0));
        assertFalse(world.crossesSolid(96, 40, 120, 40, 0));
    }

    @Test
    void whatTheLineStartsOrEndsInIsNotCrossed() {
        ArcadeWorld2D world = walled();
        assertFalse(world.crossesSolid(88, 40, 120, 40, 0), "from inside the wall");
        assertFalse(world.crossesSolid(40, 40, 88, 40, 0), "to the inside of the wall");
        assertFalse(world.crossesSolid(88, 40, 88, 90, 0), "all in it");

        // Out of the wall it starts in, through another one
        ((ArrayArcadeGrid) world.grid()).fill(8, 0, 1, 10, EArcadeCell.SOLID);
        assertTrue(world.crossesSolid(88, 40, 160, 40, 0));
    }

    @Test
    void noWayBetweenTwoCellsThatTouchByACorner() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(4, 4, 16);
        grid.set(1, 1, EArcadeCell.SOLID);
        grid.set(2, 2, EArcadeCell.SOLID);
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(grid);
        // Through the corner they share (32, 32), both ways
        assertTrue(world.crossesSolid(47.5f, 16.5f, 16.5f, 47.5f, 0));
        assertTrue(world.crossesSolid(16.5f, 47.5f, 47.5f, 16.5f, 0));
    }

    @Test
    void theBoxesOfACellAndTheOneWayCells() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(20, 10, 16);
        grid.fill(5, 0, 1, 10, EArcadeCell.ONE_WAY);
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(grid);
        assertFalse(world.crossesSolid(40, 40, 120, 40, ALL_BITS), "a one-way cell stops nothing");

        // The lower half of each cell of the column
        world.setGrid(new HalfCells());
        assertFalse(world.crossesSolid(40, 34, 120, 34, 0), "over the box");
        assertTrue(world.crossesSolid(40, 44, 120, 44, 0), "through the box");
    }

    @Test
    void theKinematicSolidsOfTheMask() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        assertFalse(world.crossesSolid(0, 0, 100, 0, ALL_BITS), "an empty world");
        ArcadeBody door = world.createKinematic(50, 0, 4, 32);
        assertTrue(world.crossesSolid(0, 10, 100, 10, ALL_BITS));
        assertTrue(world.crossesSolid(0, 10, 100, 10, SOLID_BIT));
        assertFalse(world.crossesSolid(0, 10, 100, 10, 0), "the grid alone");
        assertFalse(world.crossesSolid(0, 40, 100, 40, ALL_BITS), "under it");

        door.setOneWay(true);
        assertFalse(world.crossesSolid(0, 10, 100, 10, ALL_BITS), "one way");
        door.setOneWay(false);
        world.remove(door);
        assertFalse(world.crossesSolid(0, 10, 100, 10, ALL_BITS), "opened");
        world.createActor(50, 0, 4, 32);
        assertFalse(world.crossesSolid(0, 10, 100, 10, ALL_BITS), "an actor");
    }

    @Test
    void inUnitsAndRefusals() {
        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(16);
        world.createKinematic(3, 0, 0.25f, 2);
        assertTrue(world.crossesSolid(1, 1, 5, 1, ALL_BITS));
        assertFalse(world.crossesSolid(1, 1, 2.9f, 1, ALL_BITS));
        assertFalse(world.crossesSolid(-3, -1, -1, -5, ALL_BITS));
        assertThrows(IllegalArgumentException.class, () -> world.crossesSolid(Float.NaN, 0, 1, 1, ALL_BITS));
        assertThrows(IllegalArgumentException.class, () -> world.crossesSolid(0, 0, 1e20f, 1, ALL_BITS));
    }

    @Test
    void noAllocation() {
        ArcadeWorld2D world = walled();
        world.createKinematic(110, 0, 4, 160);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                world.crossesSolid(40, 40, 75, 60, ALL_BITS);
        }, 2000);
    }

    // The column 5 solid by the lower half of its cells
    private static final class HalfCells implements IArcadeGrid {
        @Override
        public int cellSize() {
            return 16;
        }

        @Override
        public int columns() {
            return 20;
        }

        @Override
        public int rows() {
            return 10;
        }

        @Override
        public EArcadeCell cell(int column, int row) {
            return column == 5 ? EArcadeCell.SOLID : EArcadeCell.EMPTY;
        }

        @Override
        public boolean hasBoxes() {
            return true;
        }

        @Override
        public int boxCount(int column, int row) {
            return column == 5 ? 1 : 0;
        }

        @Override
        public void box(int column, int row, int index, int[] out) {
            out[0] = 0;
            out[1] = 8;
            out[2] = 16;
            out[3] = 8;
        }
    }
}
