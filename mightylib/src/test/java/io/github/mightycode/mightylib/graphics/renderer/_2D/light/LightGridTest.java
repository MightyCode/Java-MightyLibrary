package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// Where the pixels of the light image are under a finer surface: the origin of the world on a whole one, the image read
// moved back by whole pixels of the surface
class LightGridTest {
    private static final int WIDTH = OcclusionRectTest.WIDTH;
    private static final int HEIGHT = OcclusionRectTest.HEIGHT;
    // Of the camera of OcclusionRectTest
    private static final float PIXELS_PER_UNIT = 16f;

    static LightGrid grid(Camera2D camera, int scale) {
        LightGrid grid = new LightGrid();
        grid.resize(WIDTH, HEIGHT, scale);
        grid.place(camera);
        return grid;
    }

    // Its top left corner at these pixels of the world
    private static Camera2D cameraAt(double pixelX, double pixelY) {
        Camera2D camera = OcclusionRectTest.camera(1f, 0f);
        camera.setPos((float) (pixelX / PIXELS_PER_UNIT), (float) (pixelY / PIXELS_PER_UNIT));
        return camera;
    }

    @Test
    void aSurfaceOfTheVirtualSizeHasNoMarginAndNoMove() {
        for (double at : new double[]{0, 0.25, 0.5, -7.75}) {
            LightGrid grid = grid(cameraAt(at, at), 1);
            assertEquals(0, grid.margin());
            assertEquals(WIDTH, grid.width());
            assertEquals(HEIGHT, grid.height());
            assertEquals(0, grid.moveX());
            assertEquals(0, grid.moveY());
            assertEquals(0, grid.readOffset().x);
            assertEquals(0, grid.readOffset().y);
        }
    }

    @Test
    void theViewMovesToTheNearestPixelAndIsReadMovedBack() {
        for (int scale : new int[]{2, 3, 5}) {
            for (int i = -2 * scale; i <= 2 * scale; ++i) {
                String name = "scale " + scale + ", step " + i;
                // The origin of the world is at -i / scale; a half goes down, as the place of a camera goes up
                double origin = -i / (double) scale;
                double move = Math.ceil(origin - 0.5) - origin;
                LightGrid grid = grid(cameraAt(i / (double) scale, i / (double) scale), scale);
                assertEquals(1, grid.margin());
                assertEquals(WIDTH + 2, grid.width());
                assertEquals(HEIGHT + 2, grid.height());
                assertEquals(move, grid.moveX(), 1e-9, name);
                assertEquals(move, grid.moveY(), 1e-9, name);
                assertEquals(Math.rint(scale * (1 + move)), grid.readOffset().x, name);
                assertEquals(Math.rint(scale * (1 - move)), grid.readOffset().y, name);
                assertInTheImage(grid, name);
            }
        }
    }

    // Every pixel of the surface reads the image, its margin at most
    private static void assertInTheImage(LightGrid grid, String name) {
        assertTrue(grid.readOffset().x >= 0 && grid.readOffset().y >= 0, name);
        assertTrue((WIDTH * grid.scale() - 1 + grid.readOffset().x) / grid.scale() < grid.width(), name);
        assertTrue((HEIGHT * grid.scale() - 1 + grid.readOffset().y) / grid.scale() < grid.height(), name);
    }

    // A half: where the view of a surface of the virtual size, rounded to its pixels, puts the world
    @Test
    void aHalfIsRoundedAsTheViewOfAVirtualSurface() {
        for (int flip = 0; flip < 2; ++flip) {
            for (double at : new double[]{0.5, 1.5, -0.5, -3.5}) {
                Camera2D camera = cameraAt(at, at);
                if (flip == 1)
                    camera.invertView();
                LightGrid grid = grid(camera, 2);
                Vector2f fine = camera.worldToScreen(0, 0, new Vector2f());
                camera.setPixelSnap(EPixelSnap.ON);
                Vector2f rounded = camera.worldToScreen(0, 0, new Vector2f());
                assertEquals(rounded.x, fine.x + grid.moveX(), 1e-4, at + ", flip " + flip);
                assertEquals(rounded.y, fine.y + grid.moveY(), 1e-4, at + ", flip " + flip);
            }
        }
    }

    @Test
    void farFromTheOriginTheViewIsStillOnThePixelsOfTheSurface() {
        for (int i = 0; i < 4; ++i) {
            LightGrid grid = grid(cameraAt(100_000 + i / 4.0, -50_000 - i / 4.0), 4);
            assertEquals(0, Math.abs(grid.moveX() * 4 - Math.rint(grid.moveX() * 4)), 1e-6);
            assertEquals(Math.rint(4 * (1 + grid.moveX())), grid.readOffset().x);
            assertEquals(Math.rint(4 * (1 - grid.moveY())), grid.readOffset().y);
            // The same place of the world, from one step to the next
            assertEquals(i / 4.0 + (i > 1 ? -1 : 0), grid.moveX(), 1e-6);
        }
    }

    // A view that is not rounded: read at the nearest pixel of the surface
    @Test
    void aViewBetweenTwoPixelsOfTheSurfaceIsReadAtTheNearest() {
        LightGrid grid = grid(cameraAt(0.3, 0.1), 2);
        assertEquals(0.3, grid.moveX(), 0.005);
        assertEquals(0.1, grid.moveY(), 0.005);
        assertEquals(3, grid.readOffset().x);
        assertEquals(2, grid.readOffset().y);
        for (double at = -1; at < 1; at += 0.03)
            assertInTheImage(grid(cameraAt(at, -at), 3), "at " + at);
    }

    @Test
    void aViewThatIsNotFlatIsNotMoved() {
        Camera2D camera = new Camera2D(OcclusionRectTest.window(), new Vector2f(0.3f, 0.3f)) {
            @Override
            protected void writeProjection() {
                projection.setPerspective(1f, 1.5f, 0.1f, 100f);
            }
        };
        camera.setPixelSnap(EPixelSnap.OFF);
        LightGrid grid = grid(camera, 2);
        assertEquals(1, grid.margin());
        assertEquals(0, grid.moveX());
        assertEquals(0, grid.moveY());
        assertEquals(2, grid.readOffset().x);
        assertEquals(2, grid.readOffset().y);
    }
}
