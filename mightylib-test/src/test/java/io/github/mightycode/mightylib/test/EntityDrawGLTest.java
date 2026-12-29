package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.graphics.game.SlicedTileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import io.github.mightycode.mightylib.test.BatchPictures.Capture;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The entities drawn by their world: by layer then depth, and between the slices of a map (the map of
 * TileMapSlicesGLTest: Back, an object layer at index 1, then Front): an entity of layer 1 drawn by the world gives the
 * picture of its renderer drawn by hand between the two slices, in each mode of the 2D batch; a sprite placed at the
 * pixel of a camera that rounds its view.
 */
@MightySceneTest(config = TileMapSlicesGLTest.Config.class, sources = "src/test/resources/tile-maps")
class EntityDrawGLTest {
    private static final int SCALE = 16, LEFT = 16, TOP = 16;

    private static RectangleRenderer rectangle(Color4f color, float width, float height) {
        RectangleRenderer renderer = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        renderer.setReferenceDirection(EDirection.LeftUp);
        renderer.setColorMode(color);
        renderer.setSizePix(width, height);
        return renderer;
    }

    private static Entity entity(RectangleRenderer renderer, float x, float y, int layer, float depth) {
        Entity entity = new Entity().setBox(x, y, 1, 1);
        entity.setLayer(layer).setDepth(depth);
        entity.add(new SpriteComponent(renderer));
        return entity;
    }

    private static void assertSamePicture(CapturedImage expected, CapturedImage actual, String what) {
        for (int y = 0; y < expected.height(); ++y)
            for (int x = 0; x < expected.width(); ++x)
                assertEquals(expected.rgb(x, y), actual.rgb(x, y), what + ": pixel " + x + ", " + y);
    }

    @Test
    void anEntityBetweenTwoSlicesIsDrawnLikeByHand(SceneRunner runner) {
        inScene(runner, scene -> {
            runner.engine().loadUntilDone();
            SlicedTileMapRenderer slices = new SlicedTileMapRenderer(EngineResources.TEXTURE_2D, true);
            EntityWorld world = new EntityWorld();
            RectangleRenderer byHand;
            TileMap map;
            try (Views.Scope ignored = Views.enter(scene)) {
                byHand = rectangle(new Color4f(0, 1, 0, 1), 2 * SCALE, SCALE);
                map = Views.engine().resources().getResource(TileMap.class, "slices");
                slices.setTileMap(new TileMapInstance(map));
                slices.setScale(new Vector3f(SCALE, SCALE, 1));
                slices.setPosition(new Vector3f(LEFT, TOP, 0));
                byHand.setPosition(new Vector2f(LEFT + SCALE, TOP));
                world.add(entity(rectangle(new Color4f(0, 1, 0, 1), 2 * SCALE, SCALE), LEFT + SCALE, TOP, 1, 0));
            }
            try {
                runner.frames(5);
                try (Views.Scope ignored = Views.enter(scene)) {
                    Capture capture = new Capture(runner);
                    for (EBatch2DMode mode : EBatch2DMode.values()) {
                        Views.engine().setBatch2DMode(mode);
                        CapturedImage expected = capture.draw(() -> {
                            slices.display(0);
                            byHand.display();
                            slices.display(1);
                        }).image();
                        CapturedImage actual = capture.draw(() -> world.draw(slices)).image();
                        assertSamePicture(expected, actual, mode.toString());
                    }
                }
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    world.clear();
                    byHand.unload();
                    slices.unload();
                }
            }
        });
    }

    @Test
    void drawnByLayerThenDepth(SceneRunner runner) {
        inScene(runner, scene -> {
            EntityWorld world = new EntityWorld();
            try (Views.Scope ignored = Views.enter(scene)) {
                // Added in the reverse of their drawing order, all at the same place
                world.add(entity(rectangle(new Color4f(0, 0, 1, 1), 20, 20), 10, 10, 2, 0));
                world.add(entity(rectangle(new Color4f(0, 1, 0, 1), 20, 20), 10, 10, 1, 3));
                world.add(entity(rectangle(new Color4f(1, 0, 0, 1), 30, 30), 10, 10, 1, 1));
            }
            try {
                runner.frames(2);
                try (Views.Scope ignored = Views.enter(scene)) {
                    Capture capture = new Capture(runner);
                    for (EBatch2DMode mode : EBatch2DMode.values()) {
                        Views.engine().setBatch2DMode(mode);
                        CapturedImage picture = capture.draw(world::draw).image();
                        assertEquals(0x0000FF, picture.rgb(15, 15) & 0xFFFFFF, mode + ": the highest layer on top");
                        assertEquals(0xFF0000, picture.rgb(35, 35) & 0xFFFFFF, mode + ": the lowest depth under");
                    }
                    world.entities().get(0).setLayer(0);
                    CapturedImage picture = capture.draw(world::draw).image();
                    assertEquals(0x00FF00, picture.rgb(15, 15) & 0xFFFFFF, "the layer changed: sorted again");
                }
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    world.clear();
                }
            }
        });
    }

    // The drawn place of a sprite is rounded to the virtual pixel of its camera when the camera rounds its view
    @Test
    void aSpriteIsRoundedToThePixelOfACameraThatRounds(SceneRunner runner) {
        inScene(runner, scene -> {
            EntityWorld world = new EntityWorld();
            RectangleRenderer renderer;
            try (Views.Scope ignored = Views.enter(scene)) {
                renderer = rectangle(new Color4f(1, 1, 1, 1), 4, 4);
                world.add(entity(renderer, 10.4f, 20.6f, 0, 0));
            }
            try (Views.Scope ignored = Views.enter(scene)) {
                EPixelSnap before = scene.camera2D().getPixelSnap();
                try {
                    scene.camera2D().setPixelSnap(EPixelSnap.ON);
                    world.draw();
                    assertEquals(10f, renderer.position().x, "rounded to the pixel of the view");
                    assertEquals(21f, renderer.position().y);

                    scene.camera2D().setPixelSnap(EPixelSnap.OFF);
                    world.draw();
                    assertEquals(10.4f, renderer.position().x, 1e-5f, "a camera that does not round");
                } finally {
                    scene.camera2D().setPixelSnap(before);
                    world.clear();
                }
            }
        });
    }
}
