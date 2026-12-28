package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.FrameBuffer;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.BlurEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ColorGradingEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ColorVeilEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.InvertEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.LutStrip;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectParameter;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectPreset;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectRoute;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectSurface;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffects2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ShakeEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.VignetteEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.internal.ScreenEffectAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.surface.BasicBindableObject;
import io.github.mightycode.mightylib.graphics.surface.TextureParameters;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.texture.ETextureColorSpace;
import io.github.mightycode.mightylib.resources.texture.NeutralLutTextureData;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.EngineLog;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL11.*;

/*
 * The chain of full screen effects read back in the final image (the window has the virtual size: a pixel of the
 * capture is a virtual pixel). The scene draws its world (the left half), may apply its chain, then draws its
 * interface (the top right quarter); the bottom right quarter shows the cleared background.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class ScreenEffects2DGLTest {
    static final Color4f WORLD = new Color4f(0.4f, 0.6f, 0.8f, 1f);
    static final Color4f INTERFACE = new Color4f(0.2f, 0.9f, 0.3f, 1f);
    static final Color4f BACKGROUND = new Color4f(0.6f, 0.5f, 0.4f, 1f);

    static final String NO_RED_LUT = "lut/testNoRed16";
    static final String SMALL_LUT = "lut/testNeutral8";

    // A table of 16 slices that removes the red of every color
    static final class NoRedLut extends TextureData {
        NoRedLut() {
            super(NO_RED_LUT, null);
            setColorSpace(ETextureColorSpace.LINEAR);
            setDefaultAspectTexture(TextureParameters.LINEAR_PARAMETERS);
        }

        @Override
        protected boolean internLoad() {
            BufferedImage image = LutStrip.Neutral(16);
            for (int y = 0; y < image.getHeight(); ++y) {
                for (int x = 0; x < image.getWidth(); ++x)
                    image.setRGB(x, y, image.getRGB(x, y) & 0xFF00FFFF);
            }
            setBufferedImage(image);
            return super.internLoad();
        }
    }

    // A clock moved by the test: the seconds of the next tick
    static final class TestClock implements IClock {
        float delta;

        @Override
        public float delta() {
            return delta;
        }

        @Override
        public double now() {
            return 0;
        }

        @Override
        public float scale() {
            return 1f;
        }

        @Override
        public boolean isPaused() {
            return false;
        }

        @Override
        public boolean isFrozen() {
            return false;
        }
    }

    // An inversion whose hook throws when asked
    static final class FailingEffect extends ScreenEffect2D {
        boolean fails;

        FailingEffect() {
            super("failing", EngineResources.SCREEN_INVERT);
        }

        @Override
        protected void prepare(int pass) {
            if (fails)
                throw new UnsupportedOperationException("thrown by the test");
        }
    }

    // Inverts the image into a surface of half its size, and back into the image
    static final class HalfEffect extends ScreenEffect2D {
        final ScreenEffectSurface half = surface(0.5f);
        final int[] viewport = new int[4];
        // Breaks the rule of the last pass
        boolean refused;

        HalfEffect() {
            super("half", EngineResources.SCREEN_INVERT);
        }

        @Override
        protected int passes() {
            return 2;
        }

        @Override
        protected void route(int pass, ScreenEffectRoute route) {
            if (pass == 0 || refused)
                route.write(half);
        }

        @Override
        protected void prepare(int pass) {
            GLContext context = GLContext.current();
            viewport[2 * pass] = context.viewportWidth();
            viewport[2 * pass + 1] = context.viewportHeight();
        }
    }

    public static final class EffectScene extends Scene {
        ScreenEffects2D effects;
        TextureData noRed;
        TextureData small;
        RectangleRenderer world;
        RectangleRenderer hud;
        int width;
        int height;
        // Calls of apply() between the world and the interface
        int applies;
        // What an effect of the test threw out of apply()
        UnsupportedOperationException thrown;

        @Override
        public void launch(String[] args) {
            Vector2i size = context().getWindow().getInfo().getVirtualSizeRef();
            width = size.x;
            height = size.y;
            world = rectangle(WORLD, 0f, 0f, width / 2f, height);
            hud = rectangle(INTERFACE, width / 2f, 0f, width / 2f, height / 2f);
            noRed = resources().addOwnedResource(TextureData.class, new NoRedLut(), "EffectScene");
            small = resources().addOwnedResource(TextureData.class, new NeutralLutTextureData(SMALL_LUT, 8),
                    "EffectScene");
        }

        private RectangleRenderer rectangle(Color4f color, float x, float y, float sizeX, float sizeY) {
            RectangleRenderer rectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
            rectangle.setColorMode(new Color4f(color.x, color.y, color.z, 1f));
            rectangle.setReferenceCamera(screenCamera2D());
            rectangle.setSizePix(sizeX, sizeY);
            rectangle.setPosition(new Vector2f(x, y));
            return rectangle;
        }

        @Override
        public void display() {
            setClearColor(BACKGROUND);
            setVirtualScene();
            clear();
            world.display();
            for (int i = 0; i < applies; ++i) {
                try {
                    effects.apply();
                } catch (UnsupportedOperationException e) {
                    thrown = e;
                }
            }
            hud.display();
            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            super.unload();
            world.unload();
            hud.unload();
            resources().releaseOwnedResource(noRed, "EffectScene");
            resources().releaseOwnedResource(small, "EffectScene");
        }

        int worldPixel(CapturedImage image) {
            return image.rgb(width / 4, height / 2);
        }

        int hudPixel(CapturedImage image) {
            return image.rgb(3 * width / 4, height / 4);
        }

        int backgroundPixel(CapturedImage image) {
            return image.rgb(3 * width / 4, 3 * height / 4);
        }
    }

    private static EffectScene start(SceneRunner runner) {
        runner.start(EffectScene::new).untilLoaded();
        runner.frames(2);
        return (EffectScene) runner.scene();
    }

    private static int[] rgb(Color4f color, boolean inverted) {
        int[] rgb = {Math.round(color.x * 255f), Math.round(color.y * 255f), Math.round(color.z * 255f)};
        if (inverted) {
            for (int i = 0; i < 3; ++i)
                rgb[i] = 255 - rgb[i];
        }
        return rgb;
    }

    private static void assertRgb(int[] expected, int actual, String where) {
        int[] got = {(actual >> 16) & 0xFF, (actual >> 8) & 0xFF, actual & 0xFF};
        for (int i = 0; i < 3; ++i) {
            if (Math.abs(expected[i] - got[i]) > 2)
                fail(where + ": " + got[0] + "," + got[1] + "," + got[2] + " instead of " + expected[0] + ","
                        + expected[1] + "," + expected[2]);
        }
    }

    private static void assertSameImage(CapturedImage expected, CapturedImage actual, String what) {
        assertEquals(expected.width(), actual.width());
        assertEquals(expected.height(), actual.height());
        for (int y = 0; y < expected.height(); ++y) {
            for (int x = 0; x < expected.width(); ++x) {
                if (expected.rgb(x, y) != actual.rgb(x, y))
                    fail(what + ": pixel " + x + "," + y + " is " + Integer.toHexString(actual.rgb(x, y))
                            + " instead of " + Integer.toHexString(expected.rgb(x, y)));
            }
        }
    }

    private static void assertImage(EffectScene scene, CapturedImage image, boolean worldInverted,
                                    boolean hudInverted, String what) {
        assertRgb(rgb(WORLD, worldInverted), scene.worldPixel(image), what + ", world");
        assertRgb(rgb(INTERFACE, hudInverted), scene.hudPixel(image), what + ", interface");
        assertRgb(rgb(BACKGROUND, worldInverted), scene.backgroundPixel(image), what + ", background");
    }

    @Test
    void anEmptyChainChangesNothingAndCostsNothing(SceneRunner runner) {
        EffectScene scene = start(runner);
        assertNull(scene.screenEffects2D());
        CapturedImage without = runner.capture();

        scene.effects = scene.enableScreenEffects2D();
        assertSame(scene.effects, scene.enableScreenEffects2D(), "called again: the same chain");
        assertSame(scene.effects, scene.screenEffects2D());
        runner.frames(2);
        assertSameImage(without, runner.capture(), "empty chain");
        assertEquals(0, scene.effects.lastPasses());
        assertEquals(0, scene.effects.surfaceCount());

        // Effects that are all skipped: the same
        InvertEffect2D invert = new InvertEffect2D();
        scene.effects.add(invert.setEnabled(false)).add(new InvertEffect2D("faint").setIntensity(0f));
        runner.frames(2);
        assertSameImage(without, runner.capture(), "skipped effects");
        assertEquals(0, scene.effects.lastPasses());
        assertEquals(0, scene.effects.surfaceCount());

        // The chain turned off: the same
        invert.setEnabled(true);
        scene.effects.setEnabled(false);
        runner.frames(2);
        assertSameImage(without, runner.capture(), "chain turned off");
        assertEquals(0, scene.effects.surfaceCount());
        runner.toEmptyScene();
    }

    @Test
    void theEffectsAreAppliedToTheWholeSurfaceAtItsEnd(SceneRunner runner) {
        EffectScene scene = start(runner);
        scene.effects = scene.enableScreenEffects2D();
        InvertEffect2D invert = new InvertEffect2D();
        scene.effects.add(invert);
        assertSame(scene.effects, invert.chain());
        runner.frames(2);
        assertImage(scene, runner.capture(), true, true, "one pass");
        assertEquals(2, scene.effects.lastPasses(), "the pass and its copy back");
        assertEquals(1, scene.effects.surfaceCount());

        // Twice: the image again, without a copy
        scene.effects.add(new InvertEffect2D("again"));
        runner.frames(2);
        assertImage(scene, runner.capture(), false, false, "two passes");
        assertEquals(2, scene.effects.lastPasses());
        assertEquals(1, scene.effects.surfaceCount());

        // Three times: both surfaces of the chain
        scene.effects.add(0, new InvertEffect2D("first"));
        runner.frames(2);
        assertImage(scene, runner.capture(), true, true, "three passes");
        assertEquals(3, scene.effects.lastPasses());
        assertEquals(2, scene.effects.surfaceCount());

        // Half of an inversion: grey
        assertTrue(scene.effects.remove(scene.effects.effect("first")));
        assertTrue(scene.effects.remove(scene.effects.effect("again")));
        invert.setIntensity(0.5f);
        runner.frames(2);
        int grey = scene.worldPixel(runner.capture());
        assertRgb(new int[]{128, 128, 128}, grey, "half inverted");

        // The target bound is the window again: nothing left on the stack
        try (Views.Scope ignored = Views.enter(scene)) {
            assertEquals(0, GLContext.current().boundFramebuffer());
        }
        runner.toEmptyScene();
    }

    @Test
    void whatIsDrawnAfterApplyIsOutOfTheEffects(SceneRunner runner) {
        EffectScene scene = start(runner);
        scene.effects = scene.enableScreenEffects2D();
        scene.effects.add(new InvertEffect2D());
        scene.applies = 1;
        runner.frames(2);
        assertImage(scene, runner.capture(), true, false, "one pass before the interface");

        scene.effects.add(new InvertEffect2D("again")).add(new InvertEffect2D("third"));
        runner.frames(2);
        assertImage(scene, runner.capture(), true, false, "three passes before the interface");

        // At the end of the surface again
        scene.applies = 0;
        runner.frames(2);
        assertImage(scene, runner.capture(), true, true, "at the end");
        runner.toEmptyScene();
    }

    @Test
    void aSecondApplyInAFrameIsAnErrorWithoutEffect(SceneRunner runner) {
        runner.engine().expectProblem(ELogLevel.ERROR, "apply\\(\\) of EffectScene called twice");
        EffectScene scene = start(runner);
        scene.effects = scene.enableScreenEffects2D();
        scene.effects.add(new InvertEffect2D());
        scene.applies = 2;
        runner.frames(3);
        assertImage(scene, runner.capture(), true, false, "applied once");
        runner.toEmptyScene();
    }

    private static int[] channels(int rgb) {
        return new int[]{(rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF};
    }

    @Test
    void theNeutralTableChangesNoColor(SceneRunner runner) {
        EffectScene scene = start(runner);
        CapturedImage without = runner.capture();
        scene.effects = scene.enableScreenEffects2D();
        scene.effects.add(new ColorGradingEffect2D());
        runner.frames(2);
        assertEquals(2, scene.effects.lastPasses(), "graded");
        CapturedImage graded = runner.capture();
        for (int y = 0; y < without.height(); y += 3) {
            for (int x = 0; x < without.width(); x += 3) {
                int[] expected = channels(without.rgb(x, y));
                int[] got = channels(graded.rgb(x, y));
                for (int i = 0; i < 3; ++i)
                    assertTrue(Math.abs(expected[i] - got[i]) <= 1, "pixel " + x + "," + y + ": "
                            + Integer.toHexString(graded.rgb(x, y)) + " instead of "
                            + Integer.toHexString(without.rgb(x, y)));
            }
        }
        runner.toEmptyScene();
    }

    @Test
    void theVignetteDarkensTheEdgesAndLeavesTheCenter(SceneRunner runner) {
        EffectScene scene = start(runner);
        scene.effects = scene.enableScreenEffects2D();
        scene.effects.add(new VignetteEffect2D().setRadius(0.5f).setSoftness(0.3f));
        runner.frames(2);
        CapturedImage image = runner.capture();
        assertRgb(rgb(WORLD, false), image.rgb(scene.width / 2 - 3, scene.height / 2), "center");
        assertRgb(new int[]{0, 0, 0}, image.rgb(1, 1), "top left corner");
        assertRgb(new int[]{0, 0, 0}, image.rgb(scene.width - 2, scene.height - 2), "bottom right corner");
        // In the band: between the color and black
        int band = channels(image.rgb(scene.width / 2 - Math.round(scene.width * 0.325f), scene.height / 2))[2];
        assertTrue(band > 20 && band < 190, "darkened in the band: " + band);
        runner.toEmptyScene();
    }

    @Test
    void theVeilCoversTheImageWithItsColorAndItsFlash(SceneRunner runner) {
        EffectScene scene = start(runner);
        scene.effects = scene.enableScreenEffects2D();
        ColorVeilEffect2D veil = new ColorVeilEffect2D().setColor(new Color4f(1f, 0f, 0f, 1f));
        scene.effects.add(veil);
        runner.frames(2);
        assertEquals(0, scene.effects.lastPasses(), "nothing to cover: skipped");

        veil.setAmount(1f);
        runner.frames(2);
        CapturedImage covered = runner.capture();
        assertRgb(new int[]{255, 0, 0}, scene.worldPixel(covered), "covered, world");
        assertRgb(new int[]{255, 0, 0}, scene.backgroundPixel(covered), "covered, background");

        veil.setAmount(0.5f);
        runner.frames(2);
        int[] world = rgb(WORLD, false);
        assertRgb(new int[]{(world[0] + 255) / 2, world[1] / 2, world[2] / 2}, scene.worldPixel(runner.capture()),
                "half covered");

        // A flash that barely fell back: white
        veil.setAmount(0f).flash(new Color4f(1f, 1f, 1f, 1f), 10_000f);
        runner.frames(1);
        assertRgb(new int[]{255, 255, 255}, scene.worldPixel(runner.capture()), "flash");
        runner.toEmptyScene();
    }

    @Test
    void aPresetFadesTheTableAndTheValuesAtTheTicksOfItsClock(SceneRunner runner) {
        EffectScene scene = start(runner);
        scene.effects = scene.enableScreenEffects2D();
        TestClock clock = new TestClock();
        ColorGradingEffect2D grading = new ColorGradingEffect2D();
        ColorVeilEffect2D veil = new ColorVeilEffect2D().setColor(new Color4f(0f, 0f, 1f, 1f));
        scene.effects.setClock(clock).add(grading).add(veil);
        ScreenEffectPreset night = new ScreenEffectPreset("night")
                .setTexture(ColorGradingEffect2D.NAME, ColorGradingEffect2D.LUT, NO_RED_LUT)
                .set(ColorVeilEffect2D.NAME, ColorVeilEffect2D.AMOUNT, 1f);
        assertNull(scene.effects.preset());
        scene.effects.transitionTo(night, 4f);
        assertSame(night, scene.effects.preset());
        assertTrue(scene.effects.isTransitioning());
        runner.frames(2);
        int[] world = rgb(WORLD, false);
        assertRgb(world, scene.worldPixel(runner.capture()), "the clock did not move");

        // Some of the fade, whatever the ticks of a frame: the image follows the values
        clock.delta = 0.5f;
        runner.frames(1);
        clock.delta = 0f;
        ScreenEffectParameter lut = grading.parameter(ColorGradingEffect2D.LUT);
        float mix = lut.getMix();
        assertTrue(mix > 0f && mix < 1f, "fading: " + mix);
        assertEquals(mix, veil.getAmount(), 1e-5f, "the same fade");
        assertEquals(EngineResources.NEUTRAL_LUT, lut.getFromTexture());
        runner.frames(1);
        // Graded (the red removed by the part of the new table), then veiled to blue by the same part
        float keep = (1f - mix) * (1f - mix);
        assertRgb(new int[]{Math.round(world[0] * keep), Math.round(world[1] * (1f - mix)),
                Math.round(world[2] * (1f - mix) + 255f * mix)}, scene.worldPixel(runner.capture()), "fading");

        clock.delta = 10f;
        runner.frames(1);
        clock.delta = 0f;
        runner.frames(1);
        assertFalse(scene.effects.isTransitioning());
        assertNull(lut.getFromTexture());
        assertRgb(new int[]{0, 0, 255}, scene.worldPixel(runner.capture()), "the preset");

        // The table alone, shown at once
        scene.effects.transitionTo(new ScreenEffectPreset("clear").set(ColorVeilEffect2D.NAME,
                ColorVeilEffect2D.AMOUNT, 0f), 0f);
        runner.frames(2);
        assertRgb(new int[]{0, world[1], world[2]}, scene.worldPixel(runner.capture()), "the red removed");
        runner.toEmptyScene();
    }

    @Test
    void twoTablesOfDifferentSizesAreSwitchedWithoutAFade(SceneRunner runner) {
        runner.engine().expectProblem(ELogLevel.WARNING, "have different sizes: switched without a fade");
        EffectScene scene = start(runner);
        CapturedImage without = runner.capture();
        scene.effects = scene.enableScreenEffects2D();
        ColorGradingEffect2D grading = new ColorGradingEffect2D().setLut(NO_RED_LUT);
        scene.effects.add(grading);
        runner.frames(2);
        scene.effects.transitionTo(new ScreenEffectPreset("small").setTexture(ColorGradingEffect2D.NAME,
                ColorGradingEffect2D.LUT, SMALL_LUT), 100f);
        runner.frames(2);
        ScreenEffectParameter lut = grading.parameter(ColorGradingEffect2D.LUT);
        assertEquals(SMALL_LUT, lut.getTexture());
        assertNull(lut.getFromTexture(), "no fade");
        assertEquals(1f, lut.getMix());
        // The small neutral table: the image again
        CapturedImage graded = runner.capture();
        assertRgb(channels(scene.worldPixel(without)), scene.worldPixel(graded), "world");
        assertRgb(channels(scene.hudPixel(without)), scene.hudPixel(graded), "interface");
        runner.toEmptyScene();
    }

    @Test
    void theBlurSpreadsAnEdgeAndLeavesTheFlatParts(SceneRunner runner) {
        EffectScene scene = start(runner);
        CapturedImage without = runner.capture();
        scene.effects = scene.enableScreenEffects2D();
        scene.effects.add(new BlurEffect2D().setRadius(6f));
        runner.frames(2);
        assertEquals(2, scene.effects.lastPasses(), "along x and along y, no copy");
        CapturedImage blurred = runner.capture();
        assertRgb(rgb(WORLD, false), scene.worldPixel(blurred), "far from an edge");
        // The borders of the image are not mixed with its other side
        assertRgb(rgb(WORLD, false), blurred.rgb(0, scene.height / 2), "left border");
        // On each side of the edge between the world and the background, about the mean of both
        int y = 3 * scene.height / 4;
        int left = channels(blurred.rgb(scene.width / 2 - 1, y))[2];
        int right = channels(blurred.rgb(scene.width / 2, y))[2];
        int world = channels(without.rgb(scene.width / 2 - 1, y))[2];
        int background = channels(without.rgb(scene.width / 2, y))[2];
        assertTrue(world > left && left > right && right > background,
                world + " > " + left + " > " + right + " > " + background);
        // The same distance on each side: centered on the pixels
        assertEquals(blurred.rgb(scene.width / 4, y), blurred.rgb(scene.width / 4 + 5, y));
        runner.toEmptyScene();
    }

    @Test
    void theShakeMovesTheImageByWholePixels(SceneRunner runner) {
        EffectScene scene = start(runner);
        CapturedImage without = runner.capture();
        scene.effects = scene.enableScreenEffects2D();
        ShakeEffect2D shake = new ShakeEffect2D();
        scene.effects.add(shake);
        // No shake in progress: the offset given stays. 7 pixels to the right, 3 downwards
        shake.parameter(ShakeEffect2D.OFFSET).set(7.2f, 2.9f, 0f, 0f);
        runner.frames(2);
        CapturedImage moved = runner.capture();
        for (int y = 3; y < scene.height; y += 5) {
            for (int x = 7; x < scene.width; x += 5)
                assertEquals(without.rgb(x - 7, y - 3), moved.rgb(x, y), "pixel " + x + "," + y);
        }
        assertEquals(without.rgb(0, 0), moved.rgb(2, 1), "the edge fills what the move uncovers");
        runner.toEmptyScene();
    }

    @Test
    void aTableNoBatchAsksForIsReportedAndSkipped(SceneRunner runner) {
        runner.engine().expectProblem(ELogLevel.WARNING, "lut/unknown.* is unknown");
        EffectScene scene = start(runner);
        CapturedImage without = runner.capture();
        scene.effects = scene.enableScreenEffects2D();
        ColorGradingEffect2D grading = new ColorGradingEffect2D().setLut(NO_RED_LUT);
        scene.effects.add(grading);
        // Fading to a table that can't be shown: the one it leaves stays
        scene.effects.transitionTo(new ScreenEffectPreset("unknown").setTexture(ColorGradingEffect2D.NAME,
                ColorGradingEffect2D.LUT, "lut/unknown"), 100f);
        runner.frames(2);
        assertRgb(new int[]{0, rgb(WORLD, false)[1], rgb(WORLD, false)[2]}, scene.worldPixel(runner.capture()),
                "the table it leaves");
        grading.setLut("lut/unknown");
        runner.frames(2);
        assertSameImage(without, runner.capture(), "skipped");
        runner.toEmptyScene();
    }

    @Test
    void theCommandShowsAndChangesTheChain(SceneRunner runner) {
        EffectScene scene = start(runner);
        assertFalse(runner.execute("effects").isSuccess(), "no chain");
        scene.effects = scene.enableScreenEffects2D();
        scene.effects.add(new InvertEffect2D()).add(new ColorGradingEffect2D());
        ScreenEffectPreset half = new ScreenEffectPreset("half").set(InvertEffect2D.NAME, ScreenEffect2D.INTENSITY,
                0.5f);
        scene.effects.transitionTo(half, 0f).transitionTo(new ScreenEffectPreset("full").set(InvertEffect2D.NAME,
                ScreenEffect2D.INTENSITY, 1f), 0f);
        runner.frames(3);

        CommandResult state = runner.execute("effects");
        assertTrue(state.isSuccess(), state.getMessage());
        JSONObject data = state.getData();
        assertEquals(2, data.getInt("passes"));
        assertEquals("full", data.getString("preset"));
        assertEquals(2, data.getJSONArray("presets").length());
        JSONObject grading = data.getJSONArray("effects").getJSONObject(1);
        assertEquals("grading", grading.getString("name"));
        assertEquals(EngineResources.NEUTRAL_LUT, grading.getJSONObject("parameters").getJSONObject("lut")
                .getString("texture"));
        assertTrue(data.getDouble("cpuMs") > 0);
        assertTrue(state.getMessage().contains("invert, intensity 1.00"), state.getMessage());

        assertTrue(runner.execute("effects effect invert off").isSuccess());
        runner.frames(2);
        assertRgb(rgb(WORLD, false), scene.worldPixel(runner.capture()), "the inversion turned off");
        assertTrue(runner.execute("effects effect invert on").isSuccess());
        assertTrue(runner.execute("effects preset half").isSuccess());
        runner.frames(2);
        assertRgb(new int[]{128, 128, 128}, scene.worldPixel(runner.capture()), "the first preset again");
        assertTrue(runner.execute("effects intensity invert 0").isSuccess());
        assertEquals(0f, scene.effects.effect("invert").getIntensity());
        assertFalse(runner.execute("effects effect blur off").isSuccess(), "not in the chain");
        assertFalse(runner.execute("effects preset night").isSuccess(), "never applied");
        assertTrue(runner.execute("effects off").isSuccess());
        runner.frames(1);
        assertEquals(0, scene.effects.lastPasses());

        // A tweak wins over the value of the game until it is reset
        assertTrue(runner.execute("effects on").isSuccess());
        CommandResult tweak = runner.execute("tweak set screen_effects.invert.intensity 1");
        assertTrue(tweak.isSuccess(), tweak.getMessage());
        runner.frames(2);
        scene.effects.effect("invert").setIntensity(0.2f);
        runner.frames(1);
        assertRgb(rgb(WORLD, true), scene.worldPixel(runner.capture()), "held by the tweak");
        assertTrue(runner.execute("tweak reset screen_effects.invert.intensity").isSuccess());
        runner.frames(2);
        assertEquals(0.2f, scene.effects.effect("invert").getIntensity(), "the value of the game again");

        JSONObject stats = runner.execute("stats").getData().getJSONObject("screenEffects2D");
        assertTrue(stats.has("passesPerFrame") && stats.has("cpuMs") && stats.has("gpuMs"));
        runner.toEmptyScene();
    }

    @Test
    void aTableIsNotReadBeforeTheCardHasIt(SceneRunner runner) {
        EffectScene scene = start(runner);
        scene.effects = scene.enableScreenEffects2D();
        scene.effects.add(new ColorGradingEffect2D().setLut(NO_RED_LUT));
        int[] world = rgb(WORLD, false);
        // From the first frame on: the image as it is (the effect skipped) or graded, never the fallback texture
        // read as a table
        for (int frame = 0; frame < 4; ++frame) {
            runner.frames(1);
            int[] got = channels(scene.worldPixel(runner.capture()));
            assertTrue(Math.abs(got[0] - world[0]) <= 2 || got[0] <= 2, "frame " + frame + ", red: " + got[0]);
            assertEquals(world[1], got[1], 2, "frame " + frame + ", green");
            assertEquals(world[2], got[2], 2, "frame " + frame + ", blue");
        }
        runner.frames(2);
        assertRgb(new int[]{0, world[1], world[2]}, scene.worldPixel(runner.capture()), "graded once loaded");
        runner.toEmptyScene();
    }

    @Test
    void anEffectThatThrowsLeavesTheViewItsSurface(SceneRunner runner) {
        EffectScene scene = start(runner);
        scene.effects = scene.enableScreenEffects2D();
        FailingEffect failing = new FailingEffect();
        // The failing pass draws into a surface of the chain, not into the one of the view
        scene.effects.add(failing).add(new InvertEffect2D());
        scene.applies = 1;
        runner.frames(2);
        assertImage(scene, runner.capture(), false, false, "inverted twice");

        failing.fails = true;
        runner.frames(1);
        assertNotNull(scene.thrown, "thrown out of apply()");
        // The interface was drawn in the surface of the view, and no surface was left bound at the final pass (an
        // error in the log otherwise)
        assertRgb(rgb(INTERFACE, false), scene.hudPixel(runner.capture()), "interface of the failed frame");

        failing.fails = false;
        runner.frames(2);
        assertImage(scene, runner.capture(), false, false, "applied again");
        runner.toEmptyScene();
    }

    @Test
    void thePresetsAppliedAreKeptOnePerName(SceneRunner runner) {
        EffectScene scene = start(runner);
        scene.effects = scene.enableScreenEffects2D();
        assertTrue(scene.effects.presets().isEmpty());
        scene.effects.transitionTo(new ScreenEffectPreset("day"), 0f);
        scene.effects.transitionTo(new ScreenEffectPreset("night"), 0f);
        ScreenEffectPreset again = new ScreenEffectPreset("day");
        scene.effects.transitionTo(again, 0f);
        assertEquals(2, scene.effects.presets().size());
        assertEquals("night", scene.effects.presets().get(0).name());
        assertSame(again, scene.effects.presets().get(1), "the last one applied of a name, at the end");
        assertThrows(UnsupportedOperationException.class, () -> scene.effects.presets().clear());

        // A preset of a new name each time: the last 32 are kept
        for (int i = 0; i < 40; ++i)
            scene.effects.transitionTo(new ScreenEffectPreset("made" + i), 0f);
        assertEquals(32, scene.effects.presets().size());
        assertEquals("made8", scene.effects.presets().get(0).name());
        assertEquals("made39", scene.effects.presets().get(31).name());
        runner.toEmptyScene();
    }

    /*
     * A chain of its own on a small surface: a measure over thousands of frames does not depend on the size of the
     * image, and a machine without a GPU (the CI) draws each pixel of them on its processor.
     */
    static final class SmallChain implements AutoCloseable {
        // The five levels of a bloom still fit in it
        private static final int SIDE = 64;

        final ScreenEffects2D effects;
        private final SceneRunner runner;
        private final Scene scene;
        private final FrameBuffer surface;

        SmallChain(SceneRunner runner, Scene scene) {
            this.runner = runner;
            this.scene = scene;
            try (Views.Scope ignored = Views.enter(scene)) {
                surface = new FrameBuffer(new BasicBindableObject(), SIDE, SIDE);
                effects = ScreenEffectAccess.effects().create(scene, surface);
            }
        }

        // A frame of the chain asks for its programs and its tables, the frames of the engine load them on the card
        void load() {
            draw(() -> frames(effects, 1));
            runner.frames(2);
        }

        // Run with the small surface bound, out of a frame
        void draw(Runnable run) {
            try (Views.Scope ignored = Views.enter(scene)) {
                surface.bindFrameBuffer();
                GLContext.setViewport(0, 0, SIDE, SIDE);
                try {
                    run.run();
                } finally {
                    surface.unbindFrameBuffer();
                }
            }
        }

        @Override
        public void close() {
            try (Views.Scope ignored = Views.enter(scene)) {
                ScreenEffectAccess.effects().release(effects);
                surface.unload();
            }
        }
    }

    // A tick then a frame of the chain, that many times, with the surface of the view bound
    static void frames(ScreenEffects2D effects, int count) {
        for (int i = 0; i < count; ++i) {
            ScreenEffectAccess.effects().update(effects);
            ScreenEffectAccess.effects().surfaceStarting(effects);
            ScreenEffectAccess.effects().surfaceEnding(effects);
        }
    }

    @Test
    void aRoutedEffectDrawsThroughItsWorkSurface(SceneRunner runner) {
        Map<String, Integer> before = runner.leakSnapshot();
        EffectScene scene = start(runner);
        scene.effects = scene.enableScreenEffects2D();
        HalfEffect effect = new HalfEffect();
        scene.effects.add(effect);
        assertFalse(effect.half.isCreated());
        scene.applies = 1;
        runner.frames(2);
        assertImage(scene, runner.capture(), false, false, "inverted twice");
        int halfWidth = (scene.width + 1) / 2;
        int halfHeight = (scene.height + 1) / 2;
        assertEquals(halfWidth, effect.half.width());
        assertEquals(halfHeight, effect.half.height());
        assertArrayEquals(new int[]{halfWidth, halfHeight, scene.width, scene.height}, effect.viewport);
        assertEquals(3, scene.effects.lastPasses(), "its two passes and the copy back");
        assertEquals(2, scene.effects.surfaceCount(), "the one of the chain and the one of the effect");
        JSONObject described = runner.execute("effects").getData();
        assertEquals("[[" + halfWidth + "," + halfHeight + "]]", described.getJSONArray("effects").getJSONObject(0)
                .getJSONArray("surfaces").toString());

        // Between two effects, which read and write the image of the chain
        scene.effects.add(0, new InvertEffect2D()).add(new InvertEffect2D("after"));
        runner.frames(2);
        assertImage(scene, runner.capture(), false, false, "in the middle");
        assertEquals(4, scene.effects.lastPasses());

        // Out of the chain: its surface deleted; in the chain of a view of another size: made at this size
        assertTrue(scene.effects.remove(effect));
        assertFalse(effect.half.isCreated());
        assertEquals(2, scene.effects.surfaceCount());
        try (Views.Scope ignored = Views.enter(scene)) {
            FrameBuffer other = new FrameBuffer(new BasicBindableObject(), 101, 40);
            ScreenEffects2D chain = ScreenEffectAccess.effects().create(scene, other);
            chain.add(effect);
            other.bindFrameBuffer();
            GLContext.setViewport(0, 0, 101, 40);
            chain.apply();
            assertEquals(51, effect.half.width());
            assertEquals(20, effect.half.height());
            assertTrue(effect.half.isCreated());
            assertEquals(101, GLContext.current().viewportWidth(), "given back");
            assertTrue(other.isBound());
            other.unbindFrameBuffer();
            ScreenEffectAccess.effects().release(chain);
            other.unload();
        }
        assertFalse(effect.half.isCreated());

        // Released with its scene
        scene.effects.add(effect);
        runner.frames(2);
        assertTrue(effect.half.isCreated());
        runner.toEmptyScene();
        assertFalse(effect.half.isCreated());
        runner.assertNoLeak(before);
    }

    // Adds the inverted image to what its surface holds, and shows the surface inverted
    static final class TrailEffect extends ScreenEffect2D {
        final ScreenEffectSurface trail = surface(1f);
        FrameBuffer view;
        int filter;
        boolean fails;

        TrailEffect() {
            super("trail", EngineResources.SCREEN_INVERT);
        }

        @Override
        protected int passes() {
            return 2;
        }

        @Override
        protected void route(int pass, ScreenEffectRoute route) {
            if (pass == 0)
                route.write(trail).setBlendMode(EBlendMode.ADDITIVE);
        }

        @Override
        protected void prepare(int pass) {
            filter = view.getFilter();
            if (fails)
                throw new IllegalStateException("trail");
        }
    }

    private static int redRead() {
        int[] pixel = new int[1];
        glReadPixels(5, 5, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, pixel);
        return pixel[0] & 0xFF;
    }

    // How much darker the chain makes a grey view
    private static int darkened(ScreenEffects2D chain) {
        glClearColor(0.8f, 0.8f, 0.8f, 1f);
        glClear(GL_COLOR_BUFFER_BIT);
        int before = redRead();
        ScreenEffectAccess.effects().surfaceStarting(chain);
        ScreenEffectAccess.effects().surfaceEnding(chain);
        return before - redRead();
    }

    @Test
    void aWorkSurfaceKeepsItsContentAndTheViewItsFilter(SceneRunner runner) {
        EffectScene scene = start(runner);
        // The program is loaded
        scene.effects = scene.enableScreenEffects2D().add(new InvertEffect2D());
        runner.frames(2);
        try (Views.Scope ignored = Views.enter(scene)) {
            // As the surface of a view in a window scaled by a whole number
            FrameBuffer view = new FrameBuffer(new BasicBindableObject(), 40, 30);
            view.setFilter(GL_NEAREST);
            ScreenEffects2D chain = ScreenEffectAccess.effects().create(scene, view);
            TrailEffect effect = new TrailEffect();
            effect.view = view;
            chain.add(effect);
            view.bindFrameBuffer();
            GLContext.setViewport(0, 0, 40, 30);

            assertEquals(0, darkened(chain), 2, "nothing in a new surface");
            int added = darkened(chain);
            assertTrue(added > 10, "added to the frame before: " + added);

            assertEquals(GL_LINEAR, effect.filter, "read as the other surfaces");
            assertEquals(GL_NEAREST, view.getFilter(), "given back");
            effect.fails = true;
            ScreenEffectAccess.effects().surfaceStarting(chain);
            assertThrows(IllegalStateException.class,
                    () -> ScreenEffectAccess.effects().surfaceEnding(chain));
            assertEquals(GL_LINEAR, effect.filter);
            assertEquals(GL_NEAREST, view.getFilter(), "given back by an effect that throws");
            assertTrue(view.isBound());

            view.unbindFrameBuffer();
            ScreenEffectAccess.effects().release(chain);
            view.unload();
        }
        runner.toEmptyScene();
    }

    @Test
    void anEffectWhoseRouteIsRefusedIsAnErrorOnce(SceneRunner runner) {
        runner.engine().expectProblem(ELogLevel.ERROR, "effect half is skipped, the route of its pass 1 is refused");
        EffectScene scene = start(runner);
        scene.effects = scene.enableScreenEffects2D();
        HalfEffect effect = new HalfEffect();
        effect.refused = true;
        scene.effects.add(effect).add(new InvertEffect2D());
        runner.frames(3);
        assertImage(scene, runner.capture(), true, true, "the other effect alone");
        assertFalse(effect.half.isCreated());

        effect.refused = false;
        runner.frames(2);
        assertTrue(effect.half.isCreated(), "drawn again");
        runner.toEmptyScene();
    }

    // As in a released game: the checks of the GL errors build their messages
    static void withoutGLCheck(Runnable run) {
        EngineLog log = Views.engine().log();
        boolean checked = log.isGLErrorCheck();
        log.setGLErrorCheck(false);
        try {
            run.run();
        } finally {
            log.setGLErrorCheck(checked);
        }
    }

    @Test
    void aFadeDrawnAtEachFrameAllocatesNothing(SceneRunner runner) {
        EffectScene scene = start(runner);
        TestClock clock = new TestClock();
        ColorGradingEffect2D grading = new ColorGradingEffect2D();
        ColorVeilEffect2D veil = new ColorVeilEffect2D();
        try (SmallChain small = new SmallChain(runner, scene)) {
            ScreenEffects2D chain = small.effects;
            chain.setClock(clock).add(grading).add(new BlurEffect2D().setRadius(1f)).add(veil);
            small.load();
            chain.transitionTo(new ScreenEffectPreset("night")
                    .setTexture(ColorGradingEffect2D.NAME, ColorGradingEffect2D.LUT, NO_RED_LUT)
                    .set(BlurEffect2D.NAME, BlurEffect2D.RADIUS, 4f)
                    .set(ColorVeilEffect2D.NAME, ColorVeilEffect2D.AMOUNT, 1f), 100_000f);
            clock.delta = 0.5f;
            small.load();
            small.draw(() -> withoutGLCheck(() -> Allocations.assertNoAllocationPerOperation(
                    count -> frames(chain, count), 200)));
            assertEquals(4, chain.lastPasses());
            assertTrue(chain.isTransitioning() && veil.getAmount() > 0f, "drawn while it fades");
            assertNotNull(grading.parameter(ColorGradingEffect2D.LUT).getFromTexture(), "two tables mixed");
        }
        runner.toEmptyScene();
    }

    @Test
    void theChainIsGoneWithTheScene(SceneRunner runner) {
        Map<String, Integer> before = runner.leakSnapshot();
        EffectScene scene = start(runner);
        ScreenEffects2D effects = scene.enableScreenEffects2D();
        scene.effects = effects;
        ScreenEffect2D invert = new InvertEffect2D();
        effects.add(invert).add(new InvertEffect2D("b")).add(new InvertEffect2D("c"));
        runner.frames(2);
        assertEquals(2, effects.surfaceCount());
        // An effect taken out frees what it made
        assertTrue(effects.remove(effects.effect("c")));
        runner.frames(1);

        runner.toEmptyScene();
        assertNull(invert.chain(), "its effects left it");
        assertTrue(effects.effects().isEmpty());
        assertEquals(0, effects.surfaceCount());
        assertThrows(IllegalStateException.class, () -> effects.add(new InvertEffect2D("d")), "released");
        assertThrows(IllegalStateException.class, effects::apply);
        runner.assertNoLeak(before);
    }
}
