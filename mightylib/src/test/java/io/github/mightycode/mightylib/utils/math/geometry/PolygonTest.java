package io.github.mightycode.mightylib.utils.math.geometry;

import org.joml.Vector2f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PolygonTest {
    // Counter-clockwise with y up
    private static final float[] SQUARE = {0, 0, 1, 0, 1, 1, 0, 1};
    // L shape of area 3 with a reflex vertex at (1,1)
    private static final float[] L_SHAPE = {0, 0, 2, 0, 2, 1, 1, 1, 1, 2, 0, 2};

    @Test
    void builderCollectsTheVertices() {
        Polygon.PolygonBuilder builder = Polygon.CreateBuilder()
                .addVertex(new Vector2f(0, 0)).addVertex(new Vector2f(4, 0)).addVertex(new Vector2f(4, 3)).addVertex(new Vector2f(9, 9));
        assertEquals(4, builder.size());
        assertEquals(new Vector2f(4, 3), builder.get(2));

        assertEquals(new Vector2f(9, 9), builder.pop());
        builder.removeVertex(0);
        assertEquals(2, builder.size());

        Polygon polygon = builder.build();
        assertEquals(2, polygon.size());
        assertEquals(new Vector2f(4, 0), polygon.get(0));
        assertEquals(new Vector2f(4, 3), polygon.get(1));
    }

    @Test
    void boundingBoxCoversAllVertices() {
        Polygon polygon = new Polygon(new float[]{1, 5, -2, 3, 4, -1, 0, 8});
        assertEquals(new Vector4f(-2, -1, 4, 8), polygon.getBoundingBox());
    }

    @Test
    void boundingBoxOfASinglePoint() {
        assertEquals(new Vector4f(3, 4, 3, 4), new Polygon(new float[]{3, 4}).getBoundingBox());
    }

    @Test
    void boundingBoxIsACopy() {
        Polygon polygon = new Polygon(SQUARE);
        polygon.getBoundingBox().set(9, 9, 9, 9);
        assertEquals(new Vector4f(0, 0, 1, 1), polygon.getBoundingBox());
    }

    @Test
    void getReturnsACopyOfTheVertex() {
        Polygon polygon = new Polygon(SQUARE);
        polygon.get(1).set(7, 7);
        assertEquals(new Vector2f(1, 0), polygon.get(1));
    }

    @Test
    void indexOutOfThePolygonIsRefused() {
        Polygon square = new Polygon(SQUARE);

        assertThrows(IndexOutOfBoundsException.class, () -> square.get(4));
        assertThrows(IndexOutOfBoundsException.class, () -> square.get(-1));
    }

    @Test
    void convexAndConcavePolygons() {
        assertTrue(new Polygon(SQUARE).isConvex());
        assertTrue(new Polygon(new float[]{0, 0, 0, 1, 1, 1, 1, 0}).isConvex(), "either winding order");
        assertTrue(new Polygon(new float[]{0, 0, 4, 0, 2, 3}).isConvex());
        assertFalse(new Polygon(L_SHAPE).isConvex());
    }
}
