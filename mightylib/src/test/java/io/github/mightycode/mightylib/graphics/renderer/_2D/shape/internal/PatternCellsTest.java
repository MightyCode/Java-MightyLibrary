package io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.TilePattern;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The tiles of a pattern that fill a rectangle, along an axis then with their vertices: borders, cut, view, limit
class PatternCellsTest {
    private static final double NONE = Double.POSITIVE_INFINITY;

    // Tiles of 10, the whole rectangle in view
    private static PatternCells.Axis axis(double length, int tiles, int start, int end, double cutLow,
                                          double cutHigh) {
        PatternCells.Axis axis = new PatternCells.Axis();
        axis.find(length, 10, tiles, start, end, cutLow, cutHigh, -NONE, NONE);
        return axis;
    }

    // "tile:low-high" of each tile found, then its part cut at its start when there is one
    private static String text(PatternCells.Axis axis) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < axis.count(); ++i) {
            double[] sides = new double[4];
            axis.sides(i, sides);
            assertEquals(axis.high(i) - axis.low(i), sides[3] - sides[2], 1e-9, "not stretched");
            text.append(i == 0 ? "" : " ").append(axis.tileOf(i)).append(':').append(number(axis.low(i))).append('-')
                    .append(number(axis.high(i)));
            if (sides[2] != 0)
                text.append('+').append(number(sides[2]));
        }
        return text.toString();
    }

    private static String number(double value) {
        return value == Math.rint(value) ? Long.toString((long) value) : Double.toString(value);
    }

    @Test
    void withoutBorderTheWholePatternIsRepeated() {
        assertEquals("0:0-10 1:10-20 0:20-30 1:30-40", text(axis(40, 2, 0, 0, -NONE, NONE)));
        assertEquals("0:0-10 1:10-20 0:20-25", text(axis(25, 2, 0, 0, -NONE, NONE)), "cut at the end");
        assertEquals("0:0-4", text(axis(4, 2, 0, 0, -NONE, NONE)));
    }

    @Test
    void theBordersStayAtTheEdges() {
        assertEquals("0:0-10 1:10-20 2:20-30 1:30-40 3:40-50", text(axis(50, 4, 1, 1, -NONE, NONE)));
        assertEquals("0:0-10 1:10-20 2:20-27 3:27-37", text(axis(37, 4, 1, 1, -NONE, NONE)),
                "the middle is cut at the end border, which stays whole");
        assertEquals("0:0-10 1:10-20 2:20-30 2:30-40", text(axis(40, 3, 2, 0, -NONE, NONE)));
        assertEquals("0:0-10 0:10-20 1:20-30 2:30-40", text(axis(40, 3, 0, 2, -NONE, NONE)));
    }

    @Test
    void smallerThanItsBorders() {
        assertEquals("0:0-10 2:10-20", text(axis(20, 3, 1, 1, -NONE, NONE)), "no room for the middle");
        assertEquals("0:0-5 2:5-15", text(axis(15, 3, 1, 1, -NONE, NONE)), "the end border cuts the start one");
        assertEquals("2:0-10", text(axis(10, 3, 1, 1, -NONE, NONE)));
        assertEquals("2:0-6+4", text(axis(6, 3, 1, 1, -NONE, NONE)), "the end border cut at its start");
        assertEquals("1:0-5+5 2:5-15", text(axis(15, 3, 0, 2, -NONE, NONE)));
    }

    @Test
    void cutInTheMiddleOfATile() {
        assertEquals("0:3-10+3 1:10-20 0:20-30", text(axis(30, 2, 0, 0, 3, NONE)));
        assertEquals("0:0-10 1:10-14", text(axis(30, 2, 0, 0, -NONE, 14)));
        assertEquals("1:12-14+2", text(axis(30, 2, 0, 0, 12, 14)), "both sides in the same tile");
        assertEquals("1:20-24 2:24-31", text(axis(34, 3, 1, 1, 20, 31)), "the end border cut");
        assertEquals("2:26-34+2", text(axis(34, 3, 1, 1, 26, NONE)));
        assertEquals("0:0-10 1:10-20 0:20-30", text(axis(30, 2, 0, 0, -5, 45)), "limits out of the rectangle");
    }

    @Test
    void aCutThatHidesEverything() {
        assertEquals(0, axis(30, 2, 0, 0, 30, NONE).count());
        assertEquals(0, axis(30, 2, 0, 0, -NONE, 0).count());
        assertEquals(0, axis(30, 2, 0, 0, 20, 10).count());
        assertEquals(0, axis(30, 3, 1, 1, NONE, NONE).count());
    }

    @Test
    void theTilesOutOfTheViewAreNotFoundAndThoseItCutsAreWhole() {
        PatternCells.Axis axis = new PatternCells.Axis();
        axis.find(1000, 10, 3, 1, 1, -NONE, NONE, 505, 521);
        assertEquals("1:500-510 1:510-520 1:520-530", text(axis));
        axis.find(1000, 10, 3, 1, 1, -NONE, NONE, 985, 2000);
        assertEquals("1:980-990 2:990-1000", text(axis));
        axis.find(1000, 10, 3, 1, 1, -NONE, NONE, 1000, 2000);
        assertEquals(0, axis.count(), "it only touches the view");
        axis.find(1000, 10, 3, 1, 1, -NONE, NONE, -50, 0);
        assertEquals(0, axis.count());
    }

    // Any size, any borders, any cut: each tile starts exactly where the one before ends
    @Test
    void neitherHoleNorOverlap() {
        for (int start = 0; start < 3; ++start) {
            for (int end = 0; end < 3; ++end) {
                for (int step = 1; step < 300; ++step) {
                    double length = step * 0.37;
                    double cutLow = step % 3 == 0 ? length * 0.21 : -NONE;
                    double cutHigh = step % 5 == 0 ? length * 0.83 : NONE;
                    PatternCells.Axis axis = axis(length, start + end + 2, start, end, cutLow, cutHigh);
                    assertTrue(axis.count() > 0);
                    assertEquals(Math.max(0, cutLow), axis.low(0));
                    for (int i = 1; i < axis.count(); ++i) {
                        assertEquals(axis.high(i - 1), axis.low(i));
                        assertTrue(axis.high(i) > axis.low(i));
                    }
                    assertEquals(Math.min(length, cutHigh), axis.high((int) axis.count() - 1), 1e-9);
                }
            }
        }
    }

    // ---- Both axes ----

    private static final AnimationSetData SET = new AnimationSetData("tiles", null).setContent("sheet", List.of(
            AnimationClip.builder("a").frame(0, 0, 10, 10, 1).build(),
            AnimationClip.builder("b").frame(20, 30, 10, 10, 1).build()));

    private static PatternCells cells(TilePattern pattern, double width, double height) {
        PatternCells cells = new PatternCells();
        cells.set(pattern, 40, 40, 0, 0);
        cells.findColumns(width, -NONE, NONE, 0, width);
        cells.findRows(height, -NONE, NONE, 0, height);
        return cells;
    }

    @Test
    void theVerticesOfTheTilesNotOfTheEmptyCells() {
        PatternCells cells = cells(TilePattern.of(SET, 2, 0, TilePattern.EMPTY, TilePattern.EMPTY, 1), 20, 15);
        assertEquals(4, cells.count());
        assertTrue(cells.build());
        assertArrayEquals(new float[]{0, 0, 0, 10 / 15f, 0.5f, 10 / 15f, 0.5f, 0,
                0.5f, 10 / 15f, 0.5f, 1, 1, 1, 1, 10 / 15f}, cells.positions());
        assertArrayEquals(new float[]{0, 0, 0, 0.25f, 0.25f, 0.25f, 0.25f, 0,
                0.5f, 0.75f, 0.5f, 0.875f, 0.75f, 0.875f, 0.75f, 0.75f}, cells.textures(), "the last row is cut");
        for (int vertex = 0; vertex < 4; ++vertex) {
            assertEquals(0.75f, cells.regions()[4 * (4 + vertex) + 2], "the region is the whole tile");
            assertEquals(1f, cells.regions()[4 * (4 + vertex) + 3]);
        }
        assertFalse(cells.build(), "nothing changed");
    }

    @Test
    void noMoreThanTheLimit() {
        TilePattern one = TilePattern.of(SET, 1, 0);
        PatternCells cells = cells(one, 1000, 1000);
        assertFalse(cells.limit());
        assertEquals(100 * 100, cells.count());

        cells = cells(one, 4000, 4000);
        assertTrue(cells.limit());
        assertTrue(cells.count() <= ImageCopies.MAX_COPIES && cells.count() > ImageCopies.MAX_COPIES - 400);

        cells = cells(one, 1e13, 1e13);
        assertTrue(cells.limit(), "a count larger than a long");
        assertEquals(ImageCopies.MAX_COPIES, cells.count());
    }
}
