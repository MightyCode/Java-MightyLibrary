package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.ESurfaceResolution;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FollowCamera2DComponent;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// A camera without window, as a game checks its camera in a test without GL
class TestCamerasTest {
    private static final float EPSILON = 1e-4f;

    @Test
    void theViewIsTheVirtualSizeInUnits() {
        Camera2D camera = TestCameras.camera2D(480, 270, EScaleMode.INTEGER);
        camera.setPixelsPerUnit(16f);

        assertEquals(30f, camera.getViewWidth(), EPSILON);
        assertEquals(16.875f, camera.getViewHeight(), EPSILON);
        Vector2f center = camera.getViewCenter(new Vector2f());
        assertEquals(15f, center.x, EPSILON);
        assertEquals(8.4375f, center.y, EPSILON);
    }

    @Test
    void theRoundingFollowsTheScaleMode() {
        assertTrue(TestCameras.camera2D(480, 270, EScaleMode.INTEGER).isPixelSnapped());
        assertFalse(TestCameras.camera2D(480, 270, EScaleMode.FIT).isPixelSnapped());
    }

    @Test
    void aViewBetweenTwoPixelsIsRoundedInInteger() {
        Camera2D camera = TestCameras.camera2D(480, 270, EScaleMode.INTEGER);
        camera.setPixelsPerUnit(16f);
        // Two thirds of a pixel: the view is written at the nearest pixel, the position is kept
        camera.setPos(2f / 48f, 0f);

        assertEquals(2f / 48f, camera.getCamPosRef().x, 1e-6f);
        assertEquals(-1f / 16f, camera.getViewMatrix().m30(), 1e-6f);

        // In FIT, the view is where the camera is
        Camera2D fit = TestCameras.camera2D(480, 270, EScaleMode.FIT);
        fit.setPixelsPerUnit(16f);
        fit.setPos(2f / 48f, 0f);
        assertEquals(-2f / 48f, fit.getViewMatrix().m30(), 1e-6f);
    }

    @Test
    void aFineSurfaceRoundsTheViewToTheWindowPixel() {
        Camera2D camera = TestCameras.camera2D(480, 270, EScaleMode.INTEGER, 5, ESurfaceResolution.WINDOW);
        camera.setPixelsPerUnit(16f);
        camera.setPos(2f / 48f, 0f);
        assertEquals(80f, camera.getSurfacePixelsPerUnitX(), EPSILON);
        // 3.33 window pixels
        assertEquals(-3f / 80f, camera.getViewMatrix().m30(), 1e-6f);

        assertEquals(1f, TestCameras.camera2D(480, 270, EScaleMode.INTEGER, 5, ESurfaceResolution.VIRTUAL)
                .getSurfacePixelsPerUnitX(), EPSILON);
    }

    @Test
    void aFollowCameraSticksToItsTarget() {
        Camera2D camera = TestCameras.camera2D(480, 270, EScaleMode.INTEGER);
        camera.setPixelsPerUnit(16f);
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setSmoothing(0f);
        try {
            Vector2f target = new Vector2f(40f, 12f);
            follow.setTarget(target);
            follow.follow(1f / 60f);

            Vector2f center = camera.getViewCenter(new Vector2f());
            assertEquals(40f, center.x, EPSILON);
            assertEquals(12f, center.y, EPSILON);
        } finally {
            follow.unload();
        }
    }

    @Test
    void aLargerWindowKeepsTheVirtualSize() {
        Camera2D camera = TestCameras.camera2D(480, 270, EScaleMode.INTEGER, 5, ESurfaceResolution.WINDOW);

        assertEquals(480f, camera.getViewWidth(), EPSILON);
        assertThrows(IllegalArgumentException.class,
                () -> TestCameras.camera2D(480, 270, EScaleMode.INTEGER, 0, ESurfaceResolution.WINDOW));
    }

    @Test
    void anEmptySizeIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> TestCameras.camera2D(0, 270, EScaleMode.FIT));
        assertThrows(NullPointerException.class, () -> TestCameras.camera2D(480, 270, null));
    }
}
