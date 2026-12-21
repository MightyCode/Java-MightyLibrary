package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;

import static org.junit.jupiter.api.Assertions.*;

// The view of a camera of a window never created: 480 x 270 virtual pixels, a unit per pixel
class WorldViewTest {
    private final WorldView worldView = new WorldView();

    private static Camera2D camera() throws ReflectiveOperationException {
        Constructor<WindowInfo> constructor = WindowInfo.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        WindowInfo info = constructor.newInstance();
        info.getVirtualSizeRef().set(480, 270);
        return new Camera2D(info, new Vector2f());
    }

    @Test
    void theBoxOfAViewMovedAndZoomed() throws ReflectiveOperationException {
        Camera2D camera = camera();
        camera.setZoomLevel(new Vector2f(2f, 2f));
        camera.setViewCenter(1000f, 500f);
        worldView.read(camera);
        assertEquals(1000f, worldView.center().x, 1f);
        assertEquals(500f, worldView.center().y, 1f);
        assertTrue(worldView.touches(1115f, 490f, 1200f, 510f), "the right edge of the view, at 1120");
        assertFalse(worldView.touches(1125f, 490f, 1200f, 510f), "right of the view");
    }

    @Test
    void theBoxOfATurnedView() throws ReflectiveOperationException {
        Camera2D camera = camera();
        camera.setRotation((float) (Math.PI / 2));
        camera.setViewCenter(1000f, 500f);
        worldView.read(camera);
        // The world turns around its origin: the view of (1000, 500) shows around (500, -1000), its sides exchanged
        assertEquals(500f, worldView.center().x, 1f);
        assertEquals(-1000f, worldView.center().y, 1f);
        assertTrue(worldView.touches(490f, -775f, 510f, -700f), "the lower edge of the view, at -760");
        assertFalse(worldView.touches(640f, -1010f, 700f, -990f), "right of the view, at 635");
    }
}
