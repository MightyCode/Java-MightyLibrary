package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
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
    void boxesReadAfterALayerChanged() {
        // The cell read by cell, then the zone over it changed before boxCount: the count and the boxes of now
        ArrayArcadeGrid floor = new ArrayArcadeGrid(4, 2, 16);
        ArrayArcadeGrid wall = new ArrayArcadeGrid(4, 2, 16).set(1, 0, EArcadeCell.SOLID);
        CutoutSet2D set = new CutoutSet2D(1);
        // Centred: the pixels 16 .. 24 of the cell (16 .. 32)
        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.rectangle(8, 16)).setPosition(20, 8).setEnabled(false);
        set.add(zone);
        StackedArcadeGrid grid = new StackedArcadeGrid(floor, new CutoutArcadeGrid(wall, set, ECutoutSide.OUTSIDE));
        assertEquals(EArcadeCell.SOLID, grid.cell(1, 0));
        assertEquals(0, grid.boxCount(1, 0), "the whole cell");

        grid.cell(1, 0);
        zone.setEnabled(true);
        assertEquals(1, grid.boxCount(1, 0), "the right half kept");
        int[] box = new int[4];
        grid.box(1, 0, 0, box);
        assertArrayEquals(new int[]{8, 0, 8, 16}, box);

        grid.cell(1, 0);
        zone.setPosition(28, 8);
        assertEquals(1, grid.boxCount(1, 0));
        grid.box(1, 0, 0, box);
        assertArrayEquals(new int[]{0, 0, 8, 16}, box, "the left half kept");

        grid.cell(1, 0);
        zone.setPosition(24, 8).setShape(CutoutShapes.rectangle(16, 16));
        assertEquals(0, grid.boxCount(1, 0), "cut away: no box");
        assertEquals(EArcadeCell.EMPTY, grid.cell(1, 0));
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
