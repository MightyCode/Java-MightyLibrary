package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylibdemo.scenes.lighting.ScaleRoom.COLUMNS;
import static io.github.mightycode.mightylibdemo.scenes.lighting.ScaleRoom.MAX_TORCHES;
import static io.github.mightycode.mightylibdemo.scenes.lighting.ScaleRoom.ROOM_COLUMNS;
import static io.github.mightycode.mightylibdemo.scenes.lighting.ScaleRoom.ROOM_ROWS;
import static io.github.mightycode.mightylibdemo.scenes.lighting.ScaleRoom.ROWS;
import static io.github.mightycode.mightylibdemo.scenes.lighting.ScaleRoom.TILE;
import static org.junit.jupiter.api.Assertions.*;

// The map of the zone scale of Lighting2D without GL: its size in screens, its torches (the same at each run, on free
// cells, about 50 of the first 500 in each screen), its hollow walls and its doors
class ScaleRoomTest {
    private static final int SCREEN_WIDTH = 1280;
    private static final int SCREEN_HEIGHT = 720;

    @Test
    void tenScreensOfWalls() {
        assertTrue(COLUMNS * TILE * ROWS * TILE >= 8 * SCREEN_WIDTH * SCREEN_HEIGHT, "at least eight screens");
        ScaleRoom room = new ScaleRoom(40, 30, 11);
        assertEquals(40, room.walls().originX());
        assertEquals(30, room.hollow().originY());
        assertEquals(EArcadeCell.SOLID, room.walls().cell(0, 0), "the border");
        assertEquals(EArcadeCell.SOLID, room.walls().cell(ROOM_COLUMNS, 2), "a wall between two rooms");
        assertEquals(EArcadeCell.EMPTY, room.walls().cell(ROOM_COLUMNS, 7), "its opening");
        assertEquals(EArcadeCell.EMPTY, room.walls().cell(ROOM_COLUMNS + 10, ROOM_ROWS), "the opening of a floor");
    }

    @Test
    void theWallsOfTheBottomRowAreHollow() {
        ScaleRoom room = new ScaleRoom(0, 0, 11);
        int row = ROWS - 3;
        for (int column = ROOM_COLUMNS; column < COLUMNS - 1; column += ROOM_COLUMNS) {
            assertEquals(EArcadeCell.EMPTY, room.walls().cell(column, row), "no whole wall at " + column);
            assertEquals(EArcadeCell.SOLID, room.hollow().cell(column, row), "a hollow wall at " + column);
        }
        assertEquals(EArcadeCell.SOLID, room.walls().cell(5, ROWS - 1), "the floor stays whole");
        assertEquals(EArcadeCell.EMPTY, room.hollow().cell(5, ROWS - 1));
    }

    @Test
    void torchesOnFreeCellsTheSameAtEachRun() {
        ScaleRoom room = new ScaleRoom(0, 0, 11);
        ScaleRoom again = new ScaleRoom(0, 0, 11);
        float[] place = new float[2];
        float[] same = new float[2];
        // Every door closed: no torch stands where a door closes later
        for (int door = 0; door < room.doorCount(); ++door)
            room.switchDoor(door);
        for (int i = 0; i < MAX_TORCHES; ++i) {
            room.torch(i, place);
            again.torch(i, same);
            assertArrayEquals(place, same, "torch " + i);
            int column = (int) (place[0] / TILE);
            int row = (int) (place[1] / TILE);
            assertEquals(EArcadeCell.EMPTY, room.walls().cell(column, row), "torch " + i);
            assertEquals(EArcadeCell.EMPTY, room.hollow().cell(column, row), "torch " + i);
        }
        assertThrows(IndexOutOfBoundsException.class, () -> room.torch(MAX_TORCHES, place));
    }

    @Test
    void aboutFiftyOfFiveHundredTorchesInEachScreen() {
        ScaleRoom room = new ScaleRoom(0, 0, 11);
        int across = COLUMNS * TILE / SCREEN_WIDTH;
        int down = ROWS * TILE / SCREEN_HEIGHT;
        int[] counts = new int[across * down];
        float[] place = new float[2];
        for (int i = 0; i < 500; ++i) {
            room.torch(i, place);
            ++counts[(int) (place[1] / SCREEN_HEIGHT) * across + (int) (place[0] / SCREEN_WIDTH)];
        }
        for (int screen = 0; screen < counts.length; ++screen)
            assertTrue(counts[screen] >= 30 && counts[screen] <= 70, "screen " + screen + ": " + counts[screen]);
    }

    @Test
    void doorsCloseAndOpenTheirOpening() {
        ScaleRoom room = new ScaleRoom(0, 0, 11);
        assertTrue(room.doorCount() > 10);
        assertFalse(room.isDoorClosed(0), "open at first");
        // The first door: the opening of the wall between the rooms 2 and 3 of the top row
        int column = 3 * ROOM_COLUMNS;
        room.switchDoor(0);
        assertTrue(room.isDoorClosed(0));
        for (int row = 6; row < 9; ++row)
            assertEquals(EArcadeCell.SOLID, room.walls().cell(column, row), "closed at " + row);
        room.switchDoor(0);
        assertEquals(EArcadeCell.EMPTY, room.walls().cell(column, 7), "open again");
    }
}
