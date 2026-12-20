package io.github.mightycode.mightylib.physics.arcade;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StackedArcadeGridTest {
    @Test
    void kindsOfTheLayers() {
        ArrayArcadeGrid a = new ArrayArcadeGrid(4, 2, 16);
        ArrayArcadeGrid b = new ArrayArcadeGrid(6, 3, 16);
        a.set(0, 0, EArcadeCell.SOLID).setBoxes(1, 0, EArcadeCell.SOLID, 0, 0, 8, 8).set(2, 0, EArcadeCell.ONE_WAY)
                .setBoxes(3, 0, EArcadeCell.SOLID, 0, 0, 4, 4);
        b.set(0, 0, EArcadeCell.ONE_WAY).setBoxes(1, 0, EArcadeCell.SOLID, 8, 8, 8, 8)
                .setBoxes(2, 0, EArcadeCell.ONE_WAY, 0, 4, 16, 2).set(3, 0, EArcadeCell.ONE_WAY)
                .set(5, 2, EArcadeCell.SOLID);
        StackedArcadeGrid grid = new StackedArcadeGrid(a, b);
        assertEquals(6, grid.columns());
        assertEquals(3, grid.rows());
        assertTrue(grid.hasBoxes());

        assertEquals(EArcadeCell.SOLID, grid.cell(0, 0), "a whole solid cell wins");
        assertEquals(0, grid.boxCount(0, 0));

        assertEquals(EArcadeCell.SOLID, grid.cell(1, 0));
        assertEquals(2, grid.boxCount(1, 0), "the boxes of both solid layers");
        int[] box = new int[4];
        grid.box(1, 0, 0, box);
        assertArrayEquals(new int[]{0, 0, 8, 8}, box);
        grid.box(1, 0, 1, box);
        assertArrayEquals(new int[]{8, 8, 8, 8}, box);

        assertEquals(EArcadeCell.ONE_WAY, grid.cell(2, 0));
        assertEquals(0, grid.boxCount(2, 0), "the first one-way layer: the whole cell");

        assertEquals(EArcadeCell.SOLID, grid.cell(3, 0), "solid boxes hide the one-way cell of another layer");
        assertEquals(1, grid.boxCount(3, 0));

        assertEquals(EArcadeCell.SOLID, grid.cell(5, 2), "only the larger layer has it");
        assertEquals(EArcadeCell.EMPTY, grid.cell(4, 1));
        assertEquals(2, grid.layers().size());
    }

    @Test
    void layersOfOtherCellsRefused() {
        ArrayArcadeGrid a = new ArrayArcadeGrid(2, 2, 16);
        assertThrows(IllegalArgumentException.class, () -> new StackedArcadeGrid(a, new ArrayArcadeGrid(2, 2, 8)));
        assertThrows(IllegalArgumentException.class,
                () -> new StackedArcadeGrid(a, new ArrayArcadeGrid(2, 2, 16).setOrigin(1, 0)));
        assertThrows(IllegalArgumentException.class, StackedArcadeGrid::new);
    }
}
