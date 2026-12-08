package io.github.mightycode.mightylib.scenes.camera;

import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.main.WindowInfoTestAccess;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The rounding of the position of a 2D camera to the virtual pixel: in the view only, at a step of
// 1 / (pixels per unit x zoom), AUTO following the scale mode of the window, the rotation never rounded
class Camera2DPixelSnapTest {
    private static final float EPSILON = 1e-4f;

    // The translation of the view in virtual pixels
    private static float pixelsX(Camera2D camera) {
        return camera.getViewMatrix().m30() * camera.getPixelsPerUnit();
    }

    private static float pixelsY(Camera2D camera) {
        return camera.getViewMatrix().m31() * camera.getPixelsPerUnit();
    }

    private static void assertWhole(float value) {
        assertEquals(Math.round(value), value, EPSILON, "a whole number of pixels: " + value);
    }

    @Test
    void theViewIsRoundedToTheVirtualPixelAndThePositionStays() {
        Camera2D camera = new Camera2D(WindowInfoTestAccess.create(480, 270), new Vector2f());
        camera.setPixelsPerUnit(16);
        camera.setPixelSnap(EPixelSnap.ON);
        camera.setPos(new Vector2f(1.03f, 2.49f));

        // 1.03 x 16 = 16.48 -> 16 pixels; 2.49 x 16 = 39.84 -> 40 pixels
        assertEquals(-16f, pixelsX(camera), EPSILON);
        assertEquals(-40f, pixelsY(camera), EPSILON);
        assertEquals(1.03f, camera.getCamPosRef().x, EPSILON);
        assertEquals(2.49f, camera.getCamPosRef().y, EPSILON);
    }

    @Test
    void theStepFollowsTheZoom() {
        Camera2D camera = new Camera2D(WindowInfoTestAccess.create(480, 270), new Vector2f());
        camera.setPixelsPerUnit(16);
        camera.setPixelSnap(EPixelSnap.ON);
        camera.setZoomReference(new Vector2f(0, 0));
        camera.setZoomLevel(2f);
        camera.setPos(new Vector2f(1.03f, 0.01f));

        // Step of 1/32 unit: 1.03 x 32 = 32.96 -> 33 screen pixels
        assertEquals(-33f, pixelsX(camera), EPSILON);
        assertEquals(0f, pixelsY(camera), EPSILON);

        camera.setZoomLevel(3f);
        for (float x = 0f; x < 2f; x += 0.013f) {
            camera.setX(x);
            assertWhole(pixelsX(camera));
        }
    }

    @Test
    void offAndAFitWindowKeepTheSubPixelPosition() {
        WindowInfo info = WindowInfoTestAccess.create(480, 270);
        Camera2D camera = new Camera2D(info, new Vector2f(0.3f, 0f));

        // AUTO in a FIT window: not rounded
        assertEquals(EPixelSnap.AUTO, camera.getPixelSnap());
        assertEquals(-0.3f, pixelsX(camera), EPSILON);

        // AUTO in an INTEGER window: rounded
        WindowInfoTestAccess.setScaleMode(info, EScaleMode.INTEGER);
        assertEquals(0f, pixelsX(camera), EPSILON);

        camera.setPixelSnap(EPixelSnap.OFF);
        assertEquals(-0.3f, pixelsX(camera), EPSILON);
    }

    @Test
    void theRotationIsNotRounded() {
        Camera2D camera = new Camera2D(WindowInfoTestAccess.create(480, 270), new Vector2f(0.4f, 0f));
        camera.setPixelSnap(EPixelSnap.ON);
        camera.setRotation(0.1f);
        assertEquals(0.1f, camera.getRotation(), EPSILON);

        // The rotation part of the view is the one of 0.1 radian
        Matrix4f view = camera.getViewMatrix();
        assertEquals((float) Math.cos(0.1), view.m00(), EPSILON);
        assertEquals((float) Math.sin(0.1), view.m01(), EPSILON);
        assertWhole(pixelsX(camera));
    }

    @Test
    void theWorldUnderTheMouseIsComputedWithTheRoundedView() {
        Camera2D camera = new Camera2D(WindowInfoTestAccess.create(480, 270), new Vector2f(0.3f, 0f));
        camera.setPixelSnap(EPixelSnap.ON);
        // The drawn view is at 0: the pixel 10 shows the world at 10
        assertEquals(10f, camera.transformPosition(new Vector2f(10f, 0f)).x, EPSILON);
    }

    @Test
    void theCopyKeepsTheRounding() {
        Camera2D camera = new Camera2D(WindowInfoTestAccess.create(480, 270), new Vector2f());
        camera.setPixelSnap(EPixelSnap.OFF);
        assertEquals(EPixelSnap.OFF, camera.copy().getPixelSnap());
    }
}
