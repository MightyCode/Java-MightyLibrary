package io.github.mightycode.mightylib.graphics.path;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VectorPathTest {
    private static final float EPSILON = 1e-4f;

    @Test
    void drawingWithoutMoveStartsAtTheOrigin() {
        VectorPath path = new VectorPath.Builder().lineTo(10, 0).lineTo(10, 5).build();
        assertEquals("M 0.0 0.0 L 10.0 0.0 L 10.0 5.0", path.toString());
    }

    @Test
    void lineAfterCloseRestartsAtTheStartOfTheSubpath() {
        VectorPath path = new VectorPath.Builder()
                .moveTo(1, 2).lineTo(5, 2).lineTo(5, 6).close()
                .lineTo(0, 0)
                .build();
        assertEquals("M 1.0 2.0 L 5.0 2.0 L 5.0 6.0 Z M 1.0 2.0 L 0.0 0.0", path.toString());
    }

    @Test
    void currentPointFollowsTheCommands() {
        VectorPath.Builder builder = new VectorPath.Builder();
        assertTrue(builder.isEmpty());
        builder.moveTo(3, 4).cubicTo(0, 0, 1, 1, 7, 8);
        assertEquals(7, builder.currentX());
        assertEquals(8, builder.currentY());
        builder.close();
        assertEquals(3, builder.currentX());
        assertEquals(4, builder.currentY());
    }

    @Test
    void movesInARowKeepTheLastAndAMoveAloneIsDropped() {
        assertSame(VectorPath.EMPTY, new VectorPath.Builder().moveTo(1, 1).moveTo(2, 2).build());
        VectorPath path = new VectorPath.Builder().moveTo(1, 1).moveTo(2, 2).lineTo(3, 3).moveTo(9, 9).build();
        assertEquals("M 2.0 2.0 L 3.0 3.0", path.toString());
        // A close with no open subpath is ignored
        assertSame(VectorPath.EMPTY, new VectorPath.Builder().close().build());
    }

    @Test
    void buildCopiesTheArraysAndTheBuilderGoesOn() {
        VectorPath.Builder builder = new VectorPath.Builder().moveTo(0, 0).lineTo(1, 0);
        VectorPath first = builder.build();
        builder.lineTo(1, 1);
        VectorPath second = builder.build();
        assertNotSame(first, second);
        assertEquals(2, first.commandCount());
        assertEquals(3, second.commandCount());
    }

    @Test
    void boxContainsTheControlPoints() {
        VectorPath path = new VectorPath.Builder().moveTo(0, 0).quadTo(5, -10, 10, 0).build();
        assertEquals(0, path.minX());
        assertEquals(-10, path.minY());
        assertEquals(10, path.maxX());
        assertEquals(0, path.maxY());
        assertEquals(0, VectorPath.EMPTY.maxX());
    }

    @Test
    void arcIsCubicCurvesOfAtMostAQuarterTurn() {
        // Half circle of radius 10 from (0, 0) to (20, 0)
        VectorPath half = new VectorPath.Builder().moveTo(0, 0).arcTo(10, 10, 0, false, true, 20, 0).build();
        assertEquals(3, half.commandCount());
        assertEquals(VectorPath.CUBIC_TO, half.command(1));
        assertEquals(VectorPath.CUBIC_TO, half.command(2));
        // End of the first quarter: the top (y down, increasing angle) of the circle centered at (10, 0)
        assertEquals(10, half.coordinate(2 + 4), EPSILON);
        assertEquals(-10, half.coordinate(2 + 5), EPSILON);
        // Exact end
        assertEquals(20, half.coordinate(half.coordinateCount() - 2));
        assertEquals(0, half.coordinate(half.coordinateCount() - 1));
    }

    @Test
    void arcWithAZeroRadiusIsALine() {
        VectorPath path = new VectorPath.Builder().moveTo(0, 0).arcTo(0, 5, 0, false, true, 4, 3).build();
        assertEquals("M 0.0 0.0 L 4.0 3.0", path.toString());
    }

    @Test
    void arcToTheCurrentPointDrawsNothing() {
        VectorPath path = new VectorPath.Builder().moveTo(2, 2).arcTo(5, 5, 0, true, true, 2, 2).build();
        assertSame(VectorPath.EMPTY, path);
    }

    @Test
    void radiiTooSmallAreScaledUpAndNegativeRadiiCountAsPositive() {
        VectorPath small = new VectorPath.Builder().moveTo(0, 0).arcTo(1, 1, 0, false, true, 20, 0).build();
        VectorPath exact = new VectorPath.Builder().moveTo(0, 0).arcTo(10, 10, 0, false, true, 20, 0).build();
        VectorPath negative = new VectorPath.Builder().moveTo(0, 0).arcTo(-10, -10, 0, false, true, 20, 0).build();
        assertEquals(exact.coordinateCount(), small.coordinateCount());
        for (int i = 0; i < exact.coordinateCount(); i++) {
            assertEquals(exact.coordinate(i), small.coordinate(i), EPSILON);
            assertEquals(exact.coordinate(i), negative.coordinate(i), EPSILON);
        }
    }

    @Test
    void arcStartsWithAMoveAfterAClose() {
        VectorPath path = new VectorPath.Builder()
                .moveTo(0, 0).lineTo(4, 0).close()
                .arcTo(2, 2, 0, false, true, 0, 4)
                .build();
        // M L Z, then a move to the start of the closed subpath before the cubics of the half circle
        assertEquals(VectorPath.MOVE_TO, path.command(3));
        assertEquals(0, path.coordinate(4));
        assertEquals(0, path.coordinate(5));
        assertEquals(VectorPath.CUBIC_TO, path.command(path.commandCount() - 1));
    }
}
