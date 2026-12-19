package io.github.mightycode.mightylib.graphics.path;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

// The exact box of the curves of a path: their extremes, not their control points
class PathBoundsTest {
    private final float[] box = new float[4];

    @Test
    void theBoxOfTheCurvesIsInsideTheBoxOfTheControlPoints() {
        // A circle of radius 40 around (50, 50) made of cubics: the box of the circle
        VectorPath circle = new VectorPath.Builder().moveTo(90, 50).arcTo(40, 40, 0, false, true, 10, 50)
                .arcTo(40, 40, 0, false, true, 90, 50).close().build();
        PathBounds.Of(circle, box);
        assertArrayEquals(new float[]{10, 10, 90, 90}, box, 1e-3f);
        // A quadratic: its apex at t = 1/2, y = 50, not its control point (100)
        PathBounds.Of(new VectorPath.Builder().moveTo(0, 0).quadTo(50, 100, 100, 0).build(), box);
        assertArrayEquals(new float[]{0, 0, 100, 50}, box, 1e-4f);
        // A cubic of two extremes on y: y = 300 t (1 - t) (1 - 2 t), 300 sqrt(3) / 18 above and below
        PathBounds.Of(new VectorPath.Builder().moveTo(0, 0).cubicTo(30, 100, 70, -100, 100, 0).build(), box);
        float extreme = (float) (300 * Math.sqrt(3) / 18);
        assertArrayEquals(new float[]{0, -extreme, 100, extreme}, box, 1e-3f);
        // Lines: their points
        PathBounds.Of(new VectorPath.Builder().moveTo(-5, 3).lineTo(7, -2).lineTo(1, 9).build(), box);
        assertArrayEquals(new float[]{-5, -2, 7, 9}, box);
    }

    @Test
    void anEmptyPathHasNoBox() {
        PathBounds.Of(VectorPath.EMPTY, box);
        assertEquals(Float.POSITIVE_INFINITY, box[0]);
        assertEquals(Float.NEGATIVE_INFINITY, box[2]);
    }
}
