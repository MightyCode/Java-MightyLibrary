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
 * the debug views); a view moved by a window pixel keeps the cut stuck to the wall; their images follow the window.
 */
@MightySceneTest(config = FineSurfaceGLTest.Config.class)
class FineSurfaceLightGLTest {
    private static final int WIDTH = 480, HEIGHT = 270, LEFT = 20, TOP = 30, FACTOR = 2;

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

    private static void assertSameImage(CapturedImage expected, CapturedImage actual, int moveX) {
        for (int y = TOP; y < TOP + HEIGHT * FACTOR; ++y) {
            for (int x = LEFT; x < LEFT + WIDTH * FACTOR - moveX; ++x) {
                if (rgb(expected, x + moveX, y) != rgb(actual, x, y))
                    fail(x + "," + y + ": " + Integer.toHexString(rgb(actual, x, y)) + " instead of "
                            + Integer.toHexString(rgb(expected, x + moveX, y)));
            }
        }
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
        assertEquals(WIDTH, scene.lighting.imageWidth(), "the light in virtual pixels");
        assertEquals(WIDTH * FACTOR, scene.cutout.getImage().getWidth(), "the cutout in pixels of the surface");
        assertSameImage(virtual, fine, 0);
    }

    @Test
    void theDebugViewsCoverTheView(SceneRunner runner) {
        LitScene scene = start(runner);
        scene.cutout.setShowImage(true);
        assertSameImage(capture(runner, scene, ESurfaceResolution.VIRTUAL),
                capture(runner, scene, ESurfaceResolution.WINDOW), 0);
        scene.cutout.setShowImage(false);
        scene.lighting.setShowOcclusion(true);
        assertSameImage(capture(runner, scene, ESurfaceResolution.VIRTUAL),
                capture(runner, scene, ESurfaceResolution.WINDOW), 0);
    }

    // Half a virtual pixel: the wall and its hole move together
    @Test
    void theCutStaysStuckToTheWall(SceneRunner runner) {
        LitScene scene = start(runner);
        scene.lighting.setEnabled(false);
        CapturedImage atRest = capture(runner, scene, ESurfaceResolution.WINDOW);
        scene.camera2D().setPos(0.5f, 0f);
        assertSameImage(atRest, runner.capture(), 1);
    }

    // The frame of the change itself: the images were drawn for the surface before it
    @Test
    void theImagesDrawnBeforeTheSurfaceAreRightAtTheFrameOfItsChange(SceneRunner runner) {
        LitScene scene = start(runner);
        CapturedImage settled = capture(runner, scene, ESurfaceResolution.WINDOW);
        scene.renderFirst = true;
        for (ESurfaceResolution resolution : ESurfaceResolution.values()) {
            scene.context().setSurfaceResolution(resolution);
            assertSameImage(settled, runner.capture(), 0);
        }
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
        assertEquals(WIDTH / 2, scene.lighting.imageWidth());
        assertEquals(WIDTH * FACTOR, scene.cutout.getImage().getWidth());
        assertSameImage(virtual, fine, 0);

        setVirtualSize(scene, WIDTH, HEIGHT);
        runner.frames(2);
        assertSameImage(first, runner.capture(), 0);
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
            assertEquals(WIDTH, scene.lighting.imageWidth());
        }
        scene.context().setDisplay(scene.context().getDisplay().setWindowedSize(1000, 600));
        runner.frames(2);
        assertSameImage(first, runner.capture(), 0);
        assertEquals(before, runner.leakSnapshot());
    }
}
