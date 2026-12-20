package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The opaque cells of a grid as rectangles: the cells that follow each other in a row merged, boxes apart, scaled
class OcclusionRunsTest {
    private final List<String> rects = new ArrayList<>();
    private final OcclusionRuns.IRectSink sink = (x, y, width, height) ->
            rects.add(x + "," + y + " " + width + "x" + height);

    @Test
    void cellsOfARowMerged() {
        // Row 1: cells 1 to 3 opaque, then 5; row 2: cell 0
        ArrayArcadeGrid arcade = new ArrayArcadeGrid(8, 4, 16).fill(1, 1, 3, 1, EArcadeCell.SOLID)
                .set(5, 1, EArcadeCell.SOLID).set(0, 2, EArcadeCell.SOLID);
        OcclusionRuns runs = new OcclusionRuns();
        int emitted = runs.emit(OccluderGrids.of(arcade, 16f), 0, 0, 128, 64, 16f, sink);

        assertEquals(3, emitted);
        assertEquals(List.of("16,16 48x16", "80,16 16x16", "0,32 16x16"), rects);
        assertEquals(5, runs.cells());
    }

    @Test
    void aRunEndsAtTheLastColumnRead() {
        ArrayArcadeGrid arcade = new ArrayArcadeGrid(8, 2, 16).fill(0, 0, 8, 1, EArcadeCell.SOLID);
        OcclusionRuns runs = new OcclusionRuns();
        // Only the columns 2 to 4 are in the rectangle
        runs.emit(OccluderGrids.of(arcade, 16f), 40, 0, 30, 16, 16f, sink);
        assertEquals(List.of("32,0 48x16"), rects);
        assertEquals(3, runs.cells());

        rects.clear();
        assertEquals(0, runs.emit(OccluderGrids.of(arcade, 16f), 0, 200, 64, 16, 16f, sink), "below the grid");
        assertTrue(rects.isEmpty());
    }

    @Test
    void boxesApartAndOrigin() {
        ArrayArcadeGrid arcade = new ArrayArcadeGrid(4, 2, 16).setOrigin(-32, 8)
                .set(0, 0, EArcadeCell.SOLID).setBoxes(1, 0, EArcadeCell.SOLID, 0, 8, 16, 8, 4, 0, 2, 2)
                .set(2, 0, EArcadeCell.SOLID);
        OcclusionRuns runs = new OcclusionRuns();
        runs.emit(OccluderGrids.of(arcade, 16f), -64, 0, 128, 64, 16f, sink);
        assertEquals(List.of("-32,8 16x16", "-16,16 16x8", "-12,8 2x2", "0,8 16x16"), rects,
                "a cell with boxes breaks the run");
        assertEquals(3, runs.cells());
    }

    @Test
    void anotherPixelsPerUnitScaledToTheNearest() {
        // Cells of 8 pixels at 8 per unit, in an image at 16 per unit: twice as large
        ArrayArcadeGrid arcade = new ArrayArcadeGrid(4, 2, 8).fill(1, 0, 2, 1, EArcadeCell.SOLID)
                .setBoxes(0, 1, EArcadeCell.SOLID, 1, 1, 3, 3);
        OcclusionRuns runs = new OcclusionRuns();
        runs.emit(OccluderGrids.of(arcade, 8f), 0, 0, 64, 32, 16f, sink);
        assertEquals(List.of("16,0 32x16", "2,18 6x6"), rects);

        // Three times smaller: a box of 1 pixel rounded to nothing is left out
        rects.clear();
        ArrayArcadeGrid fine = new ArrayArcadeGrid(4, 1, 3).set(0, 0, EArcadeCell.SOLID)
                .setBoxes(1, 0, EArcadeCell.SOLID, 0, 0, 1, 1);
        runs.emit(OccluderGrids.of(fine, 3f), 0, 0, 4, 1, 1f, sink);
        assertEquals(List.of("0,0 1x1"), rects);
    }
}
