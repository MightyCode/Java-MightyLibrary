package io.github.mightycode.mightylib.physics.cutout.internal;

import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

// The boxes carved cover exactly the pixels of matter left, one by one, as the longest runs of each row
class CutoutCarverTest {
    private static final int SIZE = 16;
    private static final int LEFT = 32;
    private static final int TOP = 48;

    // Whether the pixel (local to the cell) is matter of the base: whole cell, or in one of its boxes
    private static boolean baseMatter(int[] base, int px, int py) {
        if (base.length == 0)
            return true;
        for (int i = 0; i < base.length; i += 4) {
            if (px >= base[i] && px < base[i] + base[i + 2] && py >= base[i + 1] && py < base[i + 1] + base[i + 3])
                return true;
        }
        return false;
    }

    private static boolean expected(int[] base, CutoutSet2D set, ECutoutSide kept, int left, int top, int px,
                                    int py) {
        boolean zone = set.contains(left + px, top + py);
        return baseMatter(base, px, py) && (kept == ECutoutSide.OUTSIDE ? !zone : zone);
    }

    private static int check(int[] base, CutoutSet2D set, ECutoutSide kept) {
        return check(base, set, kept, LEFT, TOP);
    }

    // Carves the cell at (left, top) and checks every pixel; returns the state
    private static int check(int[] base, CutoutSet2D set, ECutoutSide kept, int left, int top) {
        CutoutCarver carver = new CutoutCarver();
        carver.begin(set, left, top, SIZE);
        System.arraycopy(base, 0, carver.baseBoxes(base.length / 4), 0, base.length);
        int state = carver.carve(kept, false);

        int[][] covered = new int[SIZE][SIZE];
        int[] box = new int[4];
        if (state == CutoutCarver.CARVED) {
            for (int i = 0; i < carver.boxCount(); ++i) {
                carver.box(i, box);
                assertTrue(box[2] > 0 && box[3] > 0 && box[0] >= 0 && box[1] >= 0 && box[0] + box[2] <= SIZE
                        && box[1] + box[3] <= SIZE, "box in the cell");
                for (int y = box[1]; y < box[1] + box[3]; ++y) {
                    for (int x = box[0]; x < box[0] + box[2]; ++x)
                        ++covered[y][x];
                    // Longest runs of the row: the pixels beside the box are not matter
                    if (box[0] > 0)
                        assertFalse(expected(base, set, kept, left, top, box[0] - 1, y),
                                "run longest to the left");
                    if (box[0] + box[2] < SIZE)
                        assertFalse(expected(base, set, kept, left, top, box[0] + box[2], y),
                                "run longest to the right");
                }
            }
        }

        for (int y = 0; y < SIZE; ++y) {
            for (int x = 0; x < SIZE; ++x) {
                boolean matter = expected(base, set, kept, left, top, x, y);
                if (state == CutoutCarver.INTACT)
                    assertEquals(baseMatter(base, x, y), matter, "intact cell at " + x + ", " + y);
                else
                    assertEquals(matter ? 1 : 0, covered[y][x], "pixel " + x + ", " + y + " in " + state);
            }
        }
        return state;
    }

    private static CutoutSet2D randomSet(Random random, int zones) {
        return randomSet(random, zones, LEFT, TOP);
    }

    // Zones placed from 16 pixels before the cell to 16 pixels after it
    private static CutoutSet2D randomSet(Random random, int zones, int left, int top) {
        CutoutSet2D set = new CutoutSet2D(1);
        for (int i = 0; i < zones; ++i) {
            CutoutZone2D zone = new CutoutZone2D(random.nextBoolean()
                    ? CutoutShapes.circle(1 + random.nextInt(20))
                    : CutoutShapes.rectangle(1 + random.nextInt(24), 1 + random.nextInt(24)));
            set.add(zone.setPosition(left - 16 + random.nextInt(48), top - 16 + random.nextInt(48)));
        }
        return set;
    }

    @Test
    void wholeCellsCarvedByRandomZones() {
        Random random = new Random(41);
        int carved = 0;
        for (int i = 0; i < 400; ++i) {
            CutoutSet2D set = randomSet(random, 1 + random.nextInt(3));
            if (check(new int[0], set, ECutoutSide.OUTSIDE) == CutoutCarver.CARVED)
                ++carved;
            check(new int[0], set, ECutoutSide.INSIDE);
        }
        assertTrue(carved > 100, "enough cases carved: " + carved);
    }

    @Test
    void cellsAcrossTheOriginCarvedLikeTheOthers() {
        // The cells of the column and row -1 and 0: negative pixels, zones across the origin
        Random random = new Random(13);
        int carved = 0;
        for (int i = 0; i < 400; ++i) {
            int left = (i % 2 == 0) ? -SIZE : 0;
            int top = (i / 2 % 2 == 0) ? -SIZE : 0;
            CutoutSet2D set = randomSet(random, 1 + random.nextInt(3), left, top);
            if (check(new int[0], set, ECutoutSide.OUTSIDE, left, top) == CutoutCarver.CARVED)
                ++carved;
            check(new int[]{0, 8, 16, 8}, set, ECutoutSide.INSIDE, left, top);
        }
        assertTrue(carved > 100, "enough cases carved: " + carved);
    }

    @Test
    void cellOfAGridStartedAtItsPixels() {
        CutoutSet2D set = new CutoutSet2D(1);
        set.add(new CutoutZone2D(CutoutShapes.circle(4)).setPosition(-40, -24));
        CutoutCarver carver = new CutoutCarver();
        // Origin (-8, 8), column -2, row -2: the pixels -40 .. -24, -24 .. -8
        assertEquals(1, carver.beginCell(set, -8, 8, -2, -2, SIZE));
        assertEquals(0, carver.beginCell(set, -8, 8, 0, 0, SIZE), "far from the zone");
        assertEquals(0, carver.beginCell(set, 0, 0, Integer.MAX_VALUE, 0, SIZE), "out of the int pixels");
        assertEquals(0, carver.beginCell(set, 0, 0, 0, Integer.MIN_VALUE, SIZE));
        assertEquals(CutoutCarver.INTACT, carver.carve(ECutoutSide.OUTSIDE, false));
    }

    @Test
    void partialBoxesCarvedPixelByPixel() {
        Random random = new Random(7);
        int[][] bases = {{0, 8, 16, 8}, {8, 8, 8, 8}, {0, 0, 6, 16, 4, 10, 12, 3}, {2, 2, 12, 12, 0, 0, 16, 1}};
        for (int i = 0; i < 300; ++i) {
            CutoutSet2D set = randomSet(random, 1 + random.nextInt(2));
            int[] base = bases[i % bases.length];
            check(base, set, ECutoutSide.OUTSIDE);
            check(base, set, ECutoutSide.INSIDE);
        }
    }

    @Test
    void twoZonesThatOverlap() {
        CutoutSet2D set = new CutoutSet2D(1);
        set.add(new CutoutZone2D(CutoutShapes.circle(6)).setPosition(LEFT + 6, TOP + 8));
        set.add(new CutoutZone2D(CutoutShapes.circle(6)).setPosition(LEFT + 10, TOP + 8));
        assertEquals(CutoutCarver.CARVED, check(new int[0], set, ECutoutSide.OUTSIDE));
        assertEquals(CutoutCarver.CARVED, check(new int[0], set, ECutoutSide.INSIDE));
    }

    @Test
    void statesFarAndCovered() {
        CutoutSet2D set = new CutoutSet2D(1);
        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.rectangle(40, 40)).setPosition(LEFT + 8, TOP + 8);
        set.add(zone);
        assertEquals(CutoutCarver.EMPTY, check(new int[0], set, ECutoutSide.OUTSIDE), "covered: nothing left");
        assertEquals(CutoutCarver.INTACT, check(new int[0], set, ECutoutSide.INSIDE), "covered: all kept");
        zone.setPosition(500, 500);
        CutoutCarver carver = new CutoutCarver();
        assertEquals(0, carver.begin(set, LEFT, TOP, SIZE));
        assertEquals(CutoutCarver.INTACT, carver.carve(ECutoutSide.OUTSIDE, false));
        assertEquals(CutoutCarver.EMPTY, carver.carve(ECutoutSide.INSIDE, false));
    }

    @Test
    void oneWayTopsOnly() {
        // A zone over the middle of the top row: two boxes of the whole height, beside it
        CutoutSet2D set = new CutoutSet2D(1);
        set.add(new CutoutZone2D(CutoutShapes.rectangle(4, 4)).setPosition(LEFT + 8, TOP));
        CutoutCarver carver = new CutoutCarver();
        carver.begin(set, LEFT, TOP, SIZE);
        carver.baseBoxes(0);
        assertEquals(CutoutCarver.CARVED, carver.carve(ECutoutSide.OUTSIDE, true));
        assertEquals(2, carver.boxCount());
        int[] box = new int[4];
        carver.box(0, box);
        assertArrayEquals(new int[]{0, 0, 6, 16}, box);
        carver.box(1, box);
        assertArrayEquals(new int[]{10, 0, 6, 16}, box);

        // Under the top row only: intact
        set.zones().get(0).setPosition(LEFT + 8, TOP + 8);
        carver.begin(set, LEFT, TOP, SIZE);
        carver.baseBoxes(0);
        assertEquals(CutoutCarver.INTACT, carver.carve(ECutoutSide.OUTSIDE, true));
    }
}
