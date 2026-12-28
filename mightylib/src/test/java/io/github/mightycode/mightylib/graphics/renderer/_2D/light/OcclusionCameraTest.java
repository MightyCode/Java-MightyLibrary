package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The camera of the occlusion image: its screen is the rectangle of the image, for a drawer that chooses what it draws
class OcclusionCameraTest {
    // The image of a light of 5 x 4 units around the left side of the view
    private static OcclusionRect show(OcclusionCamera image, Camera2D camera) {
        OcclusionRect rect = new OcclusionRect();
        rect.viewOf(camera, OcclusionRectTest.WIDTH, OcclusionRectTest.HEIGHT);
        Vector2f corner = camera.screenToWorld(0, OcclusionRectTest.HEIGHT, new Vector2f());
        rect.include(corner.x - 4, corner.y - 2, corner.x + 1, corner.y + 2);
        rect.finish(4096);
        image.show(camera, rect);
        return rect;
    }

    @Test
    void itsScreenIsTheImageWithItsMargins() {
        OcclusionCamera image = new OcclusionCamera();
        OcclusionRect rect = show(image, OcclusionRectTest.camera(1f, 0f));
        assertEquals(-64, rect.x());
        assertEquals(544, rect.width());
        Vector2f point = image.screenToWorld(0, 0, new Vector2f());
        assertEquals(-4f, point.x, 1e-3f);
        assertEquals(0f, point.y, 1e-3f);
        image.screenToWorld(rect.width(), rect.height(), point);
        assertEquals(30f, point.x, 1e-3f);
        assertEquals(19f, point.y, 1e-3f);
        assertEquals(34f, image.getViewWidth(), 1e-3f);
        assertEquals(19f, image.getViewHeight(), 1e-3f);
        assertEquals(13f, image.getViewCenter(point).x, 1e-3f);
        assertEquals(9.5f, point.y, 1e-3f);
    }

    @Test
    void aPointOfTheWorldIsWhereTheCameraOfTheLightingPutsIt() {
        for (int i = 0; i < 4; ++i) {
            Camera2D camera = OcclusionRectTest.camera(i % 2 == 0 ? 1f : 2.5f, i < 2 ? 0f : 0.7f);
            // y up too
            if (i % 2 == 1)
                camera.invertView();
            OcclusionCamera image = new OcclusionCamera();
            OcclusionRect rect = show(image, camera);
            for (float x = -20; x < 40; x += 7) {
                Vector2f expected = camera.worldToScreen(x, x * 0.5f, new Vector2f()).sub(rect.x(), rect.y());
                Vector2f pixel = image.worldToScreen(x, x * 0.5f, new Vector2f());
                assertEquals(expected.x, pixel.x, 0.01f, "camera " + i);
                assertEquals(expected.y, pixel.y, 0.01f, "camera " + i);
                Vector2f world = image.screenToWorld(pixel.x, pixel.y, new Vector2f());
                assertEquals(x, world.x, 0.01f, "camera " + i);
                assertEquals(x * 0.5f, world.y, 0.01f, "camera " + i);
            }
        }
    }

    @Test
    void theCornerOfAViewWithYUpIsItsBottomOne() {
        Camera2D camera = OcclusionRectTest.camera(1f, 0f);
        camera.invertView();
        OcclusionCamera image = new OcclusionCamera();
        OcclusionRect rect = show(image, camera);
        // The bottom left corner of the image, by its place and by its screen
        Vector2f corner = image.screenToWorld(0, rect.height(), new Vector2f());
        assertEquals(corner.x, image.getCamPosRef().x, 1e-3f);
        assertEquals(corner.y, image.getCamPosRef().y, 1e-3f);
    }
}
