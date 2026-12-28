package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Renderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.BloomEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffects2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/*
 * What the draws of a view give as glowing (Material.setGlow), read in the final image by the halo of a bloom whose
 * threshold is 1 (the bright colors of the image give nothing): rectangles drawn in the order they were added, on
 * black, a pixel of the capture a virtual pixel.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class GlowGLTest {
    private static final Color4f WHITE = new Color4f(1f, 1f, 1f, 1f);
    private static final Color4f BLACK = new Color4f(0f, 0f, 0f, 1f);
    private static final Color4f DARK = new Color4f(0.3f, 0.3f, 0.3f, 1f);

    public static final class GlowScene extends Scene {
        ScreenEffects2D effects;
        final BloomEffect2D bloom = new BloomEffect2D().setThreshold(1f).setSpread(3f);
        final List<RectangleRenderer> draws = new ArrayList<>();
        // Cleared again before this draw
        int clearedBefore = -1;

        @Override
        public void launch(String[] args) {
            effects = enableScreenEffects2D().add(bloom);
        }

        // Called out of the scene too
        RectangleRenderer add(Color4f color, int left, int top, int width, int height) {
            try (Views.Scope ignored = Views.enter(this)) {
                RectangleRenderer rectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
                rectangle.setColorMode(color);
                rectangle.setReferenceCamera(screenCamera2D());
                rectangle.setSizePix(width, height);
                rectangle.setPosition(new Vector2f(left, top));
                draws.add(rectangle);
                return rectangle;
            }
        }

        void space(ERenderColorSpace space) {
            setColorSpace(space);
        }

        void dark() {
            try (Views.Scope ignored = Views.enter(this)) {
                enableLighting2D().setAmbient(BLACK);
            }
        }

        @Override
        public void display() {
            setClearColor(BLACK);
            setVirtualScene();
            clear();
            for (int i = 0; i < draws.size(); ++i) {
                if (i == clearedBefore)
                    clear();
                draws.get(i).display();
            }
            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            super.unload();
            draws.forEach(Renderer::unload);
        }
    }

    private static GlowScene start(SceneRunner runner) {
        runner.start(GlowScene::new).untilLoaded();
        return (GlowScene) runner.scene();
    }

    private static CapturedImage drawn(SceneRunner runner) {
        // The programs asked by the first frame are loaded for the next ones
        runner.frames(3);
        return runner.capture();
    }

    private static int red(CapturedImage image, int x, int y) {
        return (image.rgb(x, y) >> 16) & 0xFF;
    }

    @Test
    void onlyTheDrawsThatGlowHaveAHalo(SceneRunner runner) {
        GlowScene scene = start(runner);
        RectangleRenderer chosen = scene.add(WHITE, 60, 60, 16, 16);
        scene.add(WHITE, 160, 60, 16, 16);
        CapturedImage image = drawn(runner);
        assertEquals(0, scene.effects.lastPasses(), "nothing glows: skipped");
        assertEquals(0, scene.effects.surfaceCount(), "nothing made");
        assertFalse(scene.effects.lastGlow());
        assertEquals(0, red(image, 79, 68));

        chosen.setGlow(1f);
        image = drawn(runner);
        assertTrue(scene.effects.lastGlow());
        assertTrue(red(image, 79, 68) > 40, "beside the one that glows: " + red(image, 79, 68));
        assertEquals(0, red(image, 179, 68), "beside the other, as white");
        assertEquals(0, red(image, 157, 68));

        // No longer: nothing of the frames before stays
        chosen.setGlow(0f);
        image = drawn(runner);
        assertFalse(scene.effects.lastGlow());
        assertEquals(0, red(image, 79, 68));
        runner.toEmptyScene();
    }

    @Test
    void theGlowIsAsStrongAsAskedWhateverTheColorDrawn(SceneRunner runner) {
        GlowScene scene = start(runner);
        RectangleRenderer small = scene.add(WHITE, 60, 60, 2, 2);
        small.setGlow(1f);
        int weak = red(drawn(runner), 66, 61);
        small.setGlow(12f);
        int strong = red(drawn(runner), 66, 61);
        assertTrue(strong > weak + 40, "a small source: " + weak + " then " + strong);

        // A dark color, far under any threshold
        small.setGlow(0f);
        RectangleRenderer dark = scene.add(DARK, 160, 60, 16, 16);
        dark.setGlow(4f);
        CapturedImage image = drawn(runner);
        assertTrue(red(image, 179, 68) > 20, "a dark color glows too: " + red(image, 179, 68));
        assertThrows(IllegalArgumentException.class, () -> dark.setGlow(-1f));
        assertThrows(IllegalArgumentException.class, () -> dark.setGlow(Float.NaN));
        runner.toEmptyScene();
    }

    // The halo goes on around the shape drawn, the same on its two ends and on its two sides
    @Test
    void theHaloFollowsALongSource(SceneRunner runner) {
        GlowScene scene = start(runner);
        // On pixels of the third level (8 pixels): the levels are even around it
        scene.add(WHITE, 64, 80, 96, 16).setGlow(1f);
        CapturedImage image = drawn(runner);
        for (int away = 1; away <= 12; away += 3) {
            assertEquals(red(image, 63 - away, 88), red(image, 160 + away, 88), 3, "its ends, at " + away);
            assertEquals(red(image, 112, 79 - away), red(image, 112, 96 + away), 3, "its sides, at " + away);
            assertTrue(red(image, 112, 79 - away) > 0 && red(image, 63 - away, 88) > 0, "lit, at " + away);
        }
        assertEquals(red(image, 80, 76), red(image, 140, 76), 3, "even along it");
        runner.toEmptyScene();
    }

    @Test
    void whatIsDrawnOverAGlowHidesIt(SceneRunner runner) {
        GlowScene scene = start(runner);
        scene.add(WHITE, 60, 60, 16, 16).setGlow(1f);
        int alone = red(drawn(runner), 79, 68);
        RectangleRenderer over = scene.add(new Color4f(0f, 0f, 0f, 0.5f), 60, 60, 16, 16);
        int veiled = red(drawn(runner), 79, 68);
        assertTrue(veiled > 0 && veiled < alone, "half hidden: " + alone + " then " + veiled);
        over.setColorMode(BLACK);
        assertEquals(0, red(drawn(runner), 79, 68), "hidden");

        // Multiplied by white, nothing changes, its glow neither
        over.setColorMode(WHITE);
        over.setBlendMode(EBlendMode.MULTIPLY);
        assertEquals(alone, red(drawn(runner), 79, 68), 1, "tinted");
        over.setBlendMode(EBlendMode.ADDITIVE);
        over.setColorMode(BLACK);
        assertEquals(alone, red(drawn(runner), 79, 68), 1, "light added");
        runner.toEmptyScene();
    }

    @Test
    void aGlowNeedsNoLight(SceneRunner runner) {
        GlowScene scene = start(runner);
        scene.dark();
        RectangleRenderer lamp = scene.add(WHITE, 60, 60, 16, 16);
        lamp.setLightReception(ELightReception2D.FULL);
        lamp.setGlow(1f);
        CapturedImage image = drawn(runner);
        assertTrue(red(image, 79, 68) > 40, "in the dark: " + red(image, 79, 68));
        runner.toEmptyScene();
    }

    @Test
    void aClearErasesTheGlow(SceneRunner runner) {
        GlowScene scene = start(runner);
        scene.add(WHITE, 60, 60, 16, 16).setGlow(1f);
        scene.add(WHITE, 160, 60, 16, 16).setGlow(1f);
        scene.clearedBefore = 1;
        CapturedImage image = drawn(runner);
        assertEquals(0, red(image, 79, 68), "drawn before the clear");
        assertTrue(red(image, 179, 68) > 40, "drawn after it");
        runner.toEmptyScene();
    }

    @Test
    void theSameAloneAsBatchedInGammaAsInLinear(SceneRunner runner) {
        GlowScene scene = start(runner);
        scene.add(DARK, 0, 0, 200, 150);
        scene.add(new Color4f(1f, 0.5f, 0.2f, 1f), 60, 60, 16, 16).setGlow(2f);
        scene.add(WHITE, 64, 64, 8, 8);
        CapturedImage batched = drawn(runner);
        EBatch2DMode mode = runner.engine().engine().batch2DMode();
        runner.engine().engine().setBatch2DMode(EBatch2DMode.OFF);
        try {
            assertEquals(0, difference(batched, drawn(runner)), "drawn alone");
        } finally {
            runner.engine().engine().setBatch2DMode(mode);
        }
        scene.space(ERenderColorSpace.LINEAR);
        CapturedImage linear = drawn(runner);
        scene.space(ERenderColorSpace.GAMMA);
        assertTrue(difference(linear, drawn(runner)) <= 1);
        runner.toEmptyScene();
    }

    private static int difference(CapturedImage a, CapturedImage b) {
        int most = 0;
        for (int y = 0; y < a.height(); ++y) {
            for (int x = 0; x < a.width(); ++x) {
                for (int shift = 0; shift <= 16; shift += 8)
                    most = Math.max(most, Math.abs(((a.rgb(x, y) >> shift) & 0xFF) - ((b.rgb(x, y) >> shift) & 0xFF)));
            }
        }
        return most;
    }

    @Test
    void itsImageIsMadeForAnEffectThatReadsItAndGoesWithTheScene(SceneRunner runner) {
        Map<String, Integer> before = runner.leakSnapshot();
        GlowScene scene = start(runner);
        scene.add(WHITE, 60, 60, 16, 16).setGlow(1f);
        scene.bloom.setEnabled(false);
        drawn(runner);
        assertEquals(0, scene.effects.surfaceCount(), "no effect reads it");
        scene.bloom.setEnabled(true);
        drawn(runner);
        assertEquals(5, scene.effects.surfaceCount(), "three levels, the surface of the chain and the glow");
        runner.toEmptyScene();
        assertEquals(0, scene.effects.surfaceCount());
        runner.assertNoLeak(before);
    }
}
