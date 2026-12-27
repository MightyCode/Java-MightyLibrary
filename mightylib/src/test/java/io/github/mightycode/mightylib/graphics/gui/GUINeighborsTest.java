package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;

// The neighbor of a rectangle among others, by their places alone
class GUINeighborsTest {
    // The same for every search, as in a group
    private static final GUINeighbors NEIGHBORS = new GUINeighbors();

    // Each rectangle: x, y, width, height
    private static float[] rects(float[]... rects) {
        float[] packed = new float[4 * rects.length];
        for (int i = 0; i < rects.length; ++i) {
            packed[4 * i] = rects[i][0];
            packed[4 * i + 1] = rects[i][1];
            packed[4 * i + 2] = rects[i][0] + rects[i][2];
            packed[4 * i + 3] = rects[i][1] + rects[i][3];
        }
        return packed;
    }

    private static float[] rect(float x, float y, float width, float height) {
        return new float[]{x, y, width, height};
    }

    private static boolean[] all(int count) {
        boolean[] candidates = new boolean[count];
        Arrays.fill(candidates, true);
        return candidates;
    }

    private static int nearest(float[] rects, int from, EDirection direction, float anchor) {
        int count = rects.length / 4;
        return NEIGHBORS.nearest(rects, all(count), count, from, direction, anchor);
    }

    private static int opposite(float[] rects, int from, EDirection direction, float anchor) {
        int count = rects.length / 4;
        return NEIGHBORS.opposite(rects, all(count), count, from, direction, anchor);
    }

    @Test
    void aColumnGoesUpAndDownOnly() {
        float[] column = rects(rect(0, 0, 100, 20), rect(0, 30, 100, 20), rect(0, 60, 100, 20));
        assertEquals(1, nearest(column, 0, EDirection.Down, 50));
        assertEquals(1, nearest(column, 2, EDirection.Up, 50));
        assertEquals(-1, nearest(column, 2, EDirection.Down, 50));
        assertEquals(-1, nearest(column, 1, EDirection.Left, 40));
        assertEquals(-1, nearest(column, 1, EDirection.Right, 40));

        assertEquals(0, opposite(column, 2, EDirection.Down, 50));
        assertEquals(2, opposite(column, 0, EDirection.Up, 50));
        assertEquals(-1, opposite(column, 1, EDirection.Right, 40));
    }

    @Test
    void theAnchorChoosesInTheRowMet() {
        // A wide line above a row of three, the second one a little lower and smaller: still the same row
        float[] rects = rects(rect(0, 0, 320, 20), rect(0, 40, 100, 20), rect(110, 44, 12, 12), rect(220, 40, 100, 20));
        assertEquals(1, nearest(rects, 0, EDirection.Down, 50));
        assertEquals(2, nearest(rects, 0, EDirection.Down, 116));
        assertEquals(3, nearest(rects, 0, EDirection.Down, 270));
        assertEquals(3, nearest(rects, 0, EDirection.Down, 200), "the closest one");
    }

    @Test
    void whatIsInTheBandComesBeforeACloserOneBeside() {
        float[] rects = rects(rect(0, 0, 50, 20), rect(60, 25, 50, 20), rect(0, 200, 50, 20));
        assertEquals(2, nearest(rects, 0, EDirection.Down, 25));
        assertEquals(0, nearest(rects, 1, EDirection.Up, 85), "none in the band: beside it");
    }

    @Test
    void besideTheBandTheGapCountsTwice() {
        // Down and far to the right, or lower and close
        float[] rects = rects(rect(0, 0, 20, 20), rect(100, 30, 20, 20), rect(30, 60, 20, 20));
        assertEquals(2, nearest(rects, 0, EDirection.Down, 10));
    }

    @Test
    void aTallElementBesideIsNeitherAboveNorBelow() {
        float[] rects = rects(rect(0, 0, 100, 20), rect(0, 30, 100, 20), rect(200, 0, 100, 300));
        assertEquals(-1, nearest(rects, 1, EDirection.Down, 50));
        assertEquals(0, opposite(rects, 1, EDirection.Down, 50));
        assertEquals(2, nearest(rects, 1, EDirection.Right, 40));
        assertEquals(0, nearest(rects, 2, EDirection.Left, 10));
        assertEquals(1, nearest(rects, 2, EDirection.Left, 45));
        assertEquals(1, nearest(rects, 2, EDirection.Left, 150), "the closest to the anchor");
    }

    @Test
    void aRowDoesNotGoRoundByUpAndDown() {
        float[] row = rects(rect(0, 0, 50, 20), rect(60, 0, 50, 20));
        assertEquals(-1, nearest(row, 0, EDirection.Down, 25));
        assertEquals(-1, opposite(row, 0, EDirection.Down, 25));
        assertEquals(0, opposite(row, 1, EDirection.Right, 10));
    }

    @Test
    void overlappingRowsFollowEachOther() {
        float[] column = rects(rect(0, 0, 100, 30), rect(0, 20, 100, 30), rect(0, 40, 100, 30));
        assertEquals(1, nearest(column, 0, EDirection.Down, 50));
        assertEquals(2, nearest(column, 1, EDirection.Down, 50));
        assertEquals(1, nearest(column, 2, EDirection.Up, 50));
    }

    @Test
    void elementsWithoutSizeStillFollowEachOther() {
        float[] column = rects(rect(5, 0, 0, 0), rect(5, 10, 0, 0));
        assertEquals(1, nearest(column, 0, EDirection.Down, 5));
        assertEquals(0, opposite(column, 1, EDirection.Down, 5));
    }

    @Test
    void whatIsNoCandidateIsSkipped() {
        float[] column = rects(rect(0, 0, 100, 20), rect(0, 30, 100, 20), rect(0, 60, 100, 20));
        assertEquals(2, NEIGHBORS.nearest(column, new boolean[]{true, false, true}, 3, 0, EDirection.Down, 50));
        assertEquals(-1, NEIGHBORS.nearest(column, new boolean[]{true, false, false}, 3, 0, EDirection.Down, 50));
        assertEquals(1, NEIGHBORS.opposite(column, new boolean[]{false, true, true}, 3, 2, EDirection.Down, 50));
    }
}
