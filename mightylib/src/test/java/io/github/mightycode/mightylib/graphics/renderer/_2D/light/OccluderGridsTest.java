package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// Arcade grids as occluder grids: solid cells opaque (by their boxes), one-way and empty cells clear
class OccluderGridsTest {
    @Test
    void solidCellsAreOpaque() {
        ArrayArcadeGrid arcade = new ArrayArcadeGrid(4, 3, 16).setOrigin(8, -16)
                .set(0, 0, EArcadeCell.SOLID).set(1, 0, EArcadeCell.ONE_WAY)
                .setBoxes(2, 1, EArcadeCell.SOLID, 0, 8, 16, 8)
                .setBoxes(3, 1, EArcadeCell.ONE_WAY, 0, 0, 16, 4);
        IOccluderGrid2D grid = OccluderGrids.of(arcade, 16f);

        assertEquals(16, grid.cellSize());
        assertEquals(16f, grid.pixelsPerUnit());
        assertEquals(8, grid.originX());
        assertEquals(-16, grid.originY());
        assertEquals(4, grid.columns());
        assertEquals(3, grid.rows());
        assertEquals(EOccluderCell.OPAQUE, grid.cell(0, 0));
        assertEquals(EOccluderCell.CLEAR, grid.cell(1, 0), "a one-way cell lets the light through");
        assertEquals(EOccluderCell.CLEAR, grid.cell(2, 0));
        assertEquals(EOccluderCell.BOXES, grid.cell(2, 1));
        assertEquals(EOccluderCell.CLEAR, grid.cell(3, 1), "one-way boxes too");
        assertEquals(1, grid.boxCount(2, 1));
        int[] box = new int[4];
        grid.box(2, 1, 0, box);
        assertArrayEquals(new int[]{0, 8, 16, 8}, box);

        assertThrows(IllegalArgumentException.class, () -> OccluderGrids.of(arcade, 0f));
    }

    @Test
    void theGridOfTheWorldIsFollowed() {
        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(32f);
        IOccluderGrid2D grid = OccluderGrids.of(world);
        assertEquals(0, grid.columns(), "no grid yet");
        assertEquals(EOccluderCell.CLEAR, grid.cell(0, 0));
        assertEquals(32f, grid.pixelsPerUnit());

        world.setGrid(new ArrayArcadeGrid(2, 2, 8).set(1, 1, EArcadeCell.SOLID));
        assertEquals(2, grid.columns());
        assertEquals(8, grid.cellSize());
        assertEquals(EOccluderCell.OPAQUE, grid.cell(1, 1), "the grid set later is read");
    }
}
