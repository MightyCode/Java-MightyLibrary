package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.BloomEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.InvertEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectPreset;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffects2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The bloom read back in the final image (a pixel of the capture is a virtual pixel): a light on a black background,
 * and an interface drawn after apply().
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class BloomEffect2DGLTest {
    static final Color4f WHITE = new Color4f(1f, 1f, 1f, 1f);
    static final Color4f RED = new Color4f(1f, 0f, 0f, 1f);
    // 0.7 of white: 179 of 255
    static final Color4f GREY = new Color4f(179 / 255f, 179 / 255f, 179 / 255f, 1f);
    // Side of the interface, in the top left corner
    static final int HUD = 8;

    public static final class LightScene extends Scene {
        ScreenEffects2D effects;
        final BloomEffect2D bloom = new BloomEffect2D().setStrength(0f);
        RectangleRenderer light;
        RectangleRenderer hud;
        // The pixel of the top left corner of the light
        int x;
        int y;

        @Override
        public void launch(String[] args) {
            Vector2i size = context().getWindow().getInfo().getVirtualSizeRef();
            x = size.x / 2;
            y = size.y / 2;
            light = rectangle(WHITE, x, y, 1);
            hud = rectangle(GREY, 0, 0, HUD);
            effects = enableScreenEffects2D().add(bloom);
        }

        private RectangleRenderer rectangle(Color4f color, int left, int top, int side) {
            RectangleRenderer rectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
            rectangle.setColorMode(color);
            rectangle.setReferenceCamera(screenCamera2D());
            rectangle.setSizePix(side, side);
            rectangle.setPosition(new Vector2f(left, top));
            return rectangle;
        }

        void light(Color4f color, int side) {
            light.setColorMode(color);
            light.setSizePix(side, side);
        }

        void space(ERenderColorSpace space) {
            setColorSpace(space);
        }

        void inSurface(Runnable run) {
            setVirtualScene();
            run.run();
            setAndDisplayRealScene();
        }

        @Override
        public void display() {
            setClearColor(new Color4f(0f, 0f, 0f, 1f));
            setVirtualScene();
            clear();
            light.display();
            effects.apply();
            hud.display();
            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            super.unload();
            light.unload();
            hud.unload();
        }
    }

    private static LightScene start(SceneRunner runner) {
        runner.start(LightScene::new).untilLoaded();
        runner.frames(2);
        LightScene scene = (LightScene) runner.scene();
        // Nothing of the bloom was drawn yet
        scene.bloom.setStrength(1f);
        return scene;
    }

    private static CapturedImage drawn(SceneRunner runner) {
        runner.frames(2);
        return runner.capture();
    }

    private static int red(CapturedImage image, int x, int y) {
        return (image.rgb(x, y) >> 16) & 0xFF;
    }

    private static int green(CapturedImage image, int x, int y) {
        return (image.rgb(x, y) >> 8) & 0xFF;
    }

    // The largest difference of a component between two images
    private static int difference(CapturedImage a, CapturedImage b) {
        assertEquals(a.width(), b.width());
        assertEquals(a.height(), b.height());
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
    void aLonePixelLightsItsNeighborsAndStaysWhite(SceneRunner runner) {
        LightScene scene = start(runner);
        scene.bloom.setStrength(4f).setSpread(3f);
        CapturedImage image = drawn(runner);
        assertEquals(0xFFFFFF, image.rgb(scene.x, scene.y) & 0xFFFFFF, "the light");
        int near = red(image, scene.x + 1, scene.y);
        int far = red(image, scene.x + 6, scene.y);
        assertTrue(near > far && far > 0, "a halo that falls: " + near + " then " + far);
        assertTrue(red(image, scene.x - 1, scene.y) > 0 && red(image, scene.x, scene.y + 1) > 0
                && red(image, scene.x, scene.y - 1) > 0, "on every side");
        assertEquals(0, red(image, scene.x + 100, scene.y), "nothing far away");
        assertEquals(7, scene.effects.lastPasses(), "two per level and the copy back");
        assertEquals(4, scene.effects.surfaceCount(), "three levels and the surface of the chain");
        runner.toEmptyScene();
    }

    @Test
    void aColorBelowTheThresholdChangesNothing(SceneRunner runner) {
        LightScene scene = start(runner);
        scene.light(GREY, 40);
        scene.bloom.setStrength(0f);
        CapturedImage without = drawn(runner);
        assertEquals(0, scene.effects.lastPasses(), "without strength: skipped");
        assertEquals(0, scene.effects.surfaceCount());

        scene.bloom.setStrength(4f).setThreshold(0.75f);
        assertEquals(0, difference(without, drawn(runner)), "below the threshold");
        assertTrue(scene.effects.lastPasses() > 0, "drawn");

        // At the threshold too, even when the glow starts at once
        scene.bloom.setThreshold(179 / 255f).setKnee(0f);
        assertEquals(0, difference(without, drawn(runner)), "at the threshold");
        scene.bloom.setThreshold(178 / 255f);
        assertTrue(difference(without, drawn(runner)) > 0, "just above it");

        // Above it, softly then fully
        scene.bloom.setThreshold(0.5f).setKnee(1f);
        int soft = red(drawn(runner), scene.x - 3, scene.y + 20);
        scene.bloom.setKnee(0f);
        int full = red(drawn(runner), scene.x - 3, scene.y + 20);
        assertTrue(soft > 0 && full > soft, "the knee: " + soft + " then " + full);
        runner.toEmptyScene();
    }

    @Test
    void aPureColorGlowsInItsColorAndTheTintMultipliesTheHalo(SceneRunner runner) {
        LightScene scene = start(runner);
        scene.light(RED, 20);
        CapturedImage image = drawn(runner);
        assertTrue(red(image, scene.x - 3, scene.y + 10) > 20, "a red as bright as a white");
        assertEquals(0, green(image, scene.x - 3, scene.y + 10));

        scene.light(WHITE, 20);
        scene.bloom.setTint(new Color4f(0f, 1f, 0f, 1f));
        image = drawn(runner);
        assertEquals(0, red(image, scene.x - 3, scene.y + 10));
        assertTrue(green(image, scene.x - 3, scene.y + 10) > 20, "a green halo");
        runner.toEmptyScene();
    }

    // The spread goes from a level to the next one without a jump
    @Test
    void theHaloFollowsItsSpreadWithoutAJump(SceneRunner runner) {
        LightScene scene = start(runner);
        scene.light(WHITE, 30);
        scene.bloom.setSpread(3f);
        CapturedImage three = drawn(runner);
        int near = red(three, scene.x - 2, scene.y + 15);
        assertTrue(near > 20 && near < 250, "a halo that is not saturated: " + near);
        scene.bloom.setSpread(3.001f);
        CapturedImage more = drawn(runner);
        assertTrue(difference(three, more) <= 3, "one more level: " + difference(three, more));
        scene.bloom.setSpread(5f);
        CapturedImage wide = drawn(runner);
        assertTrue(red(wide, scene.x - 50, scene.y + 15) > red(three, scene.x - 50, scene.y + 15), "farther");
        runner.toEmptyScene();
    }

    @Test
    void theInterfaceIsOutOfTheHaloAndTheColorSpacesAgree(SceneRunner runner) {
        LightScene scene = start(runner);
        scene.light(WHITE, 30);
        scene.bloom.setThreshold(0f).setStrength(4f);
        scene.space(ERenderColorSpace.GAMMA);
        CapturedImage gamma = drawn(runner);
        for (int i = 0; i < HUD; ++i)
            assertEquals(179, red(gamma, i, i), 1, "the interface");
        assertTrue(red(gamma, HUD + 2, HUD + 2) <= 60, "it does not glow");

        scene.space(ERenderColorSpace.LINEAR);
        CapturedImage linear = drawn(runner);
        assertTrue(difference(gamma, linear) <= 1, "GAMMA and LINEAR: " + difference(gamma, linear));
        runner.toEmptyScene();
    }

    @Test
    void aFadeOfTheBloomAllocatesNothing(SceneRunner runner) {
        LightScene scene = start(runner);
        scene.effects.add(new InvertEffect2D());
        scene.effects.transitionTo(new ScreenEffectPreset("night").set(BloomEffect2D.NAME, BloomEffect2D.SPREAD, 5f)
                .set(BloomEffect2D.NAME, BloomEffect2D.THRESHOLD, 0.2f)
                .setColor(BloomEffect2D.NAME, BloomEffect2D.TINT, RED), 100_000f);
        ScreenEffects2DGLTest.TestClock clock = new ScreenEffects2DGLTest.TestClock();
        clock.delta = 0.5f;
        scene.effects.setClock(clock);
        runner.frames(2);
        try (Views.Scope ignored = Views.enter(scene)) {
            scene.inSurface(() -> {
                ScreenEffects2DGLTest.withoutGLCheck(() -> Allocations.assertNoAllocationPerOperation(
                        count -> ScreenEffects2DGLTest.frames(scene.effects, count), 200));
                assertEquals(11, scene.effects.lastPasses(), "five levels, the last one in part, and the inversion");
                assertTrue(scene.effects.isTransitioning());
            });
        }
        runner.toEmptyScene();
    }

    @Test
    void itsLevelsAreGoneWithTheScene(SceneRunner runner) {
        Map<String, Integer> before = runner.leakSnapshot();
        LightScene scene = start(runner);
        scene.bloom.setSpread(BloomEffect2D.MAX_SPREAD);
        runner.frames(2);
        assertTrue(scene.effects.surfaceCount() > 5);
        runner.toEmptyScene();
        assertEquals(0, scene.effects.surfaceCount());
        runner.assertNoLeak(before);
    }
}
