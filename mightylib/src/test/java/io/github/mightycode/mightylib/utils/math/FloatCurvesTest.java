package io.github.mightycode.mightylib.utils.math;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorGradient;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link FloatRange}, {@link FloatCurve} and {@link ColorGradient}: bounds, refusals, no allocation. */
class FloatCurvesTest {
    private static final float EPSILON = 1e-6f;

    @Test
    void aRangeDrawsBetweenItsBounds() {
        FloatRange range = FloatRange.of(2, 5);
        Random random = new Random(1);
        for (int i = 0; i < 1000; ++i) {
            float value = range.pick(random);
            assertTrue(value >= 2 && value <= 5, "Out of the range: " + value);
        }
        assertEquals(2, range.lerp(-1));
        assertEquals(3.5f, range.lerp(0.5f), EPSILON);
        assertEquals(5, range.lerp(2));
        assertFalse(range.isFixed());
    }

    @Test
    void aRangeOfOneValueDrawsNothing() {
        FloatRange range = FloatRange.of(3);
        Random random = new Random(1);
        assertEquals(3, range.pick(random));
        // The generator was not used: it gives the first value of its seed
        assertEquals(new Random(1).nextFloat(), random.nextFloat());
        assertTrue(range.isFixed());
        assertEquals("3.0", range.toString());
    }

    @Test
    void aRangeRefusesBadBounds() {
        assertThrows(IllegalArgumentException.class, () -> FloatRange.of(2, 1));
        assertThrows(IllegalArgumentException.class, () -> FloatRange.of(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> FloatRange.of(0, Float.POSITIVE_INFINITY));
        assertEquals(FloatRange.of(1, 2), FloatRange.of(1, 2));
        assertEquals(FloatRange.of(1, 2).hashCode(), FloatRange.of(1, 2).hashCode());
        assertNotEquals(FloatRange.of(1, 2), FloatRange.of(1, 3));
    }

    @Test
    void aCurveInterpolatesBetweenItsKeys() {
        FloatCurve curve = FloatCurve.of(new float[]{0.2f, 0.6f, 1}, new float[]{1, 3, 0});
        assertEquals(1, curve.evaluate(0));
        assertEquals(1, curve.evaluate(0.2f));
        assertEquals(2, curve.evaluate(0.4f), EPSILON);
        assertEquals(3, curve.evaluate(0.6f), EPSILON);
        assertEquals(1.5f, curve.evaluate(0.8f), EPSILON);
        assertEquals(0, curve.evaluate(1));
        assertEquals(0, curve.evaluate(7));
        assertEquals(1, curve.evaluate(-7));
        assertEquals(3, curve.keyCount());
        assertEquals(0.6f, curve.time(1));
        assertEquals(3, curve.value(1));
        assertFalse(curve.isConstant());
    }

    @Test
    void aCurveOfOneKeyIsConstant() {
        FloatCurve curve = FloatCurve.of(new float[]{0.5f}, new float[]{4});
        assertEquals(4, curve.evaluate(0));
        assertEquals(4, curve.evaluate(0.5f));
        assertEquals(4, curve.evaluate(1));
        assertTrue(curve.isConstant());
        assertTrue(FloatCurve.constant(2).isConstant());
        assertEquals(0.25f, FloatCurve.linear(0, 1).evaluate(0.25f), EPSILON);
    }

    @Test
    void twoKeysOfTheSameTimeMakeAJump() {
        FloatCurve curve = FloatCurve.of(new float[]{0, 0.5f, 0.5f, 1}, new float[]{0, 0, 1, 1});
        assertEquals(0, curve.evaluate(0.49f));
        assertEquals(1, curve.evaluate(0.5f));
    }

    @Test
    void aCurveRefusesBadKeys() {
        assertThrows(IllegalArgumentException.class, () -> FloatCurve.of(new float[0], new float[0]));
        assertThrows(IllegalArgumentException.class, () -> FloatCurve.of(new float[]{0, 1}, new float[]{1}));
        assertThrows(IllegalArgumentException.class, () -> FloatCurve.of(new float[]{0.5f, 0.2f}, new float[]{1, 2}));
        assertThrows(IllegalArgumentException.class, () -> FloatCurve.of(new float[]{0, 1.5f}, new float[]{1, 2}));
        assertThrows(IllegalArgumentException.class, () -> FloatCurve.of(new float[]{-0.1f}, new float[]{1}));
        assertThrows(IllegalArgumentException.class, () -> FloatCurve.of(new float[]{Float.NaN}, new float[]{1}));
        assertThrows(IllegalArgumentException.class, () -> FloatCurve.of(new float[]{0}, new float[]{Float.NaN}));
    }

    @Test
    void aCurveCopiesItsArrays() {
        float[] times = {0, 1};
        float[] values = {1, 2};
        FloatCurve curve = FloatCurve.of(times, values);
        values[1] = 50;
        times[0] = 1;
        assertEquals(1.5f, curve.evaluate(0.5f), EPSILON);
        assertEquals(curve, FloatCurve.linear(1, 2));
        assertEquals(curve.hashCode(), FloatCurve.linear(1, 2).hashCode());
        assertNotEquals(curve, FloatCurve.linear(1, 3));
        assertEquals("[[0.0, 1.0], [1.0, 2.0]]", curve.toString());
    }

    @Test
    void aGradientInterpolatesEachComponent() {
        ColorGradient gradient = ColorGradient.of(new float[]{0, 0.5f, 1}, new Vector4f[]{
                new Vector4f(1, 0, 0, 1), new Vector4f(0, 1, 0, 1), new Vector4f(0, 1, 0, 0)});
        Vector4f color = new Vector4f();
        assertEquals(new Vector4f(1, 0, 0, 1), gradient.evaluate(-1, color));
        assertEquals(new Vector4f(0.5f, 0.5f, 0, 1), gradient.evaluate(0.25f, color));
        assertEquals(new Vector4f(0, 1, 0, 0.5f), gradient.evaluate(0.75f, color));
        assertEquals(new Vector4f(0, 1, 0, 0), gradient.evaluate(3, color));
        float[] components = new float[6];
        gradient.evaluate(0.25f, components, 2);
        assertEquals(0.5f, components[2], EPSILON);
        assertEquals(0.5f, components[3], EPSILON);
        assertEquals(0, components[4], EPSILON);
        assertEquals(1, components[5], EPSILON);
        gradient.evaluate(1, components, 0);
        assertEquals(0, components[3], EPSILON);
        assertEquals(3, gradient.keyCount());
        assertEquals(0.5f, gradient.time(1));
        assertEquals(new Color4f(0, 1, 0, 1), gradient.color(1));
        assertFalse(gradient.isConstant());
    }

    @Test
    void aGradientOfOneKeyIsConstant() {
        Vector4f key = new Vector4f(0.1f, 0.2f, 0.3f, 0.4f);
        ColorGradient gradient = ColorGradient.constant(key);
        key.set(9);
        Vector4f color = new Vector4f();
        assertEquals(new Vector4f(0.1f, 0.2f, 0.3f, 0.4f), gradient.evaluate(0.7f, color));
        assertTrue(gradient.isConstant());
        assertEquals(gradient, ColorGradient.constant(new Vector4f(0.1f, 0.2f, 0.3f, 0.4f)));
        assertEquals(gradient.hashCode(), ColorGradient.constant(new Vector4f(0.1f, 0.2f, 0.3f, 0.4f)).hashCode());
        assertNotEquals(gradient, ColorGradient.constant(new Vector4f(1)));
        assertEquals("[[0.0, #FF0000FF], [1.0, #0000FFFF]]",
                ColorGradient.linear(new Vector4f(1, 0, 0, 1), new Vector4f(0, 0, 1, 1)).toString());
    }

    @Test
    void aGradientRefusesBadKeys() {
        Vector4f white = new Vector4f(1);
        assertThrows(IllegalArgumentException.class, () -> ColorGradient.of(new float[0], new Vector4f[0]));
        assertThrows(IllegalArgumentException.class,
                () -> ColorGradient.of(new float[]{0, 1}, new Vector4f[]{white}));
        assertThrows(IllegalArgumentException.class,
                () -> ColorGradient.of(new float[]{1, 0}, new Vector4f[]{white, white}));
        assertThrows(IllegalArgumentException.class,
                () -> ColorGradient.of(new float[]{0}, new Vector4f[]{new Vector4f(Float.NaN, 0, 0, 1)}));
    }

    @Test
    void readingAllocatesNothing() {
        FloatRange range = FloatRange.of(1, 2);
        FloatCurve curve = FloatCurve.of(new float[]{0, 0.3f, 1}, new float[]{1, 3, 0});
        ColorGradient gradient = ColorGradient.linear(new Vector4f(1, 0, 0, 1), new Vector4f(0, 0, 1, 0));
        Random random = new Random(3);
        Vector4f color = new Vector4f();
        float[] components = new float[4];
        float[] sum = new float[1];
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                float time = (i % 100) / 100f;
                sum[0] += range.pick(random) + curve.evaluate(time) + gradient.evaluate(time, color).x;
                gradient.evaluate(time, components, 0);
            }
        }, 5000);
    }
}
