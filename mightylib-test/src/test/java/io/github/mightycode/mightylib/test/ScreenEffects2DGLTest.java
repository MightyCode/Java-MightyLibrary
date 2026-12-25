package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ColorGradingEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ColorVeilEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.InvertEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffects2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.VignetteEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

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

    public static final class EffectScene extends Scene {
        ScreenEffects2D effects;
        RectangleRenderer world;
        RectangleRenderer hud;
        int width;
        int height;
        // Calls of apply() between the world and the interface
        int applies;

        @Override
        public void launch(String[] args) {
            Vector2i size = context().getWindow().getInfo().getVirtualSizeRef();
            width = size.x;
            height = size.y;
            world = rectangle(WORLD, 0f, 0f, width / 2f, height);
            hud = rectangle(INTERFACE, width / 2f, 0f, width / 2f, height / 2f);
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
            for (int i = 0; i < applies; ++i)
                effects.apply();
            hud.display();
            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            super.unload();
            world.unload();
            hud.unload();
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
