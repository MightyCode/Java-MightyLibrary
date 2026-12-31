package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.Cutout2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.AmbientLightZone2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.OccluderGrids;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.ESurfaceResolution;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The 2D lighting and the cutout on a surface as fine as the window (a factor 2, FineSurfaceGLTest): at rest, the image
 * of the virtual surface, pixel for pixel (a light with a shadow, an ambient zone, the dither, a wall cut by a circle,
 * the debug views); a view moved by a window pixel keeps the cut and the light stuck to the wall, whatever its zoom and
 * its rotation; their images follow the window.
 */
@MightySceneTest(config = FineSurfaceGLTest.Config.class)
class FineSurfaceLightGLTest {
    private static final int WIDTH = 480, HEIGHT = 270, LEFT = 20, TOP = 30, FACTOR = 2;
    // Levels of a channel: once the view moved by a whole pixel, the light of a place is computed at another pixel of
    // its image
    private static final int TOLERANCE = 1;

    public static final class LitScene extends Scene {
        Lighting2D lighting;
        Cutout2D cutout;
        RectangleRenderer wall;
        // The images drawn by the scene before its surface follows the window
        boolean renderFirst;

        @Override
        public void launch(String[] args) {
            setClearColor(0.4f, 0.5f, 0.6f, 1f);
            wall = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
            wall.setColorMode(new Color4f(0.8f, 0.6f, 0.4f, 1f));
            wall.setSizePix(200, 120);
            wall.setPosition(new Vector2f(100, 60));
            wall.setCutout(ECutoutSide.OUTSIDE);

            cutout = enableCutout2D().setSet(new CutoutSet2D(1f));
            cutout.set().add(new CutoutZone2D(CutoutShapes.circle(30)).setPosition(180, 110));

            lighting = enableLighting2D().setAmbient(new Color4f(0.3f, 0.3f, 0.35f, 1f)).setDither(true);
            PointLight2D light = new PointLight2D(220f, 220f);
            light.setShadows(true).setPosition(240f, 140f);
            lighting.add(light);
            lighting.addOccluderGrid(OccluderGrids.of(
                    new ArrayArcadeGrid(30, 17, 16).fill(17, 6, 2, 3, EArcadeCell.SOLID), 1f));
            lighting.addAmbientZone(new AmbientLightZone2D(90f, 70f).setPosition(400f, 80f)
                    .setColor(new Color4f(0.8f, 0.4f, 0.4f, 1f)));
        }

        @Override
        public void display() {
            if (renderFirst) {
                cutout.render();
                lighting.render();
            }
            setVirtualScene();
            clear();
            wall.display();
            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            super.unload();
            wall.unload();
        }
    }

    // The settings of the window are those of the engine, kept by the other tests of the class
    private WindowContext changed;

    @AfterEach
    void restore() {
        if (changed == null)
            return;
        changed.setSurfaceResolution(ESurfaceResolution.WINDOW);
        changed.getWindow().setVirtualSize(WIDTH, HEIGHT);
        changed.setDisplay(changed.getDisplay().setWindowedSize(1000, 600));
    }

    private LitScene start(SceneRunner runner) {
        runner.start(LitScene::new).untilLoaded();
        runner.frames(3);
        LitScene scene = (LitScene) runner.scene();
        changed = scene.context();
        return scene;
    }

    private static int rgb(CapturedImage image, int x, int y) {
        return image.rgb(x, y) & 0xFFFFFF;
    }

    private static void assertSameImage(CapturedImage expected, CapturedImage actual) {
        assertMovedImage(expected, actual, 0, 0, FACTOR, 0);
    }

    // The image of a view moved right and down by these window pixels: the one expected, moved left and up; each
    // channel at most this many levels away
    private static void assertMovedImage(CapturedImage expected, CapturedImage actual, int moveX, int moveY, int factor,
                                         int tolerance) {
        int left = (expected.width() - WIDTH * factor) / 2, top = (expected.height() - HEIGHT * factor) / 2;
        for (int y = top; y < top + HEIGHT * factor - moveY; ++y) {
            for (int x = left; x < left + WIDTH * factor - moveX; ++x) {
                int wanted = rgb(expected, x + moveX, y + moveY), found = rgb(actual, x, y);
                if (wanted != found && distance(wanted, found) > tolerance)
                    fail(x + "," + y + ": " + Integer.toHexString(found) + " instead of "
                            + Integer.toHexString(wanted));
            }
        }
    }

    // The largest difference of a channel
    private static int distance(int color, int other) {
        int most = 0;
        for (int shift = 0; shift <= 16; shift += 8)
            most = Math.max(most, Math.abs(((color >> shift) & 0xFF) - ((other >> shift) & 0xFF)));
        return most;
    }

    private static CapturedImage capture(SceneRunner runner, LitScene scene, ESurfaceResolution resolution) {
        scene.context().setSurfaceResolution(resolution);
        runner.frames(2);
        return runner.capture();
    }

    @Test
    void theImageAtRestIsThatOfTheVirtualSurface(SceneRunner runner) {
        LitScene scene = start(runner);
        CapturedImage virtual = capture(runner, scene, ESurfaceResolution.VIRTUAL);
        // The scene shows what it should compare: the light on the wall, its shadow, the hole in the wall, the zone
        int background = rgb(virtual, LEFT + 2, TOP + 2);
        assertNotEquals(background, rgb(virtual, LEFT + 400 * FACTOR, TOP + 80 * FACTOR), "the ambient zone");
        assertNotEquals(rgb(virtual, LEFT + 180 * FACTOR, TOP + 110 * FACTOR),
                rgb(virtual, LEFT + 120 * FACTOR, TOP + 110 * FACTOR), "the hole of the wall");
        assertNotEquals(rgb(virtual, LEFT + 180 * FACTOR, TOP + 200 * FACTOR),
                rgb(virtual, LEFT + 325 * FACTOR, TOP + 110 * FACTOR), "the shadow");

        CapturedImage fine = capture(runner, scene, ESurfaceResolution.WINDOW);
        assertEquals(WIDTH + 2, scene.lighting.imageWidth(), "the light in virtual pixels, and its margin");
        assertEquals(HEIGHT + 2, scene.lighting.imageHeight());
        assertEquals(WIDTH * FACTOR, scene.cutout.getImage().getWidth(), "the cutout in pixels of the surface");
        assertSameImage(virtual, fine);
    }

    @Test
    void theDebugViewsCoverTheView(SceneRunner runner) {
        LitScene scene = start(runner);
        scene.cutout.setShowImage(true);
        assertSameImage(capture(runner, scene, ESurfaceResolution.VIRTUAL),
                capture(runner, scene, ESurfaceResolution.WINDOW));
        scene.cutout.setShowImage(false);
        scene.lighting.setShowOcclusion(true);
        assertSameImage(capture(runner, scene, ESurfaceResolution.VIRTUAL),
                capture(runner, scene, ESurfaceResolution.WINDOW));
    }

    // Half a virtual pixel: the wall and its hole move together
    @Test
    void theCutStaysStuckToTheWall(SceneRunner runner) {
        LitScene scene = start(runner);
        scene.lighting.setEnabled(false);
        CapturedImage atRest = capture(runner, scene, ESurfaceResolution.WINDOW);
        scene.camera2D().setPos(0.5f, 0f);
        assertMovedImage(atRest, runner.capture(), 1, 0, FACTOR, 0);
    }

    // The light keeps its blocks of virtual pixels, stuck to the world: the wall, its hole, the light, its shadow and
    // the zone move together, by one window pixel
    @Test
    void theLightStaysStuckToTheWorld(SceneRunner runner) {
        LitScene scene = start(runner);
        // The dither is on the grid of the view
        scene.lighting.setDither(false);
        CapturedImage atRest = capture(runner, scene, ESurfaceResolution.WINDOW);
        scene.camera2D().setPos(0.5f, 0f);
        assertMovedImage(atRest, runner.capture(), 1, 0, FACTOR, 0);
        scene.camera2D().setPos(0f, 0.5f);
        assertMovedImage(atRest, runner.capture(), 0, 1, FACTOR, 0);
    }

    // A whole virtual pixel, a window pixel at a time, from a place of the world; right, then down
    private static void assertStuckToTheWorld(SceneRunner runner, LitScene scene, int factor, float x, float y) {
        float step = 1f / (scene.camera2D().getZoomLevelX() * factor);
        for (int axis = 0; axis < 2; ++axis) {
            scene.camera2D().setPos(x, y);
            CapturedImage atRest = runner.capture();
            for (int i = 1; i <= factor; ++i) {
                int right = axis == 0 ? i : 0, down = axis == 0 ? 0 : i;
                scene.camera2D().setPos(x + right * step, y + down * step);
                assertMovedImage(atRest, runner.capture(), right, down, factor, TOLERANCE);
            }
        }
    }

    @Test
    void theLightStaysStuckToTheWorldWhateverTheZoomAndTheRotation(SceneRunner runner) {
        LitScene scene = start(runner);
        scene.lighting.setDither(false);
        assertStuckToTheWorld(runner, scene, FACTOR, 0f, 0f);
        scene.camera2D().setZoomLevel(2f);
        assertStuckToTheWorld(runner, scene, FACTOR, 120f, 70f);
        scene.camera2D().setZoomLevel(1.5f);
        assertStuckToTheWorld(runner, scene, FACTOR, 80f, 40f);
        scene.camera2D().setZoomLevel(1f);
        scene.camera2D().setRotation(0.3f);
        assertStuckToTheWorld(runner, scene, FACTOR, -40f, 40f);
    }

    @Test
    void theLightStaysStuckToTheWorldWithThreePixelsOfTheWindowPerPixel(SceneRunner runner) {
        LitScene scene = start(runner);
        scene.lighting.setDither(false);
        scene.context().setDisplay(scene.context().getDisplay().setWindowedSize(WIDTH * 3, HEIGHT * 3));
        runner.frames(2);
        assertEquals(WIDTH + 2, scene.lighting.imageWidth());
        assertStuckToTheWorld(runner, scene, 3, 0f, 0f);
        scene.camera2D().setZoomLevel(1.5f);
        assertStuckToTheWorld(runner, scene, 3, 80f, 40f);
    }

    // The occlusion image over the surface, at the place of the occluders
    @Test
    void theDebugViewOfTheOcclusionMovesWithTheWorld(SceneRunner runner) {
        LitScene scene = start(runner);
        scene.lighting.setDither(false).setShowOcclusion(true);
        CapturedImage atRest = capture(runner, scene, ESurfaceResolution.WINDOW);
        scene.lighting.setShowOcclusion(false);
        assertNotEquals(rgb(atRest, LEFT + 280 * FACTOR, TOP + 110 * FACTOR),
                rgb(runner.capture(), LEFT + 280 * FACTOR, TOP + 110 * FACTOR), "red over the occluders");
        scene.lighting.setShowOcclusion(true);
        assertStuckToTheWorld(runner, scene, FACTOR, 0f, 0f);
    }

    // The frame of the change itself: the images were drawn for the surface before it
    @Test
    void theImagesDrawnBeforeTheSurfaceAreRightAtTheFrameOfItsChange(SceneRunner runner) {
        LitScene scene = start(runner);
        CapturedImage settled = capture(runner, scene, ESurfaceResolution.WINDOW);
        scene.renderFirst = true;
        for (ESurfaceResolution resolution : ESurfaceResolution.values()) {
            scene.context().setSurfaceResolution(resolution);
            assertSameImage(settled, runner.capture());
        }

        // Between two virtual pixels
        scene.camera2D().setPos(0.5f, 0.5f);
        settled = capture(runner, scene, ESurfaceResolution.WINDOW);
        capture(runner, scene, ESurfaceResolution.VIRTUAL);
        scene.context().setSurfaceResolution(ESurfaceResolution.WINDOW);
        assertSameImage(settled, runner.capture());
    }

    // The cameras of the view keep their projection until told, as the game that changes the size does
    private static void setVirtualSize(LitScene scene, int width, int height) {
        scene.context().getWindow().setVirtualSize(width, height);
        scene.camera2D().updateProjection();
        scene.screenCamera2D().updateProjection();
    }

    // 240 x 135 in the same window: a factor 4, the light, its ambient zones and the cutout made again
    @Test
    void theImagesFollowTheVirtualSizeWithoutLeak(SceneRunner runner) {
        LitScene scene = start(runner);
        CapturedImage first = capture(runner, scene, ESurfaceResolution.WINDOW);
        Map<String, Integer> before = runner.leakSnapshot();

        setVirtualSize(scene, WIDTH / 2, HEIGHT / 2);
        CapturedImage virtual = capture(runner, scene, ESurfaceResolution.VIRTUAL);
        assertEquals(WIDTH / 2, scene.lighting.imageWidth());
        assertEquals(WIDTH / 2, scene.cutout.getImage().getWidth());
        CapturedImage fine = capture(runner, scene, ESurfaceResolution.WINDOW);
        assertEquals(WIDTH / 2 + 2, scene.lighting.imageWidth());
        assertEquals(WIDTH * FACTOR, scene.cutout.getImage().getWidth());
        assertSameImage(virtual, fine);

        setVirtualSize(scene, WIDTH, HEIGHT);
        runner.frames(2);
        assertSameImage(first, runner.capture());
        assertEquals(before, runner.leakSnapshot());
    }

    @Test
    void theImagesFollowTheWindowWithoutLeak(SceneRunner runner) {
        LitScene scene = start(runner);
        scene.cutout.setShowImage(true);
        CapturedImage first = capture(runner, scene, ESurfaceResolution.WINDOW);
        Map<String, Integer> before = runner.leakSnapshot();
        for (int factor = 1; factor <= 3; ++factor) {
            scene.context().setDisplay(scene.context().getDisplay().setWindowedSize(WIDTH * factor, HEIGHT * factor));
            runner.frames(2);
            assertEquals(WIDTH * factor, scene.cutout.getImage().getWidth());
            assertEquals(factor == 1 ? WIDTH : WIDTH + 2, scene.lighting.imageWidth());
        }
        scene.context().setDisplay(scene.context().getDisplay().setWindowedSize(1000, 600));
        runner.frames(2);
        assertSameImage(first, runner.capture());
        assertEquals(before, runner.leakSnapshot());
    }
}
