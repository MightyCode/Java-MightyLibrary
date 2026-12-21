package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;

import java.util.Random;

/**
 * The map of the zone scale of Lighting2D, made by code and without GL: a grid of rooms of 20 x 15 cells of 16 pixels
 * at 1 pixel per unit, 20 rooms across and 6 down (6400 x 1440 pixels, ten screens of 1280 x 720), their walls whole
 * with openings, doors in some openings that open and close by turns, the walls between the rooms of the bottom row
 * hollow (kept outside the zones of a cutout set: an actor that carries a zone walks through them). The places of the
 * torches are drawn from a seed, the same at each run, on the free cells: the first count of them are used.
 */
public final class ScaleRoom {
    public static final int TILE = 16;
    public static final int ROOM_COLUMNS = 20;
    public static final int ROOM_ROWS = 15;
    public static final int ROOMS_ACROSS = 20;
    public static final int ROOMS_DOWN = 6;
    public static final int COLUMNS = ROOM_COLUMNS * ROOMS_ACROSS;
    public static final int ROWS = ROOM_ROWS * ROOMS_DOWN;
    /** The most torches the room has places for. */
    public static final int MAX_TORCHES = 2000;
    // The opening of a vertical wall (rows from the top of its room) and of a horizontal one (columns)
    private static final int OPENING_TOP = 6;
    private static final int OPENING_LEFT = 9;
    private static final int OPENING_SIZE = 3;

    private final ArrayArcadeGrid walls;
    private final ArrayArcadeGrid hollow;
    // Column and row of each door cell; a door is the three cells of an opening of a vertical wall
    private final int[] doorCells;
    private final boolean[] doorsClosed;
    private final float[] torches = new float[MAX_TORCHES * 2];

    /**
     * @param originX the left of the room, in pixels of the world
     * @param originY the top of the room, in pixels of the world
     * @param seed    the seed of the places of the torches
     */
    public ScaleRoom(int originX, int originY, long seed) {
        walls = new ArrayArcadeGrid(COLUMNS, ROWS, TILE).setOrigin(originX, originY);
        hollow = new ArrayArcadeGrid(COLUMNS, ROWS, TILE).setOrigin(originX, originY);
        walls.fill(0, 0, COLUMNS, 1, EArcadeCell.SOLID).fill(0, ROWS - 1, COLUMNS, 1, EArcadeCell.SOLID)
                .fill(0, 0, 1, ROWS, EArcadeCell.SOLID).fill(COLUMNS - 1, 0, 1, ROWS, EArcadeCell.SOLID);
        int doors = 0;
        for (int roomRow = 0; roomRow < ROOMS_DOWN; ++roomRow) {
            int top = roomRow * ROOM_ROWS;
            boolean bottom = roomRow == ROOMS_DOWN - 1;
            for (int roomColumn = 0; roomColumn < ROOMS_ACROSS; ++roomColumn) {
                int left = roomColumn * ROOM_COLUMNS;
                // The wall on the left of the room (the border for the first one), with its opening
                if (roomColumn > 0) {
                    ArrayArcadeGrid grid = bottom ? hollow : walls;
                    grid.fill(left, top, 1, ROOM_ROWS, EArcadeCell.SOLID);
                    if (!bottom) {
                        grid.fill(left, top + OPENING_TOP, 1, OPENING_SIZE, EArcadeCell.EMPTY);
                        if ((roomColumn + roomRow) % 3 == 0)
                            ++doors;
                    }
                }
                // The wall on the top of the room, with its opening
                if (roomRow > 0) {
                    walls.fill(left, top, ROOM_COLUMNS, 1, EArcadeCell.SOLID);
                    walls.fill(left + OPENING_LEFT, top, OPENING_SIZE, 1, EArcadeCell.EMPTY);
                }
            }
        }
        // The floor of the bottom row stays whole under the hollow walls
        hollow.fill(0, ROWS - 1, COLUMNS, 1, EArcadeCell.EMPTY);

        doorCells = new int[doors * 2];
        doorsClosed = new boolean[doors];
        int door = 0;
        for (int roomRow = 0; roomRow < ROOMS_DOWN - 1; ++roomRow) {
            for (int roomColumn = 1; roomColumn < ROOMS_ACROSS; ++roomColumn) {
                if ((roomColumn + roomRow) % 3 != 0)
                    continue;
                doorCells[door * 2] = roomColumn * ROOM_COLUMNS;
                doorCells[door * 2 + 1] = roomRow * ROOM_ROWS + OPENING_TOP;
                ++door;
            }
        }

        Random places = new Random(seed);
        for (int i = 0; i < MAX_TORCHES; ) {
            int column = 1 + places.nextInt(COLUMNS - 2);
            int row = 1 + places.nextInt(ROWS - 2);
            if (!isFree(column, row))
                continue;
            torches[i * 2] = originX + column * TILE + TILE * 0.5f;
            torches[i * 2 + 1] = originY + row * TILE + TILE * 0.5f;
            ++i;
        }
    }

    // A cell without wall nor door, whole or hollow, now or later
    private boolean isFree(int column, int row) {
        if (walls.cell(column, row) != EArcadeCell.EMPTY || hollow.cell(column, row) != EArcadeCell.EMPTY)
            return false;
        for (int i = 0; i < doorsClosed.length; ++i) {
            if (column == doorCells[i * 2] && row >= doorCells[i * 2 + 1]
                    && row < doorCells[i * 2 + 1] + OPENING_SIZE)
                return false;
        }
        return true;
    }

    /** The walls whole, doors included (their cells change by switchDoor). */
    public ArrayArcadeGrid walls() {
        return walls;
    }

    /** The hollow walls, kept outside the zones of a cutout set. */
    public ArrayArcadeGrid hollow() {
        return hollow;
    }

    public int doorCount() {
        return doorsClosed.length;
    }

    public boolean isDoorClosed(int door) {
        return doorsClosed[door];
    }

    /** Closes an open door, opens a closed one: its cells in walls. */
    public void switchDoor(int door) {
        doorsClosed[door] = !doorsClosed[door];
        walls.fill(doorCells[door * 2], doorCells[door * 2 + 1], 1, OPENING_SIZE,
                doorsClosed[door] ? EArcadeCell.SOLID : EArcadeCell.EMPTY);
    }

    /** The middle of the place of a torch, in pixels of the world, written in out (x, y). */
    public void torch(int index, float[] out) {
        if (index < 0 || index >= MAX_TORCHES)
            throw new IndexOutOfBoundsException("A torch from 0 to " + (MAX_TORCHES - 1) + ": " + index);
        out[0] = torches[index * 2];
        out[1] = torches[index * 2 + 1];
    }

    public int originX() {
        return walls.originX();
    }

    public int originY() {
        return walls.originY();
    }
}
