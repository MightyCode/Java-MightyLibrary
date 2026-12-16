package io.github.mightycode.mightylibdemo.scenes.pathfinding;

import org.joml.Vector2i;

// Walls painted with the left button on a WallGrid: the press on a cell chooses to add or to remove walls, the drag
// keeps doing it on the cells the mouse goes over
final class WallBrush {
    // Cells the brush never changes (the start and the end of a path)
    interface ILocked {
        boolean isLocked(int x, int y);
    }

    private final WallGrid grid;
    private final ILocked locked;

    // true when the current drag adds walls, false when it removes them
    private boolean painting;
    private boolean dragging;

    WallBrush(WallGrid grid, ILocked locked) {
        this.grid = grid;
        this.locked = locked;
    }

    // The cell under the mouse, null out of the grid; press and release of the left button in this frame. true when a
    // wall changed
    boolean update(Vector2i cell, boolean press, boolean release) {
        if (release)
            dragging = false;
        if (cell == null)
            return false;

        if (press) {
            painting = !grid.isWall(cell.x, cell.y);
            dragging = true;
        }

        if (!dragging || grid.isWall(cell.x, cell.y) == painting || locked.isLocked(cell.x, cell.y))
            return false;
        grid.setWall(cell.x, cell.y, painting);
        return true;
    }
}
