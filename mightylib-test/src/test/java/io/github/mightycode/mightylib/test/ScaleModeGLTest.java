package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.debug.DebugLifetimes;
import io.github.mightycode.mightylib.graphics.debug.EDebugSpace;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Matrix4f;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// The image of the virtual scene in a larger window: INTEGER (whole factor, nearest filter, borders of the border
// color), FIT, a change of mode at the next frame, the mouse on the image and on the borders
@MightySceneTest(config = ScaleModeGLTest.Config.class)
class ScaleModeGLTest {
    static final int WINDOW_WIDTH = 1000, WINDOW_HEIGHT = 600;
    static final int VIRTUAL_WIDTH = 480, VIRTUAL_HEIGHT = 270;
    static final int BACKGROUND = 0x336699;
    static final int MARK = 0xCC9933;
    static final int BORDER = 0x204010;
    // The marked virtual pixel, from the top left of the virtual scene
    static final int MARK_X = 10, MARK_Y = 10;

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig()
                    .setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                    .setWindowSize(WINDOW_WIDTH, WINDOW_HEIGHT)
                    .setVirtualSize(VIRTUAL_WIDTH, VIRTUAL_HEIGHT)
                    .setScaleMode(EScaleMode.INTEGER);
        }
    }

    // The background and one virtual pixel of another color, drawn on the virtual scene
    public static class MarkScene extends Scene {
        final Vector2f mouse = new Vector2f();
        boolean mouseInView;

        @Override
        public void launch(String[] args) {
            context().setBorderColor(new Color4f(0x20 / 255f, 0x40 / 255f, 0x10 / 255f, 1f));
        }

        @Override
        public void update() {
            super.update();
            MouseManager mouseManager = context().getMouseManager();
            mouse.set(mouseManager.posX(), mouseManager.posY());
            mouseInView = mouseManager.isInView();
        }

        @Override
        public void display() {
            setVirtualScene();
            setClearColor(0x33, 0x66, 0x99, 1f);
            clear();
            // Scissor from the bottom of the virtual scene
            setScissor(MARK_X, VIRTUAL_HEIGHT - MARK_Y - 1, 1, 1);
            setClearColor(0xCC, 0x99, 0x33, 1f);
            clear();
            clearScissor();
            setAndDisplayRealScene();
        }
    }

    // Debug drawings kept until removed: a horizontal line of 1 pixel on the screen, one in the world, a text of
    // 32 pixels
    public static final class DebugScene extends MarkScene {
        @Override
        public void launch(String[] args) {
            super.launch(args);
            // At 100.25 virtual pixels: 230.5 pixels of the window, the center of the line 230
            debugDraw().line(EDebugSpace.SCREEN, 100, 100.25f, 200, 100.25f, RED, 1, DebugLifetimes.untilRemoved());
            debugDraw().line(EDebugSpace.WORLD, 300, 150.25f, 400, 150.25f, RED, 1, DebugLifetimes.untilRemoved());
            debugDraw().text(EDebugSpace.SCREEN, 300, 30, "HH", GREEN, 32, DebugLifetimes.untilRemoved());
        }
    }

    static final Color4f RED = new Color4f(1f, 0f, 0f, 1f);
    static final Color4f GREEN = new Color4f(0f, 1f, 0f, 1f);

    // The lines of this column of this color
    private static int rowsOf(CapturedImage image, int x, int color, int fromY, int toY) {
        int rows = 0;
        for (int y = fromY; y < toY; ++y) {
            if ((image.rgb(x, y) & 0xFFFFFF) == color)
                ++rows;
        }
        return rows;
    }

    @Test
    void theDebugDrawingsAreDrawnAtTheResolutionOfTheWindow(SceneRunner runner) {
        runner.start(DebugScene::new).untilLoaded();
        runner.frames(3);
        CapturedImage image = runner.capture();

        // One pixel of the window, not a block of 2 x 2: on the screen and in the world
        int screenX = 20 + 2 * 150, worldX = 20 + 2 * 350;
        assertEquals(1, rowsOf(image, screenX, 0xFF0000, 200, 260), "screen line");
        assertEquals(0xFF0000, image.rgb(screenX, 230) & 0xFFFFFF, "screen line at 230");
        assertEquals(1, rowsOf(image, worldX, 0xFF0000, 300, 360), "world line");
        assertEquals(0xFF0000, image.rgb(worldX, 330) & 0xFFFFFF, "world line at 330");

        // The text: its letters at most 32 pixels of the window high (64 if it were scaled with the image)
        int top = Integer.MAX_VALUE, bottom = -1;
        for (int y = 0; y < 300; ++y) {
            for (int x = 600; x < 760; ++x) {
                int rgb = image.rgb(x, y);
                if (((rgb >> 8) & 0xFF) > 200 && ((rgb >> 16) & 0xFF) < 80) {
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y);
                }
            }
        }
        assertTrue(bottom >= 0, "text drawn");
        int height = bottom - top + 1;
        assertTrue(height >= 12 && height <= 32, "text of " + height + " pixels of the window");
    }

    private static void assertColor(int expected, int actual, String where) {
        for (int shift = 0; shift <= 16; shift += 8) {
            if (Math.abs(((expected >> shift) & 0xFF) - ((actual >> shift) & 0xFF)) > 2)
                fail(where + ": " + Integer.toHexString(actual) + " instead of " + Integer.toHexString(expected));
        }
    }

    private static MarkScene start(SceneRunner runner) {
        runner.start(MarkScene::new).untilLoaded();
        return (MarkScene) runner.scene();
    }

    // INTEGER x2: image of 960 x 540 at 20, 30; the marked pixel a block of exactly 2 x 2 window pixels
    private static void assertIntegerImage(CapturedImage image) {
        assertEquals(WINDOW_WIDTH, image.width());
        assertEquals(WINDOW_HEIGHT, image.height());

        assertColor(BORDER, image.rgb(0, 0), "top left border");
        assertColor(BORDER, image.rgb(19, 300), "left border");
        assertColor(BORDER, image.rgb(980, 300), "right border");
        assertColor(BORDER, image.rgb(500, 29), "top border");
        assertColor(BORDER, image.rgb(500, 570), "bottom border");
        assertColor(BACKGROUND, image.rgb(20, 30), "top left of the image");
        assertColor(BACKGROUND, image.rgb(979, 569), "bottom right of the image");

        int blockX = 20 + 2 * MARK_X, blockY = 30 + 2 * MARK_Y;
        for (int y = blockY - 1; y <= blockY + 2; ++y) {
            for (int x = blockX - 1; x <= blockX + 2; ++x) {
                boolean in = x >= blockX && x < blockX + 2 && y >= blockY && y < blockY + 2;
                assertColor(in ? MARK : BACKGROUND, image.rgb(x, y), x + "," + y);
            }
        }
    }

    @Test
    void integerScalesByAWholeFactorWithBordersAndNearestFilter(SceneRunner runner) {
        start(runner);
        assertIntegerImage(runner.capture());

        CommandResult window = runner.execute("window");
        assertTrue(window.isSuccess(), window.getMessage());
        assertEquals("integer", window.getData().getString("scaleMode"));
        assertEquals(2.0, window.getData().getDouble("scaleFactor"), 1e-6);
        assertEquals("[20,30,960,540]", window.getData().getJSONArray("imageRect").toString());
        assertEquals("#204010FF", window.getData().getString("borderColor"));
    }

    @Test
    void fitFillsTheWidthAndAChangeOfModeIsTakenAtTheNextFrame(SceneRunner runner) {
        start(runner);
        CommandResult scale = runner.execute("window scale fit");
        assertTrue(scale.isSuccess(), scale.getMessage());

        // 270 * 1000 / 480 = 562 lines from line 19
        CapturedImage image = runner.capture();
        assertColor(BORDER, image.rgb(500, 18), "top border");
        assertColor(BACKGROUND, image.rgb(500, 19), "first line of the image");
        assertColor(BACKGROUND, image.rgb(0, 300), "left of the image");
        assertColor(BACKGROUND, image.rgb(999, 580), "last line of the image");
        assertColor(BORDER, image.rgb(500, 581), "bottom border");

        // Back to INTEGER: the nearest filter again
        assertTrue(runner.execute("window scale integer").isSuccess());
        assertIntegerImage(runner.capture());
    }

    // The renderers keep the view value of their camera (not Camera.getView()): the scene writes the view of an AUTO
    // camera again before its display when the mode of the window changed, even when it does not move
    @Test
    void theRoundingOfAStillCameraFollowsTheScaleModeInTheMatrixOfTheRenderers(SceneRunner runner) {
        MarkScene scene = start(runner);
        Camera2D camera = scene.camera2D();
        camera.setX(0.3f);
        Matrix4f view = (Matrix4f) camera.getView().getObject();
        assertEquals(0f, view.m30(), 1e-6, "INTEGER: rounded");

        assertTrue(runner.execute("window scale fit").isSuccess());
        runner.frames(1);
        assertEquals(-0.3f, view.m30(), 1e-6, "FIT: not rounded");

        assertTrue(runner.execute("window scale integer").isSuccess());
        runner.frames(1);
        assertEquals(0f, view.m30(), 1e-6, "INTEGER again: rounded");
    }

    @Test
    void theBorderColorIsChangedByTheCommand(SceneRunner runner) {
        start(runner);
        assertTrue(runner.execute("window border #FF0000").isSuccess());
        assertColor(0xFF0000, runner.capture().rgb(5, 5), "border");
        assertFalse(runner.execute("window border red").isSuccess());
    }

    @Test
    void theMouseIsInVirtualPixelsOnTheImageAndUnboundedOnTheBorders(SceneRunner runner) {
        MarkScene scene = start(runner);

        runner.mouse(20 + 2 * 100 + 1, 30 + 2 * 50 + 1).frames(2);
        assertEquals(100.5f, scene.mouse.x, 1e-4);
        assertEquals(50.5f, scene.mouse.y, 1e-4);
        assertTrue(scene.mouseInView);

        runner.mouse(5, 5).frames(2);
        assertTrue(scene.mouse.x < 0 && scene.mouse.y < 0, scene.mouse.toString());
        assertFalse(scene.mouseInView);

        runner.mouse(995, 300).frames(2);
        assertTrue(scene.mouse.x > VIRTUAL_WIDTH, scene.mouse.toString());
        assertFalse(scene.mouseInView);
    }
}
