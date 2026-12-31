package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The camera of the light image under a finer surface: a place of the world is drawn at the pixel of the image that the
// pixel of the surface showing it reads (utils/light2D.glsl), and stays on it while the view moves
class LightImageCameraTest {
    // Moved by whole pixels of the surface: right by the first, down by the second
    private static Camera2D camera(int index, int scale, int right, int down) {
        float zoom = index % 2 == 0 ? 1f : 1.5f;
        Camera2D camera = OcclusionRectTest.camera(zoom, index < 2 ? 0f : 0.7f);
        float step = 1f / (16f * zoom * scale);
        camera.setPos(3f + right * step, 2f + down * step);
        if (index % 3 == 2)
            camera.invertView();
        return camera;
    }

    @Test
    void aPlaceIsDrawnWhereItsPixelReads() {
        for (int scale : new int[]{2, 3, 5}) {
            for (int index = 0; index < 6; ++index) {
                for (int step = 0; step <= scale; ++step)
                    assertReadWhereDrawn(camera(index, scale, step, 2 * step), scale,
                            "scale " + scale + ", camera " + index + ", step " + step);
            }
        }
    }

    // At the center of pixels of the surface: gl_FragCoord, y up
    private static void assertReadWhereDrawn(Camera2D camera, int scale, String name) {
        LightGrid grid = LightGridTest.grid(camera, scale);
        LightImageCamera image = new LightImageCamera();
        image.show(camera, grid);
        Vector2f world = new Vector2f(), texel = new Vector2f();
        for (int x = 0; x < OcclusionRectTest.WIDTH * scale; x += 97) {
            for (int y = 0; y < OcclusionRectTest.HEIGHT * scale; y += 61) {
                camera.screenToWorld((x + 0.5f) / scale, OcclusionRectTest.HEIGHT - (y + 0.5f) / scale, world);
                image.toTexel(world.x, world.y, texel);
                assertEquals((x + grid.readOffset().x) / scale, (int) Math.floor(texel.x), name);
                assertEquals((y + grid.readOffset().y) / scale, (int) Math.floor(texel.y), name);
            }
        }
    }

    // Its place in the image changes by whole pixels only
    @Test
    void aPlaceKeepsItsPartOfAPixelWhileTheViewMoves() {
        for (int index = 0; index < 6; ++index) {
            LightImageCamera image = new LightImageCamera();
            Vector2f first = null;
            for (int step = 0; step <= 6; ++step) {
                Camera2D camera = camera(index, 3, step, -step);
                image.show(camera, LightGridTest.grid(camera, 3));
                Vector2f texel = image.toTexel(7.3f, 5.1f, new Vector2f());
                if (first == null)
                    first = texel;
                assertEquals(Math.rint(texel.x - first.x), texel.x - first.x, 0.01, "camera " + index);
                assertEquals(Math.rint(texel.y - first.y), texel.y - first.y, 0.01, "camera " + index);
            }
        }
    }

    // The occlusion image around it: whole pixels away
    @Test
    void theOcclusionIsOnThePixelsOfTheImage() {
        Camera2D camera = camera(1, 2, 1, 1);
        LightGrid grid = LightGridTest.grid(camera, 2);
        LightImageCamera image = new LightImageCamera();
        image.show(camera, grid);
        OcclusionRect rect = new OcclusionRect();
        rect.viewOf(image, grid.width(), grid.height());
        Vector2f corner = image.screenToWorld(0, 0, new Vector2f());
        rect.include(corner.x - 4, corner.y - 2, corner.x + 1, corner.y + 2);
        rect.finish(4096);
        assertTrue(rect.x() < 0 && rect.y() < 0);
        OcclusionCamera occlusion = new OcclusionCamera();
        occlusion.show(image, rect);
        for (float x = -3; x < 40; x += 4.7f) {
            Vector2f inImage = image.worldToScreen(x, x * 0.4f, new Vector2f());
            Vector2f inOcclusion = occlusion.worldToScreen(x, x * 0.4f, new Vector2f());
            assertEquals(inImage.x - rect.x(), inOcclusion.x, 0.01f);
            assertEquals(inImage.y - rect.y(), inOcclusion.y, 0.01f);
        }
    }
}
