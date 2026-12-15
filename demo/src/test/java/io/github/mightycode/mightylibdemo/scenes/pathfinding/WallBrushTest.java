package io.github.mightycode.mightylibdemo.scenes.pathfinding;

import org.joml.Vector2i;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The brush of the walls of the zones of Pathfinding2D: the press chooses to paint or to erase, the drag goes on
class WallBrushTest {
    private final WallGrid grid = new WallGrid(4, 1, 10, 0, 0);

    @Test
    void aPressOnAFreeCellPaintsAndTheDragPaintsTheFreeCellsItGoesOver() {
        WallBrush brush = new WallBrush(grid, (x, y) -> false);
        grid.setWall(2, 0, true);

        assertTrue(brush.update(new Vector2i(0, 0), true, false));
        assertTrue(brush.update(new Vector2i(1, 0), false, false));
        // A wall already: nothing changes
        assertFalse(brush.update(new Vector2i(2, 0), false, false));
        assertTrue(grid.isWall(0, 0));
        assertTrue(grid.isWall(1, 0));
        assertTrue(grid.isWall(2, 0));
    }

    @Test
    void aPressOnAWallErasesAndTheDragErasesTheWallsItGoesOver() {
        WallBrush brush = new WallBrush(grid, (x, y) -> false);
        grid.fill(true);

        assertTrue(brush.update(new Vector2i(0, 0), true, false));
        assertTrue(brush.update(new Vector2i(1, 0), false, false));
        assertFalse(grid.isWall(0, 0));
        assertFalse(grid.isWall(1, 0));
        assertTrue(grid.isWall(2, 0));
    }

    @Test
    void withoutPressOrAfterTheReleaseNothingIsPainted() {
        WallBrush brush = new WallBrush(grid, (x, y) -> false);

        assertFalse(brush.update(new Vector2i(0, 0), false, false));
        assertTrue(brush.update(new Vector2i(1, 0), true, false));
        // Released out of the grid: the drag ends all the same
        assertFalse(brush.update(null, false, true));
        assertFalse(brush.update(new Vector2i(2, 0), false, false));
        assertFalse(grid.isWall(0, 0));
        assertFalse(grid.isWall(2, 0));
    }

    @Test
    void aLockedCellIsNeverChanged() {
        WallBrush brush = new WallBrush(grid, (x, y) -> x == 1);

        assertTrue(brush.update(new Vector2i(0, 0), true, false));
        assertFalse(brush.update(new Vector2i(1, 0), false, false));
        assertTrue(brush.update(new Vector2i(2, 0), false, false));
        assertFalse(grid.isWall(1, 0));
    }
}
