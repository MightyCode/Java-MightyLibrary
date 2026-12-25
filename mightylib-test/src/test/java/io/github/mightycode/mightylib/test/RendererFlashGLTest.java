package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.renderer.IFlashable;
import io.github.mightycode.mightylib.graphics.renderer.Renderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static io.github.mightycode.mightylib.test.BatchPictures.*;
import static org.junit.jupiter.api.Assertions.*;

// The flash of the sprites (IFlashable): alone and in the batch, after the tint, before the light, its alpha kept
@MightySceneTest(config = SceneRunnerTest.Config.class)
class RendererFlashGLTest {
    private static final Color4f WHITE = new Color4f(1f, 1f, 1f, 1f);
    private static final EBatch2DMode[] MODES = {EBatch2DMode.OFF, EBatch2DMode.ORPHAN, EBatch2DMode.INSTANCED};

    // Dark and opaque on the left, transparent on the right (where its color is dark too)
    private static Pattern halfClear() {
        return new Pattern((x, y) -> x < Pattern.SIZE / 2 ? 0x0A141EFF : 0x0A141E00);
    }

    private static Animation2DRenderer animation(Pattern pattern, float x, float y) {
        Animation2DRenderer animation = new Animation2DRenderer(EngineResources.TEXTURE_2D);
        animation.setMainTextureChannel(pattern);
        animation.setScale(new Vector3f(90, 70, 1));
        animation.setPosition(new Vector2f(x, y));
        return animation;
    }

    private static RectangleRenderer rectangle(Pattern pattern, float x, float y) {
        RectangleRenderer rectangle = new RectangleRenderer(EngineResources.TEXTURE_2D);
        rectangle.setMainTextureChannel(pattern);
        rectangle.setSizePix(90, 70);
        rectangle.setPosition(new Vector2f(x, y));
        return rectangle;
    }

    // The colors of the drawing other than its background
    private static Set<Integer> colorsOf(CapturedDrawing drawing) {
        Set<Integer> colors = new TreeSet<>();
        for (int y = 0; y < drawing.height(); ++y) {
            for (int x = 0; x < drawing.width(); ++x)
                colors.add(drawing.image().rgb(x, y));
        }
        colors.remove(drawing.background());
        return colors;
    }

    private static void assertRgb(int expected, int actual, String what) {
        for (int shift = 0; shift <= 16; shift += 8) {
            if (Math.abs(((expected >> shift) & 0xFF) - ((actual >> shift) & 0xFF)) > 1)
                fail(what + ": " + String.format("%06X instead of %06X", actual, expected));
        }
    }

    // The only color drawn
    private static int onlyColor(CapturedDrawing drawing, String what) {
        Set<Integer> colors = colorsOf(drawing);
        assertEquals(1, colors.size(), what + ": colors " + colors);
        return colors.iterator().next();
    }

    // Sprites of amounts 0, 0.5 and 1 among sprites that do not flash: the same picture, in one call
    @Test
    void theFlashIsTheSameAloneAndInTheBatch(SceneRunner runner) {
        inScene(runner, scene -> {
            float[] amounts = {0f, 0.5f, 1f};
            Color4f[] colors = {WHITE, new Color4f(1f, 0.3f, 0.1f, 1f)};
            List<Renderer> renderers = new ArrayList<>();
            Pattern pattern;
            try (Views.Scope ignored = Views.enter(scene)) {
                pattern = new Pattern();
                for (int i = 0; i < 12; ++i) {
                    float x = 60 + (i % 6) * 110, y = 120 + (i / 6) * 120;
                    Renderer renderer = i % 2 == 0 ? animation(pattern, x, y) : rectangle(pattern, x, y);
                    if (i % 4 != 3)
                        ((IFlashable) renderer).setFlash(colors[i / 6], amounts[i % 3]);
                    renderers.add(renderer);
                }
            }
            runner.frames(5);

            try (Views.Scope ignored = Views.enter(scene)) {
                new Capture(runner).assertEveryModeDrawsTheSame(() -> renderers.forEach(Renderer::display));
                assertEquals(renderers.size(), scene.batch2D().lastFrameDraws());
                assertEquals(1, scene.batch2D().lastFrameDrawCalls(), "the flash does not break the batch");

                renderers.forEach(Renderer::unload);
                pattern.delete();
            }
        });
    }

    // White alone on the dark texels, nothing on the transparent ones, whatever the way it is drawn; the tint before it;
    // cleared, the sprite as before
    @Test
    void aFullFlashIsItsColorWhereTheSpriteIs(SceneRunner runner) {
        inScene(runner, scene -> {
            try (Views.Scope ignored = Views.enter(scene)) {
                Pattern pattern = halfClear();
                Capture capture = new Capture(runner);
                Animation2DRenderer animation = animation(pattern, 200, 200);
                RectangleRenderer rectangle = rectangle(pattern, 200, 200);
                rectangle.setTint(new Color4f(0f, 1f, 0f, 1f));
                for (Renderer renderer : new Renderer[]{animation, rectangle}) {
                    for (EBatch2DMode mode : MODES) {
                        String what = renderer.getClass().getSimpleName() + " " + mode;
                        Views.engine().setBatch2DMode(mode);
                        CapturedDrawing before = capture.draw(renderer::display);
                        assertTrue(before.drawnPixels() > 1000, what);

                        ((IFlashable) renderer).setFlash(WHITE, 1f);
                        CapturedDrawing flashed = capture.draw(renderer::display);
                        assertEquals(Set.of(0xFFFFFF), colorsOf(flashed), what);
                        assertEquals(before.drawnPixels(), flashed.drawnPixels(), what);

                        ((IFlashable) renderer).clearFlash();
                        capture.assertSame(before, capture.draw(renderer::display), SAME, what + " cleared");
                    }
                    renderer.unload();
                }
                pattern.delete();
            }
        });
    }

    // The tint first, then the color of the flash mixed: 128 / 255 of blue over an orange sprite. The alpha of the
    // sprite is the one of the drawing: half of it over the background
    @Test
    void theFlashIsMixedAfterTheTintAndKeepsTheAlpha(SceneRunner runner) {
        inScene(runner, scene -> {
            try (Views.Scope ignored = Views.enter(scene)) {
                Pattern white = new Pattern((x, y) -> 0xFFFFFFFF);
                Pattern halfAlpha = new Pattern((x, y) -> 0xFFFFFF80);
                Capture capture = new Capture(runner);
                RectangleRenderer tinted = rectangle(white, 200, 200);
                tinted.setTint(new Color4f(1f, 128 / 255f, 0f, 1f));
                tinted.setFlash(new Color4f(0f, 0f, 1f, 1f), 0.5f);
                RectangleRenderer clear = rectangle(halfAlpha, 200, 200);
                clear.setTint(new Color4f(0f, 0f, 0f, 1f));
                clear.setFlash(WHITE, 1f);
                for (EBatch2DMode mode : MODES) {
                    Views.engine().setBatch2DMode(mode);
                    assertRgb(0x7F4080, onlyColor(capture.draw(tinted::display), "tinted " + mode), "tinted " + mode);
                    CapturedDrawing half = runner.captureDrawing(0x000000, clear::display);
                    assertRgb(0x808080, onlyColor(half, "half " + mode), "half " + mode);
                }
                tinted.unload();
                clear.unload();
                white.delete();
                halfAlpha.delete();
            }
        });
    }

    // A program that reads no flash: a rectangle of color is drawn as without it, in the batch too (its batch program is
    // the one of the sprites)
    @Test
    void aRectangleOfColorIgnoresTheFlash(SceneRunner runner) {
        inScene(runner, scene -> {
            try (Views.Scope ignored = Views.enter(scene)) {
                Capture capture = new Capture(runner);
                RectangleRenderer rectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
                rectangle.setColorMode(new Color4f(0f, 128 / 255f, 1f, 1f));
                rectangle.setSizePix(90, 70);
                rectangle.setPosition(new Vector2f(200, 200));
                rectangle.setFlash(WHITE, 1f);
                for (EBatch2DMode mode : MODES) {
                    Views.engine().setBatch2DMode(mode);
                    assertRgb(0x0080FF, onlyColor(capture.draw(rectangle::display), mode.toString()), mode.toString());
                }
                rectangle.unload();
            }
        });
    }

    static ERenderColorSpace colorSpace = ERenderColorSpace.INHERIT;

    // Two sprites in the dark (black ambient) flashed whole: the left one lit like the world, the right one not; below
    // the right one, a sprite not lit half flashed
    public static final class DarkScene extends Scene {
        static final Color4f FLASH = new Color4f(1f, 128 / 255f, 51 / 255f, 1f);
        private Pattern pattern;
        private RectangleRenderer inTheDark;
        private RectangleRenderer emissive;
        private RectangleRenderer half;

        @Override
        public void launch(String[] args) {
            setColorSpace(colorSpace);
            enableLighting2D().setAmbient(new Color4f(0f, 0f, 0f, 1f));
            pattern = new Pattern();
            inTheDark = rectangle(pattern, 100, 100);
            inTheDark.setFlash(FLASH, 1f);
            emissive = rectangle(pattern, 300, 100);
            emissive.setLightReception(ELightReception2D.NONE);
            emissive.setFlash(FLASH, 1f);
            half = rectangle(pattern, 300, 200);
            half.setLightReception(ELightReception2D.NONE);
            half.setFlash(FLASH, 0.5f);
        }

        @Override
        public void display() {
            setVirtualScene();
            clear();
            inTheDark.display();
            emissive.display();
            half.display();
            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            super.unload();
            inTheDark.unload();
            emissive.unload();
            half.unload();
            pattern.delete();
        }
    }

    // The flash is lit like its sprite: black in the dark, its color without the light, in both color spaces; between 0
    // and 1 it is the same alone (the first mode) and in the batch
    @Test
    void theFlashIsBeforeTheLight(SceneRunner runner) {
        try {
            for (ERenderColorSpace space : new ERenderColorSpace[]{ERenderColorSpace.GAMMA, ERenderColorSpace.LINEAR}) {
                colorSpace = space;
                runner.start(DarkScene::new).untilLoaded();
                int alone = -1;
                for (EBatch2DMode mode : MODES) {
                    try (Views.Scope ignored = Views.enter(runner.scene())) {
                        Views.engine().setBatch2DMode(mode);
                    }
                    runner.frames(2);
                    CapturedImage image = runner.capture();
                    assertRgb(0x000000, image.rgb(145, 135), space + " " + mode + " in the dark");
                    assertRgb(0xFF8033, image.rgb(345, 135), space + " " + mode + " not lit");
                    int half = image.rgb(345, 235);
                    if (mode == EBatch2DMode.OFF)
                        alone = half;
                    assertRgb(alone, half, space + " " + mode + " half");
                }
                try (Views.Scope ignored = Views.enter(runner.scene())) {
                    Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                }
                runner.toEmptyScene();
            }
        } finally {
            colorSpace = ERenderColorSpace.INHERIT;
        }
    }
}
