package io.github.mightycode.mightylib.utils.math.geometry;

import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GeometryMathTest {

    @Test
    void crossProductOfTheTwoSidesAroundB() {
        // B = (1,0) is the corner: BA = (-1,0), BC = (0,1) -> -1
        assertEquals(-1f, GeometryMath.CrossProductLength(0, 0, 1, 0, 1, 1));
        assertEquals(1f, GeometryMath.CrossProductLength(1, 1, 1, 0, 0, 0), "swapping A and C changes the sign");
        assertEquals(0f, GeometryMath.CrossProductLength(0, 0, 1, 1, 2, 2), "aligned points");
        assertEquals(-1f, GeometryMath.CrossProductLength(new Vector2f(0, 0), new Vector2f(1, 0), new Vector2f(1, 1)));
    }

    @Test
    void crossProductGrowsWithTheSides() {
        assertEquals(-6f, GeometryMath.CrossProductLength(0, 0, 2, 0, 2, 3));
    }

    @Test
    void convexCornerIsANegativeCrossProduct() {
        assertTrue(GeometryMath.IsConvex(0, 0, 1, 0, 1, 1));
        assertFalse(GeometryMath.IsConvex(1, 1, 1, 0, 0, 0));
        assertFalse(GeometryMath.IsConvex(0, 0, 1, 1, 2, 2), "aligned points are not a corner");
        assertTrue(GeometryMath.IsConvex(new Vector2f(0, 0), new Vector2f(1, 0), new Vector2f(1, 1)));
    }
}
