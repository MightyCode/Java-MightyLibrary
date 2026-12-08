package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.test.BatchPictures.*;
import static org.junit.jupiter.api.Assertions.*;

// Sizes in image pixels divided by the pixels per unit of the camera of the renderer: one image pixel is one virtual
// pixel at zoom 1 under any camera
@MightySceneTest(config = SceneRunnerTest.Config.class)
class PixelsPerUnitGLTest {
    @Test
    void aTextureSizedInPixelsIsTheSamePictureUnderACameraOf16PixelsPerUnit(SceneRunner runner) {
        inScene(runner, scene -> {
            try (Views.Scope ignored = Views.enter(scene)) {
                Pattern pattern = new Pattern();
                Camera2D pixels = scene.camera2D().copy();
                pixels.setPixelsPerUnit(1);
                Camera2D units = scene.camera2D().copy();
                units.setPixelsPerUnit(16);

                RectangleRenderer toTexturePixels = rectangle(pattern, pixels, new Vector2f(48, 32));
                toTexturePixels.setSizeToTexture();
                RectangleRenderer toTextureUnits = rectangle(pattern, units, new Vector2f(3, 2));
                toTextureUnits.setSizeToTexture();
                RectangleRenderer sizedPixels = rectangle(pattern, pixels, new Vector2f(160, 96));
                sizedPixels.setSizePix(80, 48);
                RectangleRenderer sizedUnits = rectangle(pattern, units, new Vector2f(10, 6));
                sizedUnits.setSizePix(80, 48);
                try {
                    // 64 pixels = 4 units, 80 x 48 pixels = 5 x 3 units
                    assertEquals(4f, toTextureUnits.scale().x);
                    assertEquals(4f, toTextureUnits.scale().y);
                    assertEquals(5f, sizedUnits.scale().x);
                    assertEquals(3f, sizedUnits.scale().y);

                    Capture capture = new Capture(runner);
                    CapturedDrawing expected = capture.draw(() -> {
                        toTexturePixels.display();
                        sizedPixels.display();
                    });
                    assertTrue(expected.drawnPixels() > 64 * 64, "drawn: " + expected.drawnPixels());
                    capture.assertSame(expected, capture.draw(() -> {
                        toTextureUnits.display();
                        sizedUnits.display();
                    }), SAME, "16 pixels per unit");
                } finally {
                    toTexturePixels.unload();
                    toTextureUnits.unload();
                    sizedPixels.unload();
                    sizedUnits.unload();
                    pattern.delete();
                }
            }
        });
    }

    // The camera is given before the size: the size is converted when it is set
    private static RectangleRenderer rectangle(Pattern pattern, Camera2D camera, Vector2f position) {
        RectangleRenderer rectangle = new RectangleRenderer(EngineResources.TEXTURE_2D);
        rectangle.setReferenceCamera(camera);
        rectangle.setMainTextureChannel(pattern);
        rectangle.setPosition(position);
        return rectangle;
    }
}
