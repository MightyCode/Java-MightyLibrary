package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;

import static org.junit.jupiter.api.Assertions.*;

// The rectangle of the occlusion image: the view and the lights with shadows, in whole pixels, cut at the limit
class OcclusionRectTest {
    // A view of 30 x 17 units centered on (15, 8.5), at 16 pixels per unit: 480 x 272 pixels
    private static OcclusionRect view() {
        return view(15f, 8.5f, 0f);
    }

    // The same view centered on (centerX, centerY), of a camera turned by rotation (radians), of a window never created
    private static OcclusionRect view(float centerX, float centerY, float rotation) {
        try {
            Constructor<WindowInfo> constructor = WindowInfo.class.getDeclaredConstructor();
            constructor.setAccessible(true);
            WindowInfo info = constructor.newInstance();
            info.getVirtualSizeRef().set(480, 272);
            Camera2D camera = new Camera2D(info, new Vector2f());
            camera.setPixelSnap(EPixelSnap.OFF);
            camera.setPixelsPerUnit(16);
            camera.setRotation(rotation);
            camera.setViewCenter(centerX, centerY);
            OcclusionRect rect = new OcclusionRect();
            rect.viewOf(camera);
            return rect;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void theViewInWholePixels() {
        OcclusionRect rect = view();
        assertFalse(rect.finish(4096));
        assertEquals(0, rect.x());
        assertEquals(0, rect.y());
        assertEquals(480, rect.width());
        assertEquals(272, rect.height());

        // Between two pixels: rounded out
        rect = view(15.01f, 8.5f, 0f);
        rect.finish(4096);
        assertEquals(0, rect.x());
        assertEquals(481, rect.width());
    }

    @Test
    void theLightsWithShadowsGrowIt() {
        OcclusionRect rect = view();
        assertTrue(rect.touchesView(-4f, 2f, 1f, 6f));
        assertFalse(rect.touchesView(-8f, 2f, -1f, 6f), "left of the view");
        rect.include(-4f, 2f, 1f, 6f);
        rect.include(28f, 10f, 34f, 20f);
        rect.finish(4096);
        assertEquals(-64, rect.x());
        assertEquals(0, rect.y());
        assertEquals(34 * 16 + 64, rect.width());
        assertEquals(20 * 16, rect.height());
    }

    @Test
    void aTurnedCameraTakesTheBoundingBoxOfItsViewTurnedBack() {
        // Turned by a quarter: the world turns around its origin, the view of (15, 8.5) shows around (8.5, -15)
        OcclusionRect rect = view(15f, 8.5f, (float) (Math.PI / 2));
        rect.finish(4096);
        assertEquals(0, rect.x(), 1);
        assertEquals(272, rect.width(), 1);
        assertEquals(-30 * 16, rect.y(), 1);
        assertEquals(480, rect.height(), 1);

        // An eighth of a turn: wider than the view
        rect = view(0f, 0f, (float) (Math.PI / 4));
        rect.finish(4096);
        int side = (int) Math.ceil((30 + 17) * Math.sqrt(0.5) * 16);
        assertEquals(side, rect.width(), 2);
        assertEquals(side, rect.height(), 2);
    }

    @Test
    void aSideAboveTheLimitIsCutAroundTheView() {
        OcclusionRect rect = view();
        // 100 units of lights on the left, 10 on the right
        rect.include(-100f, 0f, 40f, 17f);
        assertTrue(rect.finish(1000));
        assertTrue(rect.isCut());
        assertEquals(1000, rect.width());
        assertTrue(rect.x() <= 0 && rect.x() + rect.width() >= 480, "the view kept whole");
        // The right lights (160 pixels) fit in half of what is left: all of them, the rest on the left
        assertEquals(40 * 16, rect.x() + rect.width());
        assertEquals(272, rect.height(), "the other side not cut");

        // A view larger than the limit: centered on it
        rect = view();
        assertTrue(rect.finish(200));
        assertEquals(200, rect.width());
        assertEquals(140, rect.x());
        assertEquals(36, rect.y());
        assertThrows(IllegalArgumentException.class, () -> view().finish(0));
    }
}
