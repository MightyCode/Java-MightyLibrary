package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.InvertEffect2D;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The screens of a scene in the final image (the window has the virtual size: a pixel of the capture is a virtual
 * pixel), and what they hold: over the scene and its full screen effects, on its surface or on the window, their
 * batches loaded while they are open.
 */
@MightySceneTest(config = SceneBatchesGLTest.Config.class, sources = "src/test/resources/texture-unload")
class ScreenStackGLTest {
    private static final String PAINTING = "unloadedPainting", BATCH = "unloadpainting";
    private static final int RED = 0xFF0000, GREEN = 0x00FF00, BLUE = 0x0000FF, YELLOW = 0xFFFF00;

    private static Color4f color(int rgb) {
        return new Color4f((rgb >> 16 & 0xFF) / 255f, (rgb >> 8 & 0xFF) / 255f, (rgb & 0xFF) / 255f, 1f);
    }

    // Red everywhere, on its virtual surface or straight on the window
    private static class Stage extends Scene {
        private final boolean onSurface;
        private final String[] batches;

        Stage(boolean onSurface, String... batches) {
            this.onSurface = onSurface;
            this.batches = batches;
        }

        @Override
        protected String[] getInvolvedBatch() { return batches; }

        @Override
        public void launch(String[] args) { setClearColor(color(RED)); }

        @Override
        public void display() {
            if (onSurface)
                setVirtualScene();
            clear();
            // A rectangle of the scene left on: it does not cut the screens
            setScissor(0, 0, 10, 10);
            if (onSurface)
                setAndDisplayRealScene();
        }
    }

    // A square of its color, 40 pixels wide, on the camera of the screen
    private static class Square extends Screen {
        private final float x, y;
        private final ColorDrawable drawing;
        private final String[] batches;
        boolean unloaded;

        Square(int rgb, float x, float y, String... batches) {
            this.x = x;
            this.y = y;
            this.batches = batches;
            drawing = new ColorDrawable(color(rgb));
        }

        @Override
        protected String[] getInvolvedBatch() { return batches; }

        @Override
        protected void display() { drawing.draw(screenCamera2D(), x, y, 40, 40, EGUIState.NORMAL); }

        @Override
        protected void unload() {
            unloaded = true;
            drawing.unload();
        }
    }

    private static Stage started(SceneRunner runner, boolean onSurface, String... batches) {
        runner.start(() -> new Stage(onSurface, batches)).untilLoaded();
        return (Stage) runner.scene();
    }

    private static <T extends Screen> T opened(SceneRunner runner, Scene scene, T screen) {
        scene.screens().open(screen);
        runner.frames(2);
        assertTrue(screen.isLaunched());
        return screen;
    }

    private static void assertColors(CapturedImage image, int at120, int at140, int at160, int elsewhere) {
        int[] expected = {at120, at140, at160, elsewhere}, x = {120, 145, 175, 300};
        for (int i = 0; i < x.length; ++i)
            assertEquals(Integer.toHexString(expected[i]), Integer.toHexString(image.rgb(x[i], 120) & 0xFFFFFF),
                    "at " + x[i]);
    }

    private static boolean isPaintingLoaded(SceneRunner runner) {
        runner.engine().loadUntilDone();
        return runner.engine().engine().resources().getResource(TextureData.class, PAINTING).isLoaded();
    }

    private void screensAreOver(SceneRunner runner, boolean onSurface) {
        Stage scene = started(runner, onSurface);
        assertColors(runner.capture(), RED, RED, RED, RED);

        Square below = opened(runner, scene, new Square(GREEN, 100, 100));
        Square above = opened(runner, scene, new Square(BLUE, 135, 100));
        assertColors(runner.capture(), GREEN, BLUE, RED, RED);

        // Only the other screens are hidden
        above.setHidesBelow(true);
        assertColors(runner.capture(), RED, BLUE, RED, RED);
        above.close();
        runner.frames(1);
        assertColors(runner.capture(), GREEN, RED, RED, RED);
        assertTrue(above.unloaded);
        assertFalse(below.unloaded);
    }

    @Test
    void theScreensAreDrawnOverTheScene(SceneRunner runner) { screensAreOver(runner, true); }

    @Test
    void theScreensAreDrawnOverASceneWithoutVirtualSurface(SceneRunner runner) { screensAreOver(runner, false); }

    @Test
    void theFullScreenEffectsOfTheSceneLeaveTheScreensAlone(SceneRunner runner) {
        Stage scene = started(runner, true);
        scene.enableScreenEffects2D().add(new InvertEffect2D());
        opened(runner, scene, new Square(YELLOW, 100, 100));
        CapturedImage image = runner.capture();
        assertEquals(YELLOW, image.rgb(120, 120) & 0xFFFFFF);
        assertEquals(0x00FFFF, image.rgb(300, 120) & 0xFFFFFF, "the scene is inverted");
    }

    @Test
    void theDebugDrawingsAndTheScissorOfAScreenStayItsOwn(SceneRunner runner) {
        Stage scene = started(runner, true);
        Square cut = new Square(GREEN, 100, 100) {
            @Override
            protected void display() {
                GLContext.currentState().scissor(0, 0, 10, 10);
                super.display();
            }
        };
        opened(runner, scene, cut);
        Square above = opened(runner, scene, new Square(BLUE, 135, 100));
        above.debugDraw().rect(200, 100, 20, 20, color(YELLOW));
        assertColors(runner.capture(), RED, BLUE, RED, RED);
        scene.screens().closeAll();
        runner.frames(1);
        assertEquals(0, runner.execute("problems").getData().optInt("errors"));
    }

    @Test
    void aBatchSharedWithTheSceneStaysLoadedAfterTheClosing(SceneRunner runner) {
        Stage scene = started(runner, true, BATCH);
        Square screen = opened(runner, scene, new Square(GREEN, 100, 100, BATCH));
        screen.close();
        runner.frames(2);
        assertTrue(isPaintingLoaded(runner), "the scene holds it");
    }

    @Test
    void theBatchOfAScreenIsLoadedWhileItIsOpen(SceneRunner runner) {
        Stage scene = started(runner, true);
        assertFalse(isPaintingLoaded(runner));
        Square screen = scene.screens().open(new Square(GREEN, 100, 100, BATCH));
        for (int i = 0; i < 600 && !screen.isLaunched(); ++i)
            runner.frames(1);
        assertTrue(screen.isLaunched());
        assertTrue(isPaintingLoaded(runner));

        screen.close();
        runner.frames(2);
        assertFalse(isPaintingLoaded(runner));
    }

    @Test
    void aScreenClosedWhileItLoadsIsNeverLaunched(SceneRunner runner) {
        Stage scene = started(runner, true);
        Square screen = scene.screens().open(new Square(GREEN, 100, 100, BATCH));
        scene.screens().close(screen);
        runner.frames(2);
        assertFalse(screen.isLaunched());
        assertFalse(screen.unloaded);
        assertFalse(isPaintingLoaded(runner));
    }

    @Test
    void openedDuringTheLoadingItWaitsForTheScene(SceneRunner runner) {
        boolean[] launchedFirst = new boolean[1];
        Square screen = new Square(GREEN, 100, 100) {
            @Override
            protected void launch() { launchedFirst[0] = runner.scene().isLaunched(); }
        };
        runner.start(() -> {
            Stage scene = new Stage(true, BATCH);
            scene.screens().open(screen);
            return scene;
        }).untilLoaded();
        runner.frames(2);
        assertTrue(screen.isOpen());
        assertTrue(launchedFirst[0]);
    }

    // Left with two screens open, one loading, and a window opened by the first
    @Test
    void aSceneLeftGivesBackWhatItsScreensHold(SceneRunner runner) {
        runner.toEmptyScene();
        Map<String, Integer> before = runner.leakSnapshot();
        Stage scene = started(runner, true);
        Square first = opened(runner, scene, new Square(GREEN, 100, 100) {
            @Override
            protected void launch() {
                context().getContext().openWindow(new WindowConfig("tool"), new WindowView() {});
            }
        });
        first.debugDraw().rect(200, 100, 20, 20, color(YELLOW));
        scene.screens().open(new Square(BLUE, 135, 100, BATCH));
        runner.frames(1);
        assertEquals(2, scene.screens().screens().size());
        assertTrue(runner.engine().engine().time().game().isPaused());

        runner.toEmptyScene();
        assertTrue(first.unloaded);
        assertFalse(runner.engine().engine().time().game().isPaused());
        assertEquals(List.of(), scene.screens().screens());
        runner.assertNoLeak(before);
    }
}
