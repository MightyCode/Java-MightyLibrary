package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.game.TileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer.Renderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.AnimationData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.resources.animation.FrameData;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.texture.Texture;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.test.BatchPictures.*;
import static org.junit.jupiter.api.Assertions.*;

// Sizes in image pixels divided by the pixels per unit of the texture when it declares them ("pixelsPerUnit" of
// textures.json), else of the camera of the renderer: one image pixel is one virtual pixel at zoom 1 under any camera,
// and a picture drawn at twice the resolution with twice the pixels per unit has the same size
@MightySceneTest(config = TextureRegionsGLTest.Config.class, sources = "src/test/resources/world-units")
class PixelsPerUnitGLTest {
    // Low: 16 x 16 pixels without declared value (the camera: 16); high: the same picture at 32 x 32, 32 per unit
    private static final String LOW = "unitsLow", HIGH = "unitsHigh";
    private static final int SCALE = 4;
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

    // A sprite, an animation (frame and hot point) and the tiles of a map: the high resolution picture at 32 pixels
    // per unit is the low resolution one under a camera of 16 pixels per unit, in each mode of the batch
    @Test
    void aHighResolutionPictureAt32PixelsPerUnitIsTheLowResolutionOne(SceneRunner runner) {
        inScene(runner, scene -> {
            runner.engine().loadUntilDone();
            AnimationData lowFrames = frames(LOW, 16, 4);
            AnimationData highFrames = frames(HIGH, 32, 8);
            try (Views.Scope ignored = Views.enter(scene)) {
                Views.engine().resources().addPreLoadedResource(lowFrames);
                Views.engine().resources().addPreLoadedResource(highFrames);
            }
            runner.engine().loadUntilDone();

            List<Renderer> low, high;
            try (Views.Scope ignored = Views.enter(scene)) {
                Camera2D units = scene.camera2D().copy();
                units.setPixelsPerUnit(16);
                low = draws(scene, units, LOW, lowFrames);
                high = draws(scene, units, HIGH, highFrames);

                Texture highTexture = new Texture(HIGH);
                assertEquals(32f, highTexture.getPixelsPerUnit());
                assertEquals(0f, new Texture(LOW).getPixelsPerUnit());
                // 32 pixels at 32 per unit, 16 pixels under the camera of 16: one unit each
                RectangleRenderer highSprite = (RectangleRenderer) high.get(0);
                RectangleRenderer lowSprite = (RectangleRenderer) low.get(0);
                assertEquals(SCALE, highSprite.scale().x);
                assertEquals(SCALE, lowSprite.scale().x);
            }
            runner.frames(3);

            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                Engine engine = Views.engine();
                try {
                    for (EBatch2DMode mode : EBatch2DMode.values()) {
                        engine.setBatch2DMode(mode);
                        CapturedDrawing expected = capture.draw(() -> low.forEach(Renderer::display));
                        assertTrue(expected.drawnPixels() > 3 * 64 * 64 / 2, mode + ", drawn: " + expected.drawnPixels());
                        capture.assertSame(expected, capture.draw(() -> high.forEach(Renderer::display)), SAME,
                                mode + ": 32 pixels per unit");
                    }
                } finally {
                    low.forEach(Renderer::unload);
                    high.forEach(Renderer::unload);
                    Views.engine().resources().deleteResource(lowFrames);
                    Views.engine().resources().deleteResource(highFrames);
                }
            }
        });
    }

    // The first frame after init, without setScale nor frame change: sized by the texture of the animation already
    @Test
    void theFirstFrameAfterInitIsSizedByTheTextureOfTheAnimation(SceneRunner runner) {
        inScene(runner, scene -> {
            runner.engine().loadUntilDone();
            AnimationData highFrames = frames(HIGH, 32, 8);
            try (Views.Scope ignored = Views.enter(scene)) {
                Views.engine().resources().addPreLoadedResource(highFrames);
            }
            runner.engine().loadUntilDone();

            try (Views.Scope ignored = Views.enter(scene)) {
                Camera2D units = scene.camera2D().copy();
                units.setPixelsPerUnit(16);
                Animator animator = new Animator();
                animator.addAndInitAnimation("frame", highFrames, true);
                Animation2DRenderer animation = new Animation2DRenderer(EngineResources.TEXTURE_2D);
                animation.setReferenceCamera(units);
                try {
                    animation.init(animator);
                    // 32 pixels at 32 per unit: one unit, not two (the camera)
                    assertEquals(1f, animation.scale().x, 1e-6f);
                    assertEquals(1f, animation.scale().y, 1e-6f);
                } finally {
                    animation.unload();
                    Views.engine().resources().deleteResource(highFrames);
                }
            }
        });
    }

    // At the same places: a sprite of the whole texture, an animation of one frame (the whole texture, a hot point at
    // a quarter of it), the 2 x 2 tiles of a map that cut the texture, each scaled by 4
    private static List<Renderer> draws(Scene scene, Camera2D camera, String texture, AnimationData frames) {
        List<Renderer> renderers = new ArrayList<>();

        RectangleRenderer sprite = new RectangleRenderer(EngineResources.TEXTURE_2D);
        sprite.setReferenceCamera(camera);
        sprite.setMainTextureChannel(texture);
        sprite.setSizePix(SCALE * sprite.material().getMainTexture().getWidth(),
                SCALE * sprite.material().getMainTexture().getHeight());
        sprite.setPosition(new Vector2f(1, 1));
        renderers.add(sprite);

        Animator animator = new Animator();
        animator.addAndInitAnimation("frame", frames, true);
        Animation2DRenderer animation = new Animation2DRenderer(EngineResources.TEXTURE_2D);
        animation.setReferenceCamera(camera);
        animation.init(animator);
        animation.setScale(new Vector2f(SCALE, SCALE));
        animation.setPosition(new Vector2f(8, 2));
        renderers.add(animation);

        TileMapRenderer tiles = new TileMapRenderer(EngineResources.TEXTURE_2D, false, "Background");
        tiles.setReferenceCamera(camera);
        tiles.setTilemap(Views.engine().resources().getResource(TileMap.class, texture));
        tiles.setScale(new Vector3f(SCALE, SCALE, 1));
        tiles.setPosition(new Vector3f(12, 1, 0));
        renderers.add(tiles);

        return renderers;
    }

    // One frame: the whole texture of the given size, its hot point at hot pixels from its top left corner
    private static AnimationData frames(String texture, int size, int hot) {
        FrameData frame = new FrameData();
        frame.init("0,0," + size + "," + size + "," + hot + "," + hot + ",1", "test", 1);
        AnimationData data = new AnimationData("units-" + texture, null).setTexture(texture)
                .setFramesData(new FrameData[]{frame});
        data.setPreloaded();
        return data;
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
