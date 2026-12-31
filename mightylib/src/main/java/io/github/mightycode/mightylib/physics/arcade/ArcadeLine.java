package io.github.mightycode.mightylib.physics.arcade;

import java.util.ArrayList;
import java.util.List;

// The pixels of a straight line of a world, one after the other, and what each one is in: a solid cell of the grid, the
// bodies kept for the line. From pixel to pixel by their sides, never by a corner: no way between two cells that touch
// by a corner. One per world, used again by each line (crossesSolid, rayCast): no allocation once the list grew
final class ArcadeLine {
    // The bodies the line may meet, in the order of the world: filled by the caller, then sorted out by keep...
    final List<ArcadeBody> bodies = new ArrayList<>();

    private int startX;
    private int startY;
    private int stepX;
    private int stepY;
    // Pixels to go through on each axis, and gone through
    private long width;
    private long height;
    private long movedX;
    private long movedY;

    int x;
    int y;
    // The last move was along X
    boolean alongX;

    private IArcadeGrid grid;
    // The cell of the last pixel looked for in the grid (its left and top sides in pixels), read once for all the pixels
    // of the line in it; a side of 0: none read
    private long cellLeft;
    private long cellTop;
    private int cellSize;
    int column;
    int row;
    private boolean cellSolid;
    private int cellBoxes;
    private final int[] box = new int[4];

    // On the first pixel
    void begin(IArcadeGrid grid, int fromX, int fromY, int toX, int toY) {
        this.grid = grid;
        cellSize = 0;
        startX = fromX;
        startY = fromY;
        x = fromX;
        y = fromY;
        width = Math.abs((long) toX - fromX);
        height = Math.abs((long) toY - fromY);
        stepX = toX > fromX ? 1 : -1;
        stepY = toY > fromY ? 1 : -1;
        movedX = 0;
        movedY = 0;
    }

    // To the next pixel; false on the last one
    boolean advance() {
        if (movedX == width && movedY == height)
            return false;
        alongX = movedY == height || (movedX < width && (1 + 2 * movedX) * height < (1 + 2 * movedY) * width);
        if (alongX) {
            x += stepX;
            ++movedX;
        } else {
            y += stepY;
            ++movedY;
        }
        return true;
    }

    // The side of what the line just went in
    EArcadeSide side() {
        if (alongX)
            return stepX > 0 ? EArcadeSide.LEFT : EArcadeSide.RIGHT;
        return stepY > 0 ? EArcadeSide.TOP : EArcadeSide.BOTTOM;
    }

    // Forgets the grid and the bodies
    void end() {
        grid = null;
        bodies.clear();
    }

    // Whether the pixel is in a solid cell, or in a solid box of one; column and row are then those of the cell
    boolean isInGrid() {
        if (grid == null)
            return false;
        if (x < cellLeft || x >= cellLeft + cellSize || y < cellTop || y >= cellTop + cellSize)
            readCell();
        if (!cellSolid || cellBoxes == 0)
            return cellSolid;

        long inX = x - cellLeft;
        long inY = y - cellTop;
        for (int i = 0; i < cellBoxes; ++i) {
            grid.box(column, row, i, box);
            if (inX >= box[0] && inX < box[0] + box[2] && inY >= box[1] && inY < box[1] + box[3]
                    && grid.boxKind(column, row, i) == EArcadeCell.SOLID)
                return true;
        }
        return false;
    }

    private void readCell() {
        cellSize = grid.cellSize();
        long cellColumn = Math.floorDiv((long) x - grid.originX(), cellSize);
        long cellRow = Math.floorDiv((long) y - grid.originY(), cellSize);
        cellLeft = cellColumn * cellSize + grid.originX();
        cellTop = cellRow * cellSize + grid.originY();
        column = (int) cellColumn;
        row = (int) cellRow;
        // Out of the cells of a grid (an origin far away): nothing there, as for the step
        cellSolid = column == cellColumn && row == cellRow && grid.cell(column, row) == EArcadeCell.SOLID;
        cellBoxes = cellSolid && grid.hasBoxes() ? Math.max(0, grid.boxCount(column, row)) : 0;
    }

    // The first body kept that holds the pixel, null for none
    ArcadeBody bodyHere() {
        for (int i = 0; i < bodies.size(); ++i) {
            ArcadeBody body = bodies.get(i);
            if (holds(body, x, y))
                return body;
        }
        return null;
    }

    // Keeps the bodies crossesSolid counts: the kinematic solids that are not one way
    void keepSolids() {
        int kept = 0;
        for (int i = 0; i < bodies.size(); ++i) {
            ArcadeBody body = bodies.get(i);
            if (body.role() == EArcadeRole.KINEMATIC && !body.oneWay && passesNear(body))
                bodies.set(kept++, body);
        }
        truncate(kept);
    }

    // Keeps the bodies rayCast may meet: not the set of the excluded one (null for none), nor those the line starts in
    // (a box is never entered again)
    void keepMet(ArcadeBody excluded) {
        ArcadeBody excludedSet = excluded == null ? null : setOf(excluded);
        int kept = 0;
        for (int i = 0; i < bodies.size(); ++i) {
            ArcadeBody body = bodies.get(i);
            if (!body.oneWay && setOf(body) != excludedSet && !holds(body, startX, startY) && passesNear(body))
                bodies.set(kept++, body);
        }
        truncate(kept);
    }

    private void truncate(int count) {
        for (int i = bodies.size() - 1; i >= count; --i)
            bodies.remove(i);
    }

    // The solid a part belongs to, the body itself otherwise (an actor attached is carried, not a part)
    private static ArcadeBody setOf(ArcadeBody body) {
        return body.role() == EArcadeRole.KINEMATIC && body.attachedTo != null ? body.attachedTo : body;
    }

    // Whether the line may go through the body: false when the body is all on one side of it. The pixels of the line are
    // less than one pixel away from the straight one, the box is taken one pixel larger
    private boolean passesNear(ArcadeBody body) {
        double left = (double) body.x - 1 - startX;
        double top = (double) body.y - 1 - startY;
        double right = left + body.width + 1;
        double bottom = top + body.height + 1;
        // The corners the farthest from the line on each side of it (sign of the cross product)
        double lineX = (double) width * stepX;
        double lineY = (double) height * stepY;
        double most = lineX * (lineX >= 0 ? bottom : top) - lineY * (lineY >= 0 ? left : right);
        double least = lineX * (lineX >= 0 ? top : bottom) - lineY * (lineY >= 0 ? right : left);
        return most >= 0 && least <= 0;
    }

    private static boolean holds(ArcadeBody body, int x, int y) {
        return x >= body.x && x < (long) body.x + body.width && y >= body.y && y < (long) body.y + body.height;
    }
}
