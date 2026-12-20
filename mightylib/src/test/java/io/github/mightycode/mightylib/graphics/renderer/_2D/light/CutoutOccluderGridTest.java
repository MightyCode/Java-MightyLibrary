package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.CutoutArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// The cut occluder grid stops the light by the pixels the cut arcade grid blocks with
class CutoutOccluderGridTest {
    private static ArrayArcadeGrid randomGrid(Random random) {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(8, 8, 16);
        for (int row = 0; row < 8; ++row) {
            for (int column = 0; column < 8; ++column) {
                int kind = random.nextInt(4);
                if (kind == 1)
                    grid.set(column, row, EArcadeCell.SOLID);
                else if (kind == 2)
                    grid.setBoxes(column, row, EArcadeCell.SOLID, random.nextInt(8), random.nextInt(8),
                            1 + random.nextInt(8), 1 + random.nextInt(8));
            }
        }
        return grid;
    }

    private static CutoutSet2D randomSet(Random random, float pixelsPerUnit) {
        CutoutSet2D set = new CutoutSet2D(pixelsPerUnit);
        for (int i = 0; i < 1 + random.nextInt(3); ++i)
            set.add(new CutoutZone2D(CutoutShapes.circle(2 + random.nextInt(30)))
                    .setPosition(random.nextInt(128), random.nextInt(128)));
        return set;
    }

    private static void assertSameCells(IOccluderGrid2D expected, IOccluderGrid2D actual) {
        int[] a = new int[4];
        int[] b = new int[4];
        for (int row = 0; row < expected.rows(); ++row) {
            for (int column = 0; column < expected.columns(); ++column) {
                EOccluderCell kind = expected.cell(column, row);
                assertEquals(kind, actual.cell(column, row), "cell " + column + ", " + row);
                if (kind != EOccluderCell.BOXES)
                    continue;
                assertEquals(expected.boxCount(column, row), actual.boxCount(column, row));
                for (int i = 0; i < expected.boxCount(column, row); ++i) {
                    expected.box(column, row, i, a);
                    actual.box(column, row, i, b);
                    assertArrayEquals(a, b);
                }
            }
        }
    }

    @Test
    void sameBoxesAsTheCutArcadeGrid() {
        Random random = new Random(17);
        for (int i = 0; i < 40; ++i) {
            ArrayArcadeGrid base = randomGrid(random);
            CutoutSet2D set = randomSet(random, 16);
            for (ECutoutSide kept : ECutoutSide.values()) {
                IOccluderGrid2D fromPhysics = OccluderGrids.of(new CutoutArcadeGrid(base, set, kept), 16);
                IOccluderGrid2D cut = new CutoutOccluderGrid(OccluderGrids.of(base, 16), set, kept);
                assertSameCells(fromPhysics, cut);
            }
        }
    }

    @Test
    void worldWithACutGridNeedsNothingMore() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        world.setPixelsPerUnit(16);
        ArrayArcadeGrid base = new ArrayArcadeGrid(4, 4, 16).fill(0, 0, 4, 4, EArcadeCell.SOLID);
        CutoutSet2D set = CutoutSet2D.of(world);
        set.add(new CutoutZone2D(CutoutShapes.circle(10)).setPosition(32, 32));
        world.setGrid(new CutoutArcadeGrid(base, set, ECutoutSide.OUTSIDE));
        IOccluderGrid2D occluders = OccluderGrids.of(world);
        assertEquals(EOccluderCell.BOXES, occluders.cell(1, 1), "cut by the zone");
        assertEquals(EOccluderCell.OPAQUE, occluders.cell(3, 3), "far from it");
        assertSameCells(new CutoutOccluderGrid(OccluderGrids.of(base, 16), set, ECutoutSide.OUTSIDE), occluders);
    }

    @Test
    void otherPixelsPerUnitRefused() {
        ArrayArcadeGrid base = new ArrayArcadeGrid(2, 2, 16);
        assertThrows(IllegalArgumentException.class,
                () -> new CutoutOccluderGrid(OccluderGrids.of(base, 16), new CutoutSet2D(8), ECutoutSide.OUTSIDE));
    }

    @Test
    void pixelsPerUnitChangedLaterReadUncut() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        world.setPixelsPerUnit(16);
        world.setGrid(new ArrayArcadeGrid(2, 2, 16).fill(0, 0, 2, 2, EArcadeCell.SOLID));
        CutoutSet2D set = new CutoutSet2D(16);
        set.add(new CutoutZone2D(CutoutShapes.rectangle(64, 64)));
        CutoutOccluderGrid cut = new CutoutOccluderGrid(OccluderGrids.of(world), set, ECutoutSide.OUTSIDE);
        assertEquals(EOccluderCell.CLEAR, cut.cell(0, 0));

        List<LogEntry> warnings = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING && Logger.CATEGORY_GL.equals(entry.category()))
                warnings.add(entry);
        };
        Logger.AddListener(listener);
        try {
            world.setPixelsPerUnit(8);
            assertEquals(EOccluderCell.OPAQUE, cut.cell(0, 0), "uncut");
            assertEquals(EOccluderCell.OPAQUE, cut.cell(1, 0));
        } finally {
            Logger.RemoveListener(listener);
        }
        assertEquals(1, warnings.size(), "warned once");
    }
}
