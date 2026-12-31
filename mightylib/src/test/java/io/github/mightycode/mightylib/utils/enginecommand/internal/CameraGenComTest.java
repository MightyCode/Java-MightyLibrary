package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.ESurfaceResolution;
import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.main.WindowInfoTestAccess;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FollowCamera2DComponent;
import org.joml.Vector2f;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The data of the command camera about the rounding of a camera and the component that follows it, without window
class CameraGenComTest {
    // A window never created, of 480 x 270 virtual pixels
    private static Camera2D camera() throws ReflectiveOperationException {
        Constructor<WindowInfo> constructor = WindowInfo.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        WindowInfo info = constructor.newInstance();
        info.getVirtualSizeRef().set(480, 270);
        Camera2D camera = new Camera2D(info, new Vector2f());
        camera.setPixelsPerUnit(16f);
        return camera;
    }

    // The step of the rounding: the virtual pixel, or the pixel of a window 5 times larger
    @Test
    void theRoundingStepIsDescribed() {
        WindowInfo info = WindowInfoTestAccess.createFine(480, 270, 5);
        Camera2D camera = new Camera2D(info, new Vector2f());
        camera.setPixelsPerUnit(16f);
        camera.setZoomLevel(2f);
        JSONObject json = CameraGenCom.describe(camera);
        assertTrue(json.getBoolean("pixelSnapped"));
        assertEquals("[160,160]", json.getJSONArray("surfacePixelsPerUnit").toString());

        WindowInfoTestAccess.setSurfaceResolution(info, ESurfaceResolution.VIRTUAL);
        assertEquals("[32,32]", CameraGenCom.describe(camera).getJSONArray("surfacePixelsPerUnit").toString());
    }

    @Test
    void theFollowIsDescribed() throws ReflectiveOperationException {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera()).setSmoothing(0.15f, 0.3f)
                .setDeadZone(0.25f, 0.5f).setOffset(0f, -2f);
        JSONObject json = CameraGenCom.describe(follow);
        assertFalse(json.getBoolean("target"));
        assertFalse(json.has("aim"));
        assertFalse(json.has("bounds"));
        assertEquals("[15,8.438]", json.getJSONArray("goal").toString());
        assertEquals("[0.15,0.3]", json.getJSONArray("smoothing").toString());
        assertEquals("[0.25,0.5]", json.getJSONArray("deadZone").toString());
        assertEquals("[0,-2]", json.getJSONArray("offset").toString());

        follow.setTarget(new Vector2f(100f, 100f)).setBounds(0f, 0f, 60f, 40f).snapToTarget();
        json = CameraGenCom.describe(follow);
        assertTrue(json.getBoolean("target"));
        assertEquals("[100,98]", json.getJSONArray("aim").toString());
        assertEquals("[45,31.563]", json.getJSONArray("shown").toString());
        assertEquals("[0,0,60,40]", json.getJSONArray("bounds").toString());
        assertTrue(json.getBoolean("bounded"));
        assertEquals("[0,0]", json.getJSONArray("gapPixels").toString());
        assertFalse(json.getBoolean("shaking"));
        follow.unload();
    }
}
