package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.TICK;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.steps;
import static org.junit.jupiter.api.Assertions.*;

// A grid cut by zones blocks exactly by the pixels of matter left: the same pixels for fits and for the moves
class CutoutArcadeGridTest {
    // 20 x 12 cells of 16 pixels at 1 pixel per unit: a wall on the column 10 (x 160 to 175, rows 0 to 9)
    private static ArrayArcadeGrid wall() {
        return new ArrayArcadeGrid(20, 12, 16).fill(10, 0, 1, 10, EArcadeCell.SOLID);
    }

    // 20 x 12 cells: the floor on the row 10 (its top at 160)
    private static ArrayArcadeGrid floor() {
        return new ArrayArcadeGrid(20, 12, 16).fill(0, 10, 20, 2, EArcadeCell.SOLID);
    }

    // Random solid cells, some of them by boxes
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

    private static CutoutSet2D randomSet(Random random) {
        CutoutSet2D set = new CutoutSet2D(1);
        for (int i = 0; i < 1 + random.nextInt(3); ++i) {
            set.add(new CutoutZone2D(random.nextBoolean() ? CutoutShapes.circle(2 + random.nextInt(30))
                    : CutoutShapes.rectangle(2 + random.nextInt(40), 2 + random.nextInt(40)))
                    .setPosition(random.nextInt(128), random.nextInt(128)));
        }
        return set;
    }

    // Whether a pixel is matter of the base grid (solid cells and their boxes)
    private static boolean baseSolid(IArcadeGrid grid, int px, int py) {
        int size = grid.cellSize();
        int column = Math.floorDiv(px - grid.originX(), size);
        int row = Math.floorDiv(py - grid.originY(), size);
        if (grid.cell(column, row) != EArcadeCell.SOLID)
            return false;
        int count = grid.hasBoxes() ? grid.boxCount(column, row) : 0;
        if (count == 0)
            return true;
        int[] box = new int[4];
        int localX = Math.floorMod(px - grid.originX(), size);
        int localY = Math.floorMod(py - grid.originY(), size);
        for (int i = 0; i < count; ++i) {
            grid.box(column, row, i, box);
            if (localX >= box[0] && localX < box[0] + box[2] && localY >= box[1] && localY < box[1] + box[3])
                return true;
        }
        return false;
    }

    private static boolean solid(IArcadeGrid base, CutoutSet2D set, ECutoutSide kept, int px, int py) {
        boolean zone = set.contains(px, py);
        return baseSolid(base, px, py) && (kept == ECutoutSide.OUTSIDE ? !zone : zone);
    }

    @Test
    void fitsReadsThePixelRule() {
        Random random = new Random(3);
        for (int i = 0; i < 30; ++i) {
            ArrayArcadeGrid base = randomGrid(random);
            CutoutSet2D set = randomSet(random);
            for (ECutoutSide kept : ECutoutSide.values()) {
                ArcadeWorld2D world = new ArcadeWorld2D().setGrid(new CutoutArcadeGrid(base, set, kept));
                for (int py = -2; py < 130; ++py) {
                    for (int px = -2; px < 130; ++px)
                        assertEquals(!solid(base, set, kept, px, py), world.fits(px, py, 1, 1),
                                kept + " pixel " + px + ", " + py);
                }
            }
        }
    }

    // How far a box of this size goes from (x, y) by single pixels along an axis before entering a solid pixel
    private static int expectedMove(IArcadeGrid base, CutoutSet2D set, ECutoutSide kept, int x, int y, int width,
                                    int height, int dx, int dy) {
        int steps = Math.max(Math.abs(dx), Math.abs(dy));
        int sx = Integer.signum(dx);
        int sy = Integer.signum(dy);
        for (int done = 0; done < steps; ++done) {
            int nx = x + sx;
            int ny = y + sy;
            boolean blocked = false;
            if (sx != 0) {
                int column = sx > 0 ? nx + width - 1 : nx;
                for (int py = ny; py < ny + height && !blocked; ++py)
                    blocked = solid(base, set, kept, column, py);
            } else {
                int line = sy > 0 ? ny + height - 1 : ny;
                for (int px = nx; px < nx + width && !blocked; ++px)
                    blocked = solid(base, set, kept, px, line);
            }
            if (blocked)
                return done;
            x = nx;
            y = ny;
        }
        return steps;
    }

    @Test
    void actorsStopAtThePixelsOfMatter() {
        Random random = new Random(11);
        int moves = 0;
        int stopped = 0;
        for (int i = 0; i < 40; ++i) {
            ArrayArcadeGrid base = randomGrid(random);
            CutoutSet2D set = randomSet(random);
            ECutoutSide kept = ECutoutSide.values()[i % 2];
            ArcadeWorld2D world = new ArcadeWorld2D().setGrid(new CutoutArcadeGrid(base, set, kept));
            for (int j = 0; j < 40; ++j) {
                int width = 1 + random.nextInt(10);
                int height = 1 + random.nextInt(10);
                int x = random.nextInt(120);
                int y = random.nextInt(120);
                if (!world.fits(x, y, width, height))
                    continue;
                int[][] directions = {{40, 0}, {-40, 0}, {0, 40}, {0, -40}};
                for (int[] d : directions) {
                    ArcadeBody body = world.createActor(x, y, width, height).setGravityScale(0);
                    body.move(d[0], d[1]);
                    int expected = expectedMove(base, set, kept, x, y, width, height, d[0], d[1]);
                    int moved = Math.abs(body.pixelX() - x) + Math.abs(body.pixelY() - y);
                    assertEquals(expected, moved, kept + " box " + width + " x " + height + " from " + x + ", " + y
                            + " by " + d[0] + ", " + d[1]);
                    ++moves;
                    if (expected < 40)
                        ++stopped;
                    world.remove(body);
                }
            }
        }
        assertTrue(moves > 500 && stopped > 200, moves + " moves, " + stopped + " stopped");
    }

    // A wall with a hole at the floor: the circle of 20 pixels at (168, 152) clears x 160 to 175 from y 144 to 159
    private static ArcadeWorld2D hollowRoom(CutoutSet2D set) {
        IArcadeGrid grid = new StackedArcadeGrid(floor(), new CutoutArcadeGrid(wall(), set, ECutoutSide.OUTSIDE));
        return new ArcadeWorld2D().setGravity(0, 1500).setGrid(grid);
    }

    @Test
    void actorCrossesTheHoleAndBumpsOnTheRest() {
        CutoutSet2D set = new CutoutSet2D(1);
        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.circle(20)).setPosition(168, 152);
        set.add(zone);
        ArcadeWorld2D world = hollowRoom(set);
        ArcadeBody low = world.createActor(100, 144, 8, 16).setVelocityX(120);
        ArcadeBody tall = world.createActor(100, 128, 8, 32).setVelocityX(120);
        steps(world, 90, TICK);

        assertTrue(low.pixelX() > 200, "through the hole: " + low.pixelX());
        assertTrue(low.isOnGround(), "the floor of another layer stays whole under the zone");
        assertEquals(160, low.pixelY() + 16);
        assertEquals(152, tall.pixelX(), "stopped by the wall above the hole");

        zone.setEnabled(false);
        ArcadeWorld2D closed = hollowRoom(set);
        ArcadeBody blocked = closed.createActor(100, 144, 8, 16).setVelocityX(120);
        steps(closed, 90, TICK);
        assertEquals(152, blocked.pixelX(), "a disabled zone: the wall");
    }

    @Test
    void zoneMovedBetweenTwoSteps() {
        CutoutSet2D set = new CutoutSet2D(1);
        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.circle(20)).setPosition(400, 152);
        set.add(zone);
        ArcadeWorld2D world = hollowRoom(set);
        ArcadeBody body = world.createActor(100, 144, 8, 16).setVelocityX(120);
        steps(world, 60, TICK);
        assertEquals(152, body.pixelX());

        zone.setPosition(168, 152);
        body.setVelocityX(120);
        steps(world, 30, TICK);
        assertTrue(body.pixelX() > 160, "the hole is seen at the next step: " + body.pixelX());
    }

    @Test
    void tileChangedUnderTheZoneSeenAtTheNextStep() {
        CutoutSet2D set = new CutoutSet2D(1);
        set.add(new CutoutZone2D(CutoutShapes.circle(4)).setPosition(168, 152));
        ArrayArcadeGrid wall = wall();
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(new StackedArcadeGrid(floor(),
                new CutoutArcadeGrid(wall, set, ECutoutSide.OUTSIDE))).setGravity(0, 1500);
        ArcadeBody body = world.createActor(100, 144, 8, 16).setVelocityX(120);
        steps(world, 60, TICK);
        assertEquals(152, body.pixelX(), "the small hole does not let it through");

        wall.set(10, 9, EArcadeCell.EMPTY);
        body.setVelocityX(120);
        steps(world, 30, TICK);
        assertTrue(body.pixelX() > 160, "the cell emptied under the zone: " + body.pixelX());
    }

    @Test
    void oneWayCutAlongItsTop() {
        // A one-way platform on the row 5 (top at 80), the zone over x 40 to 63 of its top
        ArrayArcadeGrid platforms = new ArrayArcadeGrid(10, 12, 16).fill(0, 5, 10, 1, EArcadeCell.ONE_WAY);
        CutoutSet2D set = new CutoutSet2D(1);
        set.add(new CutoutZone2D(CutoutShapes.rectangle(24, 4)).setPosition(52, 80));
        CutoutArcadeGrid cut = new CutoutArcadeGrid(platforms, set, ECutoutSide.OUTSIDE);
        ArcadeWorld2D world = new ArcadeWorld2D().setGravity(0, 1500).setGrid(new StackedArcadeGrid(floor(), cut));
        ArcadeBody onCut = world.createActor(44, 40, 8, 8);
        ArcadeBody beside = world.createActor(20, 40, 8, 8);
        steps(world, 90, TICK);
        assertEquals(152, onCut.pixelY(), "fell through the cut top onto the floor");
        assertEquals(72, beside.pixelY(), "stands on the rest of the top");

        assertEquals(EArcadeCell.EMPTY, cut.cell(3, 5), "the whole top of the cell cut");
        assertEquals(EArcadeCell.ONE_WAY, cut.cell(2, 5));
        assertEquals(1, cut.boxCount(2, 5));
        int[] box = new int[4];
        cut.box(2, 5, 0, box);
        assertArrayEquals(new int[]{0, 0, 8, 16}, box, "the box keeps its height");
    }

    @Test
    void disabledZoneReadsAsTheBase() {
        Random random = new Random(5);
        ArrayArcadeGrid base = randomGrid(random);
        CutoutSet2D set = randomSet(random);
        for (CutoutZone2D zone : set.zones())
            zone.setEnabled(false);
        CutoutArcadeGrid cut = new CutoutArcadeGrid(base, set, ECutoutSide.OUTSIDE);
        int[] a = new int[4];
        int[] b = new int[4];
        for (int row = -1; row <= 8; ++row) {
            for (int column = -1; column <= 8; ++column) {
                assertEquals(base.cell(column, row), cut.cell(column, row));
                assertEquals(base.boxCount(column, row), cut.boxCount(column, row));
                for (int i = 0; i < base.boxCount(column, row); ++i) {
                    base.box(column, row, i, a);
                    cut.box(column, row, i, b);
                    assertArrayEquals(a, b);
                }
            }
        }
        assertEquals(base.hasBoxes(), cut.hasBoxes());
    }

    @Test
    void hasBoxesFollowsTheZonesOfTheSet() {
        // A base without boxes: boxes only while a zone of the set is enabled (remembered by version of the set)
        ArrayArcadeGrid base = wall();
        assertFalse(base.hasBoxes());
        CutoutSet2D set = new CutoutSet2D(1);
        CutoutArcadeGrid cut = new CutoutArcadeGrid(base, set, ECutoutSide.OUTSIDE);
        assertFalse(cut.hasBoxes(), "no zone");

        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.circle(10)).setPosition(168, 40);
        set.add(zone);
        assertTrue(cut.hasBoxes(), "zone added");
        assertTrue(cut.hasBoxes(), "read again, no change");
        zone.setEnabled(false);
        assertFalse(cut.hasBoxes(), "zone switched off");
        zone.setEnabled(true);
        assertTrue(cut.hasBoxes(), "zone switched on");
        set.remove(zone);
        assertFalse(cut.hasBoxes(), "zone removed");

        base.setBoxes(0, 11, EArcadeCell.SOLID, 0, 0, 4, 4);
        assertTrue(cut.hasBoxes(), "boxes of the base, without zone");
    }

    @Test
    void bridgeOnlyInTheZone() {
        // A solid bridge on the row 5 (top at 80) that exists only in the zone
        ArrayArcadeGrid bridge = new ArrayArcadeGrid(20, 12, 16).fill(0, 5, 20, 1, EArcadeCell.SOLID);
        CutoutSet2D set = new CutoutSet2D(1);
        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.circle(24)).setPosition(100, 80);
        set.add(zone);
        ArcadeWorld2D world = new ArcadeWorld2D().setGravity(0, 1500).setGrid(new StackedArcadeGrid(floor(),
                new CutoutArcadeGrid(bridge, set, ECutoutSide.INSIDE)));
        ArcadeBody inZone = world.createActor(96, 40, 8, 8);
        ArcadeBody outside = world.createActor(20, 40, 8, 8);
        steps(world, 90, TICK);
        assertEquals(72, inZone.pixelY(), "on the bridge in the zone");
        assertEquals(152, outside.pixelY(), "no bridge outside it");

        zone.setEnabled(false);
        ArcadeBody later = world.createActor(96, 20, 8, 8);
        steps(world, 90, TICK);
        assertEquals(152, later.pixelY(), "no zone: no bridge");
    }

    private static int[] run(long seed) {
        Random random = new Random(seed);
        CutoutSet2D set = new CutoutSet2D(1);
        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.circle(20)).setPosition(168, 140);
        set.add(zone);
        ArcadeWorld2D world = hollowRoom(set);
        ArcadeBody[] bodies = new ArcadeBody[12];
        for (int i = 0; i < bodies.length; ++i)
            bodies[i] = world.createActor(20 + random.nextInt(280), random.nextInt(140), 4 + random.nextInt(8),
                    4 + random.nextInt(12)).setVelocityX(random.nextInt(240) - 120);
        int[] positions = new int[bodies.length * 2];
        for (int step = 0; step < 240; ++step) {
            zone.setPosition(168, 120 + (step / 4) % 40);
            world.step(TICK);
        }
        for (int i = 0; i < bodies.length; ++i) {
            positions[i * 2] = bodies[i].pixelX();
            positions[i * 2 + 1] = bodies[i].pixelY();
        }
        return positions;
    }

    @Test
    void deterministic() {
        assertArrayEquals(run(9), run(9));
    }

    @Test
    void stepAllocatesNothing() {
        CutoutSet2D set = new CutoutSet2D(1);
        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.circle(20)).setPosition(168, 152);
        set.add(zone).add(new CutoutZone2D(CutoutShapes.rectangle(10, 30)).setPosition(170, 60));
        ArcadeWorld2D world = hollowRoom(set);
        for (int i = 0; i < 20; ++i)
            world.createActor(100 + i * 6, 100 + i, 6, 10).setVelocityX(i % 2 == 0 ? 120 : -120)
                    .setRestitution(1, 1);
        int[] steps = new int[1];
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                zone.setPosition(168, 130 + (steps[0]++ / 3) % 30);
                world.step(TICK);
            }
        }, 240);
    }

    @Test
    void setOfOtherPixelsWarnedAtTheFirstStep() {
        // Pixels per unit set after the grid: no warning; a set of other pixels, stacked: one at the next step
        String name = "cutout ppu " + System.nanoTime();
        List<String> warnings = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING && entry.message().contains(name))
                warnings.add(entry.message());
        };
        Logger.AddListener(listener);
        try {
            ArrayArcadeGrid wall = new ArrayArcadeGrid(4, 4, 16);
            ArcadeWorld2D world = new ArcadeWorld2D(name)
                    .setGrid(new CutoutArcadeGrid(wall, new CutoutSet2D(16), ECutoutSide.OUTSIDE))
                    .setPixelsPerUnit(16);
            world.step(TICK);
            world.step(TICK);
            assertEquals(List.of(), warnings);

            world.setGrid(new StackedArcadeGrid(wall, new CutoutArcadeGrid(wall, new CutoutSet2D(8),
                    ECutoutSide.INSIDE)));
            world.step(TICK);
            world.step(TICK);
            assertEquals(1, warnings.size(), "warned once: " + warnings);
        } finally {
            Logger.RemoveListener(listener);
        }
    }
}
