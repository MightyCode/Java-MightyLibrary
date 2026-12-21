package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;

import static org.junit.jupiter.api.Assertions.*;

// A light out of the view of the camera of its lighting is not drawn; a light touching it is; without GL
class Lighting2DCullTest {
    // A camera of a window never created: 480 x 270 virtual pixels at 16 pixels per unit, 30 x 16.875 units
    private static Camera2D camera() throws ReflectiveOperationException {
        Constructor<WindowInfo> constructor = WindowInfo.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        WindowInfo info = constructor.newInstance();
        info.getVirtualSizeRef().set(480, 270);
        Camera2D camera = new Camera2D(info, new Vector2f());
        camera.setPixelsPerUnit(16);
        return camera;
    }

    @Test
    void aLightOutOfTheViewIsLeftOut() throws ReflectiveOperationException {
        Camera2D camera = camera();
        LightCulling culling = new LightCulling();
        culling.viewOf(camera);
        PointLight2D light = new PointLight2D(4f, 4f);

        assertTrue(culling.visible(light, 15f, 8f), "in the middle");
        assertTrue(culling.visible(light, -1.9f, 8f), "its box touches the left edge");
        assertFalse(culling.visible(light, -3f, 8f), "left of the view");
        assertFalse(culling.visible(light, 40f, 8f), "right of the view");
        assertFalse(culling.visible(light, 15f, 30f), "below the view");

        // The camera moved: the view follows
        camera.setPos(new Vector2f(30f, 0f));
        culling.viewOf(camera);
        assertTrue(culling.visible(light, 40f, 8f));
        assertFalse(culling.visible(light, 15f, 8f));
    }

    @Test
    void theViewDrawnBetweenTwoTicksIsTheOneRead() throws ReflectiveOperationException {
        Camera2D camera = camera();
        // The position kept is still the one of the tick (0, 0), the view is drawn 2 units to the right
        camera.setDrawnViewCenter(17f, 8.4375f);
        LightCulling culling = new LightCulling();
        culling.viewOf(camera);
        PointLight2D light = new PointLight2D(1f, 1f);
        assertTrue(culling.visible(light, 31.5f, 8f), "in the view drawn, right of the position kept");
        assertFalse(culling.visible(light, 1f, 8f), "left of the view drawn");
    }

    @Test
    void aTurnedCameraSeesTheBoxOfItsViewTurnedBack() throws ReflectiveOperationException {
        Camera2D camera = camera();
        camera.setRotation(0.5f);
        LightCulling culling = new LightCulling();
        culling.viewOf(camera);
        // Outside the view unturned, inside the view turned
        assertTrue(culling.visible(new PointLight2D(1f, 1f), 15f, -3f));

        // Far from the origin the world turns around: a quarter of a turn, the view of (115, 58.4) shows around
        // (58.4, -115), 16.875 x 30 units
        camera.setPos(new Vector2f(100f, 50f));
        camera.setRotation((float) (Math.PI / 2));
        culling.viewOf(camera);
        PointLight2D light = new PointLight2D(1f, 1f);
        assertTrue(culling.visible(light, 58.4f, -115f), "in the middle of the view");
        assertTrue(culling.visible(light, 51f, -101f), "in a corner of the view");
        assertFalse(culling.visible(light, 48f, -115f), "left of the view");
        assertFalse(culling.visible(light, 115f, 58.4f), "in the view unturned");
    }
}
