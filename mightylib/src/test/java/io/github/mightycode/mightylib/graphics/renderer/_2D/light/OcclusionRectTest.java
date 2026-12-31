package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import org.joml.Vector2d;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;

import static org.junit.jupiter.api.Assertions.*;

// The rectangle of the occlusion image: the view and the lights with shadows, in whole pixels of the view, cut at the
// limit, and the box of the world it shows
class OcclusionRectTest {
    static final int WIDTH = 480;
    static final int HEIGHT = 272;

    // A camera at 16 pixels per unit of a window never created: 30 x 17 units at zoom 1, centered on (15, 8.5)
    static Camera2D camera(float zoom, float rotation) {
        Camera2D camera = new Camera2D(window(), new Vector2f());
        camera.setPixelSnap(EPixelSnap.OFF);
        camera.setPixelsPerUnit(16);
        camera.setZoomLevel(zoom);
        camera.setRotation(rotation);
        camera.setViewCenter(15f, 8.5f);
        return camera;
    }

    // A window never created
    static WindowInfo window() {
        try {
            Constructor<WindowInfo> constructor = WindowInfo.class.getDeclaredConstructor();
            constructor.setAccessible(true);
            WindowInfo info = constructor.newInstance();
            info.getVirtualSizeRef().set(WIDTH, HEIGHT);
            return info;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static OcclusionRect rect(Camera2D camera) {
        OcclusionRect rect = new OcclusionRect();
        rect.viewOf(camera, WIDTH, HEIGHT);
        return rect;
    }

    private static void assertRect(int x, int y, int width, int height, OcclusionRect rect) {
        assertEquals(x + ", " + y + ", " + width + " x " + height,
                rect.x() + ", " + rect.y() + ", " + rect.width() + " x " + rect.height());
    }

    private static void assertGridBox(int x, int y, int width, int height, OcclusionRect rect) {
        assertEquals(x, rect.gridX(), 1, "left");
        assertEquals(y, rect.gridY(), 1, "top");
        assertEquals(width, rect.gridWidth(), 2, "width");
        assertEquals(height, rect.gridHeight(), 2, "height");
    }

    @Test
    void theViewAloneIsTheViewWhateverItsCamera() {
        Camera2D camera = camera(1f, 0f);
        OcclusionRect rect = rect(camera);
        assertFalse(rect.finish(4096));
        assertRect(0, 0, WIDTH, HEIGHT, rect);
        assertGridBox(0, 0, WIDTH, HEIGHT, rect);
        assertEquals(1f, rect.zoom());
        assertEquals(16f, rect.pixelsPerUnit());

        // Between two pixels: the pixels of the image are still those of the view
        camera.setPos(0.4f / 16, 0.4f / 16);
        rect = rect(camera);
        rect.finish(4096);
        assertRect(0, 0, WIDTH, HEIGHT, rect);

        // Zoomed and turned: as many pixels, less of the world, more of its box
        rect = rect(camera(2f, 0f));
        rect.finish(4096);
        assertRect(0, 0, WIDTH, HEIGHT, rect);
        assertEquals(2f, rect.zoom());
        assertGridBox(120, 68, 240, 136, rect);
        // By a quarter: the world turns around its origin, the view of (15, 8.5) shows around (8.5, -15)
        rect = rect(camera(1f, (float) (Math.PI / 2)));
        rect.finish(4096);
        assertRect(0, 0, WIDTH, HEIGHT, rect);
        assertGridBox(0, -480, 272, 480, rect);
    }

    @Test
    void theLightsWithShadowsMakeItsMargins() {
        OcclusionRect rect = rect(camera(1f, 0f));
        assertTrue(rect.touchesView(-4f, 2f, 1f, 6f));
        assertFalse(rect.touchesView(-8f, 2f, -1f, 6f), "left of the view");
        rect.include(-4f, 2f, 1f, 6f);
        rect.include(28f, 10f, 34f, 20f);
        rect.finish(4096);
        assertRect(-64, 0, 34 * 16 + 64, 20 * 16, rect);
        assertGridBox(-64, 0, 34 * 16 + 64, 20 * 16, rect);

        // Zoomed by 2, the view shows from (7.5, 4.25) to (22.5, 12.75): 32 pixels in a unit
        rect = rect(camera(2f, 0f));
        assertFalse(rect.touchesView(-4f, 2f, 1f, 6f), "out of the view now");
        rect.include(5f, 5f, 10f, 13f);
        rect.finish(4096);
        assertRect(-80, 0, WIDTH + 80, HEIGHT + 8, rect);
        assertGridBox(80, 68, 280, 140, rect);

        // The margins are whole pixels, the camera between two or not
        Camera2D camera = camera(1f, 0f);
        camera.setPos(0.4f / 16, 0f);
        rect = rect(camera);
        rect.include(-4f, 2f, 1f, 6f);
        rect.finish(4096);
        assertRect(-65, 0, WIDTH + 65, HEIGHT, rect);
    }

    @Test
    void aTurnedCameraTakesTheBoxOfTheLightOnTheScreen() {
        // By an eighth: a light of 4 x 4 units is 4 x sqrt(2) units wide on the screen
        Camera2D camera = camera(1f, (float) (Math.PI / 4));
        Vector2f corner = camera.screenToWorld(0, 136, new Vector2f());
        OcclusionRect rect = rect(camera);
        assertTrue(rect.touchesView(corner.x - 2, corner.y - 2, corner.x + 2, corner.y + 2));
        rect.include(corner.x - 2, corner.y - 2, corner.x + 2, corner.y + 2);
        rect.finish(4096);
        int margin = (int) Math.ceil(2 * Math.sqrt(2) * 16);
        assertRect(-margin, 0, WIDTH + margin, HEIGHT, rect);

        // In the box of the view turned back, not in the view
        Vector2f outside = camera.screenToWorld(-100, -100, new Vector2f());
        assertFalse(rect(camera).touchesView(outside.x - 1, outside.y - 1, outside.x + 1, outside.y + 1));
    }

    @Test
    void aPointIsPutOnTheScreenAsTheCameraDoes() {
        Camera2D camera = camera(1.5f, 0.3f);
        Vector2d pixel = new Vector2d();
        for (float x = -20; x < 40; x += 7) {
            OcclusionRect.ToPixel(camera.getViewMatrix(), camera.getProjectionMatrix(), x, x * 0.5f, WIDTH, HEIGHT,
                    pixel);
            Vector2f screen = camera.worldToScreen(x, x * 0.5f, new Vector2f());
            assertEquals(screen.x, pixel.x, 1 / OcclusionRect.STEPS);
            assertEquals(screen.y, pixel.y, 1 / OcclusionRect.STEPS);
        }
    }

    @Test
    void aSideAboveTheLimitIsCutAroundTheView() {
        OcclusionRect rect = rect(camera(1f, 0f));
        // 100 units of lights on the left, 10 on the right
        rect.include(-100f, 0f, 40f, 17f);
        assertTrue(rect.finish(1000));
        assertTrue(rect.isCut());
        // The right lights (160 pixels) fit in half of what is left: all of them, the rest on the left
        assertRect(40 * 16 - 1000, 0, 1000, 272, rect);
        assertGridBox(40 * 16 - 1000, 0, 1000, 272, rect);

        // A view larger than the limit: centered on it
        rect = rect(camera(1f, 0f));
        assertTrue(rect.finish(200));
        assertRect(140, 36, 200, 200, rect);
        assertThrows(IllegalArgumentException.class, () -> rect(camera(1f, 0f)).finish(0));
    }

    @Test
    void anotherZoomAlongXThanAlongYKeepsTheAreas() {
        Camera2D camera = camera(1f, 0f);
        camera.setZoomLevel(new Vector2f(4f, 1f));
        assertEquals(2f, rect(camera).zoom());
    }
}
