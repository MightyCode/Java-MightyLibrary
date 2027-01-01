package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.Cutout2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.BloomEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffects2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.ESurfaceResolution;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.scenes.transition.ScreenFade2D;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The surface of a view as fine as its window (ESurfaceResolution.WINDOW): 480 x 270 virtual pixels in a window of
 * 1000 x 600, a factor 2, the image at 20, 30. Pixel art keeps its blocks, the view moves by window pixels, the scissor
 * stays in virtual pixels, and the surface follows the window, its framebuffer the same object.
 */
@MightySceneTest(config = FineSurfaceGLTest.Config.class, sources = "src/test/resources/texture-regions")
class FineSurfaceGLTest {
    private static final int WIDTH = 480, HEIGHT = 270, LEFT = 20, TOP = 30, FACTOR = 2;
    // The sheet of 9 x 15 texels, at this place of the world
    private static final int SHEET_X = 40, SHEET_Y = 50, SHEET_WIDTH = 9, SHEET_HEIGHT = 15;
    private static final int BACKGROUND = 0x336699, RED = 0xFF0000, WHITE = 0xFFFFFF;

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new SceneRunnerTest.Config().get().setWindowSize(1000, 600).setVirtualSize(WIDTH, HEIGHT)
                    .setScaleMode(EScaleMode.INTEGER).setSurfaceResolution(ESurfaceResolution.WINDOW);
        }
    }

    public static final class SheetScene extends Scene {
        RectangleRenderer sheet;
        // The rectangle of the scissor cleared in white, from the bottom left in virtual pixels; null for none
        int[] cut;
        // The viewport while the surface is drawn
        int viewportWidth, viewportHeight;
        // Drawn over the image, null for none
        ScreenFade2D fade;

        @Override
        public void launch(String[] args) {
            setClearColor(0x33, 0x66, 0x99, 1f);
            sheet = new RectangleRenderer(EngineResources.TEXTURE_2D);
            sheet.setMainTextureChannel("regionsPixel");
            sheet.setSizePix(SHEET_WIDTH, SHEET_HEIGHT);
            sheet.setPosition(new Vector2f(SHEET_X, SHEET_Y));
        }

        void glow() {
            try (Views.Scope ignored = Views.enter(this)) {
                enableScreenEffects2D().add(new BloomEffect2D().setThreshold(1f).setSpread(3f));
                sheet.material().setGlow(1f);
            }
        }

        @Override
        public void display() {
            setVirtualScene();
            viewportWidth = GLContext.current().viewportWidth();
            viewportHeight = GLContext.current().viewportHeight();
            clear();
            sheet.display();
            if (cut != null) {
                setScissor(cut[0], cut[1], cut[2], cut[3]);
                setClearColor(1f, 1f, 1f, 1f);
                clear();
                setClearColor(0x33, 0x66, 0x99, 1f);
                clearScissor();
            }
            if (fade != null)
                fade.draw();
            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            super.unload();
            sheet.unload();
            if (fade != null)
                fade.release();
        }
    }

    // Notes the pixels per virtual pixel of the targets the view draws into (but the image of the cutout, whose zones
    // are drawn without a call of the game), and of its surface given back after each
    public static final class TargetsScene extends Scene {
        final Map<String, Integer> scales = new TreeMap<>();
        private Cutout2D cutout;
        private Lighting2D lighting;
        private ScreenEffects2D effects;

        private final class NotedEffect extends ScreenEffect2D {
            NotedEffect() {
                super("noted", EngineResources.SCREEN_INVERT);
            }

            @Override
            protected void prepare(int pass) {
                note("pass of an effect");
            }
        }

        private void note(String target) {
            scales.put(target, GLContext.current().viewportScale());
        }

        @Override
        public void launch(String[] args) {
            cutout = enableCutout2D().setSet(new CutoutSet2D(1f));
            cutout.set().add(new CutoutZone2D(CutoutShapes.circle(30)).setPosition(180, 110));
            lighting = enableLighting2D();
            PointLight2D light = new PointLight2D(220f, 220f);
            light.setShadows(true).setPosition(240f, 140f);
            lighting.add(light);
            lighting.addImageDrawer((drawn, batch, camera) -> note("light image"));
            lighting.addOcclusionDrawer((drawn, batch, camera) -> note("occlusion image"));
            effects = enableScreenEffects2D().add(new NotedEffect());
        }

        @Override
        public void display() {
            scales.clear();
            setVirtualScene();
            clear();
            note("surface");
            cutout.render();
            note("surface after the cutout");
            lighting.render();
            note("surface after the light");
            effects.apply();
            note("surface after the effects");
            setAndDisplayRealScene();
            note("window");
        }
    }

    // A red square on the camera of the screen
    private static final class Square extends Screen {
        private final ColorDrawable drawing = new ColorDrawable(new Color4f(1f, 0f, 0f, 1f));

        @Override
        protected void display() {
            drawing.draw(screenCamera2D(), 100, 100, 40, 40, EGUIState.NORMAL);
        }

        @Override
        protected void unload() {
            drawing.unload();
        }
    }

    // A second window, 60 x 40 virtual pixels in 300 x 200: a factor 5 beside the 2 of the main window
    private static final class CutView extends WindowView {
        int viewportWidth, viewportHeight;

        @Override
        public void display() {
            setVirtualScene();
            viewportWidth = GLContext.current().viewportWidth();
            viewportHeight = GLContext.current().viewportHeight();
            setClearColor(new Color4f(1f, 0f, 0f, 1f));
            clear();
            setScissor(10, 40 - 20 - 2, 3, 2);
            setClearColor(new Color4f(1f, 1f, 1f, 1f));
            clear();
            clearScissor();
            setAndDisplayRealScene();
        }
    }

    // The settings of the window are those of the engine, kept by the other tests of the class
    private WindowContext changed;

    @AfterEach
    void restore() {
        if (changed == null)
            return;
        changed.setScaleMode(EScaleMode.INTEGER);
        changed.setSurfaceResolution(ESurfaceResolution.WINDOW);
        changed.setDisplay(changed.getDisplay().setWindowedSize(1000, 600));
    }

    private SheetScene start(SceneRunner runner) {
        runner.start(SheetScene::new).untilLoaded();
        runner.frames(2);
        SheetScene scene = (SheetScene) runner.scene();
        changed = scene.context();
        return scene;
    }

    private static int rgb(CapturedImage image, int x, int y) {
        return image.rgb(x, y) & 0xFFFFFF;
    }

    private static void assertSameImage(CapturedImage expected, CapturedImage actual, int moveX, int moveY) {
        for (int y = TOP; y < TOP + HEIGHT * FACTOR - moveY; ++y) {
            for (int x = LEFT; x < LEFT + WIDTH * FACTOR - moveX; ++x) {
                if (rgb(expected, x + moveX, y + moveY) != rgb(actual, x, y))
                    fail(x + "," + y + ": " + Integer.toHexString(rgb(actual, x, y)) + " instead of "
                            + Integer.toHexString(rgb(expected, x + moveX, y + moveY)));
            }
        }
    }

    private static void resize(SceneRunner runner, WindowContext window, int width, int height) {
        window.setDisplay(window.getDisplay().setWindowedSize(width, height));
        runner.frames(2);
        assertEquals(width, window.getWindow().getInfo().getSizeCopy().x);
    }

    @Test
    void pixelArtKeepsItsBlocksAndTheImageAtRestIsThatOfTheVirtualSurface(SceneRunner runner) {
        SheetScene scene = start(runner);
        CapturedImage fine = runner.capture();
        assertEquals(WIDTH * FACTOR, scene.viewportWidth);
        assertEquals(HEIGHT * FACTOR, scene.viewportHeight);

        int left = LEFT + SHEET_X * FACTOR, top = TOP + SHEET_Y * FACTOR;
        assertEquals(BACKGROUND, rgb(fine, left - 1, top));
        assertNotEquals(BACKGROUND, rgb(fine, left, top));
        for (int y = 0; y < SHEET_HEIGHT * FACTOR; ++y) {
            for (int x = 0; x < SHEET_WIDTH * FACTOR; ++x)
                assertEquals(rgb(fine, left + x / FACTOR * FACTOR, top + y / FACTOR * FACTOR),
                        rgb(fine, left + x, top + y), "the block of " + x + "," + y);
        }
        assertEquals(BACKGROUND, rgb(fine, left + SHEET_WIDTH * FACTOR, top));

        scene.context().setSurfaceResolution(ESurfaceResolution.VIRTUAL);
        CapturedImage virtual = runner.capture();
        assertEquals(WIDTH, scene.viewportWidth);
        assertSameImage(virtual, fine, 0, 0);
    }

    @Test
    void theViewMovesByWindowPixels(SceneRunner runner) {
        SheetScene scene = start(runner);
        CapturedImage atRest = runner.capture();
        scene.camera2D().setPos(0.5f, 1.5f);
        assertSameImage(atRest, runner.capture(), 1, 3);

        // On the virtual surface, by virtual pixels: 0.5 and 1.5 rounded to 1 and 2
        scene.context().setSurfaceResolution(ESurfaceResolution.VIRTUAL);
        assertSameImage(atRest, runner.capture(), 2, 4);
    }

    @Test
    void theScissorIsInVirtualPixels(SceneRunner runner) {
        SheetScene scene = start(runner);
        scene.cut = new int[]{100, HEIGHT - 60 - 2, 3, 2};
        for (ESurfaceResolution resolution : ESurfaceResolution.values()) {
            scene.context().setSurfaceResolution(resolution);
            CapturedImage image = runner.capture();
            int left = LEFT + 100 * FACTOR, top = TOP + 60 * FACTOR;
            for (int y = top - 1; y <= top + 4; ++y) {
                for (int x = left - 1; x <= left + 6; ++x) {
                    boolean in = x >= left && x < left + 6 && y >= top && y < top + 4;
                    assertEquals(in ? WHITE : BACKGROUND, rgb(image, x, y), resolution + " at " + x + "," + y);
                }
            }
        }
    }

    @Test
    void theScreensAreDrawnOverTheWholeSurface(SceneRunner runner) {
        SheetScene scene = start(runner);
        scene.screens().open(new Square());
        runner.frames(2);
        CapturedImage image = runner.capture();
        int left = LEFT + 100 * FACTOR, top = TOP + 100 * FACTOR, size = 40 * FACTOR;
        assertEquals(RED, rgb(image, left, top));
        assertEquals(RED, rgb(image, left + size - 1, top + size - 1));
        assertEquals(BACKGROUND, rgb(image, left - 1, top));
        assertEquals(BACKGROUND, rgb(image, left + size, top + size - 1));
    }

    // Sized by the camera of the screen, in virtual pixels
    @Test
    void aFadeCoversTheWholeSurface(SceneRunner runner) {
        SheetScene scene = start(runner);
        scene.fade = new ScreenFade2D().setColor(1f, 0f, 0f).play(0f, 100f, null).holdWhile(() -> true);
        scene.fade.update(0f);
        assertEquals(ScreenFade2D.EState.COVERED, scene.fade.state());
        CapturedImage image = runner.capture();
        for (int y = 0; y < HEIGHT * FACTOR; ++y) {
            for (int x = 0; x < WIDTH * FACTOR; ++x)
                assertEquals(RED, rgb(image, LEFT + x, TOP + y), "covered");
        }
    }

    // The factor goes with the viewport: an image of the virtual size and the window have 1, the surface has its own back,
    // the images of the effects have that of the surface
    @Test
    void theScaleOfTheSurfaceGoesWithItsViewport(SceneRunner runner) {
        runner.start(TargetsScene::new).untilLoaded();
        runner.frames(3);
        TargetsScene scene = (TargetsScene) runner.scene();
        changed = scene.context();
        for (ESurfaceResolution resolution : ESurfaceResolution.values()) {
            changed.setSurfaceResolution(resolution);
            runner.frames(2);
            int factor = resolution == ESurfaceResolution.WINDOW ? FACTOR : 1;
            assertEquals(Map.of("surface", factor, "surface after the cutout", factor, "surface after the light", factor,
                    "surface after the effects", factor, "light image", 1, "occlusion image", 1,
                    "pass of an effect", factor, "window", 1), scene.scales, resolution.toString());
        }
    }

    // What glows holds a second image of the size of the surface: made again with it
    @Test
    void theSurfaceFollowsTheWindowWithoutLeak(SceneRunner runner) {
        SheetScene scene = start(runner);
        scene.glow();
        runner.frames(3);
        CapturedImage first = runner.capture();
        int left = LEFT + SHEET_X * FACTOR, top = TOP + SHEET_Y * FACTOR;
        assertNotEquals(BACKGROUND, rgb(first, left - 2, top + 8), "the halo of the bloom");
        Map<String, Integer> before = runner.leakSnapshot();

        // 1: the virtual size; under it: FIT; then 2 again
        resize(runner, scene.context(), WIDTH, HEIGHT);
        assertEquals(WIDTH, scene.viewportWidth);
        assertNotEquals(BACKGROUND, rgb(runner.capture(), SHEET_X - 1, SHEET_Y + 4), "the halo of the bloom");
        resize(runner, scene.context(), 400, 300);
        assertEquals(WIDTH, scene.viewportWidth);
        resize(runner, scene.context(), 1000, 600);
        assertEquals(WIDTH * FACTOR, scene.viewportWidth);
        assertSameImage(first, runner.capture(), 0, 0);

        scene.context().setScaleMode(EScaleMode.FIT);
        runner.frames(1);
        assertEquals(WIDTH, scene.viewportWidth);
        scene.context().setScaleMode(EScaleMode.INTEGER);
        runner.frames(1);
        assertEquals(WIDTH * FACTOR, scene.viewportWidth);
        assertSameImage(first, runner.capture(), 0, 0);
        assertEquals(before, runner.leakSnapshot());
    }

    @Test
    void theCommandChangesAndDescribesTheSurface(SceneRunner runner) {
        SheetScene scene = start(runner);
        CommandResult virtual = runner.execute("window surface virtual");
        assertTrue(virtual.isSuccess(), virtual.getMessage());
        assertEquals("virtual", virtual.getData().getString("surfaceResolution"));
        assertEquals(1, virtual.getData().getInt("surfaceScale"));
        assertEquals("480x270", virtual.getData().getString("surfaceSize"));
        runner.frames(1);
        assertEquals(WIDTH, scene.viewportWidth);

        assertTrue(runner.execute("window surface window " + scene.context().getId()).isSuccess());
        CommandResult window = runner.execute("window");
        assertEquals("window", window.getData().getString("surfaceResolution"));
        assertEquals(FACTOR, window.getData().getInt("surfaceScale"));
        assertEquals("960x540", window.getData().getString("surfaceSize"));
        runner.frames(1);
        assertEquals(WIDTH * FACTOR, scene.viewportWidth);
    }

    @Test
    void eachWindowHasItsOwnSurface(SceneRunner runner) {
        SheetScene scene = start(runner);
        CutView view = new CutView();
        WindowContext opened;
        try (Views.Scope ignored = Views.enter(scene)) {
            opened = runner.engine().engine().contexts().getMainContext()
                    .openWindow(new WindowConfig("cut").setSize(300, 200).setVirtualSize(60, 40), view);
        }
        try {
            runner.frames(3);
            for (ESurfaceResolution resolution : ESurfaceResolution.values()) {
                opened.setSurfaceResolution(resolution);
                CapturedImage image = runner.capture(opened.getWindow());
                int factor = resolution == ESurfaceResolution.WINDOW ? 5 : 1;
                assertEquals(60 * factor, view.viewportWidth);
                assertEquals(40 * factor, view.viewportHeight);
                assertEquals(WIDTH * FACTOR, scene.viewportWidth, "the main window keeps its own");
                for (int y = 20 * 5 - 1; y <= 22 * 5; ++y) {
                    for (int x = 10 * 5 - 1; x <= 13 * 5; ++x) {
                        boolean in = x >= 10 * 5 && x < 13 * 5 && y >= 20 * 5 && y < 22 * 5;
                        assertEquals(in ? WHITE : RED, rgb(image, x, y), resolution + " at " + x + "," + y);
                    }
                }
            }
        } finally {
            opened.requestClose();
            runner.frames(2);
        }
    }

    // A virtual size changed by the game: the surface takes it at the next frame
    @Test
    void theSurfaceFollowsTheVirtualSize(SceneRunner runner) {
        SheetScene scene = start(runner);
        try {
            scene.context().getWindow().setVirtualSize(240, 135);
            runner.frames(1);
            assertEquals(240 * 4, scene.viewportWidth);
            scene.context().setSurfaceResolution(ESurfaceResolution.VIRTUAL);
            runner.frames(1);
            assertEquals(240, scene.viewportWidth);
        } finally {
            scene.context().getWindow().setVirtualSize(WIDTH, HEIGHT);
        }
    }
}
