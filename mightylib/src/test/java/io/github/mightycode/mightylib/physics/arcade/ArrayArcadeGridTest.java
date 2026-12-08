package io.github.mightycode.mightylib.physics.arcade;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ArrayArcadeGridTest {
    @Test
    void cellsAndOutside() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(3, 2, 8);
        assertEquals(3, grid.columns());
        assertEquals(2, grid.rows());
        assertEquals(8, grid.cellSize());
        assertEquals(EArcadeCell.EMPTY, grid.cell(1, 1));

        grid.set(2, 1, EArcadeCell.ONE_WAY).fill(0, 0, 2, 1, EArcadeCell.SOLID);
        assertEquals(EArcadeCell.ONE_WAY, grid.cell(2, 1));
        assertEquals(EArcadeCell.SOLID, grid.cell(0, 0));
        assertEquals(EArcadeCell.SOLID, grid.cell(1, 0));
        assertEquals(EArcadeCell.EMPTY, grid.cell(2, 0));

        assertEquals(EArcadeCell.EMPTY, grid.cell(-1, 0));
        assertEquals(EArcadeCell.EMPTY, grid.cell(0, 2));
        grid.setOutside(EArcadeCell.SOLID);
        assertEquals(EArcadeCell.SOLID, grid.cell(3, 0));
        assertEquals(EArcadeCell.SOLID, grid.cell(0, -1));

        grid.clear();
        assertEquals(EArcadeCell.EMPTY, grid.cell(0, 0));
    }

    @Test
    void outOfTheGridRefused() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(3, 2, 8);
        assertThrows(IndexOutOfBoundsException.class, () -> grid.set(3, 0, EArcadeCell.SOLID));
        assertThrows(IndexOutOfBoundsException.class, () -> grid.fill(2, 0, 2, 1, EArcadeCell.SOLID));
        assertThrows(NullPointerException.class, () -> grid.set(0, 0, null));
        assertThrows(IllegalArgumentException.class, () -> new ArrayArcadeGrid(1, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new ArrayArcadeGrid(-1, 1, 1));
        grid.fill(0, 0, 0, 5, EArcadeCell.SOLID);
        assertEquals(EArcadeCell.EMPTY, grid.cell(0, 0));
    }

    @Test
    void origin() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(1, 1, 8).setOrigin(-3, 7);
        assertEquals(-3, grid.originX());
        assertEquals(7, grid.originY());
    }
}
