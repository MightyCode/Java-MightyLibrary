package io.github.mightycode.mightylib.graphics.game;

import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.TileShape;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The zones of an oriented tile are where the renderer draws the texel they cover
class TileShapeOrientationTest {
    // Corners of a tile on the screen in the drawing order of TileMapRenderer: top left, bottom left, bottom right,
    // top right (y down), in a tile of 1 x 1
    private static final float[][] SCREEN_CORNERS = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};

    @Test
    void everyOrientationMatchesTheRenderer() {
        for (int flip = 0; flip < 4; ++flip) {
            for (int rotation = 0; rotation < 4; ++rotation) {
                float[] texture = new float[8];
                // Texture rect (left, right, top, bottom) of the whole tile
                TileMapRenderer.setTexturePosition(texture, 0, new Vector4f(0, 1, 0, 1), rotation, flip);
                for (int corner = 0; corner < 4; ++corner) {
                    TileShape texel = TileShape.box(EMapObjectShape.POINT, texture[2 * corner] * 16,
                            texture[2 * corner + 1] * 16, 0, 0, "", MapProperties.EMPTY);
                    TileShape shown = texel.oriented(flip * 4 + rotation, 16, 16);
                    String where = "flip " + flip + ", rotation " + rotation + ", corner " + corner;
                    assertEquals(SCREEN_CORNERS[corner][0] * 16, shown.x(), 1e-5, where);
                    assertEquals(SCREEN_CORNERS[corner][1] * 16, shown.y(), 1e-5, where);
                }
            }
        }
    }

    @Test
    void boxOfEachOrientation() {
        TileShape box = TileShape.box(EMapObjectShape.RECTANGLE, 0, 0, 8, 4, "", MapProperties.EMPTY);

        assertBox(0, 0, 8, 4, box.oriented(0, 16, 16));
        assertSame(box, box.oriented(0, 16, 16));
        assertBox(12, 0, 4, 8, box.oriented(1, 16, 16));
        assertBox(8, 12, 8, 4, box.oriented(2, 16, 16));
        assertBox(0, 8, 4, 8, box.oriented(3, 16, 16));
        assertBox(8, 0, 8, 4, box.oriented(4, 16, 16));
        assertBox(0, 12, 8, 4, box.oriented(8, 16, 16));
        assertBox(8, 12, 8, 4, box.oriented(12, 16, 16));
        assertBox(12, 8, 4, 8, box.oriented(5, 16, 16));
    }

    @Test
    void pointsFollowTheirBox() {
        TileShape triangle = TileShape.path(EMapObjectShape.POLYGON, 0, 0, new float[]{0, 0, 16, 16, 0, 16}, "",
                MapProperties.EMPTY);
        TileShape flipped = triangle.oriented(4, 16, 16);
        assertBox(0, 0, 16, 16, flipped);
        assertEquals(16f, flipped.pointX(0));
        assertEquals(0f, flipped.pointY(0));
        assertEquals(0f, flipped.pointX(1));
        assertEquals(16f, flipped.pointY(1));
        assertEquals(16f, flipped.pointX(2));
        assertEquals(16f, flipped.pointY(2));
    }

    private static void assertBox(float x, float y, float width, float height, TileShape shape) {
        assertEquals(x, shape.x(), 1e-5, "x of " + shape);
        assertEquals(y, shape.y(), 1e-5, "y of " + shape);
        assertEquals(width, shape.width(), 1e-5, "width of " + shape);
        assertEquals(height, shape.height(), 1e-5, "height of " + shape);
    }
}
