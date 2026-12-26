package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Renderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.*;

/**
 * What a running scene asks for the first time (nothing held it before): not drawn until it is loaded, never by its
 * fallback; the fallback shows what failed.
 */
@MightySceneTest(config = LateLoadingGLTest.Config.class, sources = "src/test/resources/late-loading",
        strictResources = false)
class LateLoadingGLTest {
    private static final String BATCH = "latepicture";

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new SceneRunnerTest.Config().get()
                    .setResourcesLoadingMethod(new Resources.BatchResourcesMethod("latestart"));
        }
    }

    private static final EBatch2DMode[] MODES = {EBatch2DMode.OFF, EBatch2DMode.ORPHAN};

    private static void place(RectangleRenderer rectangle) {
        rectangle.setSizePix(60, 40);
        rectangle.setPosition(new Vector2f(100, 80));
    }

    // The same drawing alone and in the batch, before its resource is there then once it is
    private static void assertDrawnOnceLoaded(SceneRunner runner, Scene scene, Renderer renderer, String batch) {
        for (EBatch2DMode mode : MODES)
            assertEquals(0, draw(runner, scene, renderer, mode).drawnPixels(), "nothing while it loads, " + mode);

        run(scene, () -> Views.engine().resources().loadBatch(batch));
        runner.engine().loadUntilDone();
        runner.frames(3);
        for (EBatch2DMode mode : MODES) {
            CapturedDrawing drawing = draw(runner, scene, renderer, mode);
            assertTrue(drawing.drawnPixels() > 0, "drawn once loaded, " + mode);
            assertEquals(0, magentaPixels(drawing));
        }

        run(scene, () -> {
            renderer.unload();
            Views.engine().resources().unloadBatch(batch);
        });
        runner.engine().loadUntilDone();
    }

    private static CapturedDrawing draw(SceneRunner runner, Scene scene, Renderer renderer, EBatch2DMode mode) {
        run(scene, () -> Views.engine().setBatch2DMode(mode));
        return runner.captureDrawing(renderer::display);
    }

    private static int magentaPixels(CapturedDrawing drawing) {
        int count = 0;
        for (int y = 0; y < drawing.height(); ++y) {
            for (int x = 0; x < drawing.width(); ++x) {
                int rgb = drawing.image().rgb(x, y);
                if (((rgb >> 16) & 0xFF) > 200 && ((rgb >> 8) & 0xFF) < 60 && (rgb & 0xFF) > 200)
                    ++count;
            }
        }
        return count;
    }

    private static void run(Scene scene, Runnable action) {
        try (Views.Scope ignored = Views.enter(scene)) {
            action.run();
        }
    }

    private static <T> T get(Scene scene, Supplier<T> value) {
        try (Views.Scope ignored = Views.enter(scene)) {
            return value.get();
        }
    }

    // Under MULTIPLY and NONE a transparent texture would darken: the draw is skipped
    @Test
    void aTextureIsNotDrawnWhileItLoads(SceneRunner runner) {
        inScene(runner, scene -> {
            for (EBlendMode blend : new EBlendMode[]{EBlendMode.ALPHA, EBlendMode.MULTIPLY, EBlendMode.NONE}) {
                RectangleRenderer rectangle = get(scene, () -> {
                    RectangleRenderer made = new RectangleRenderer(EngineResources.TEXTURE_2D);
                    made.setMainTextureChannel("latePicture");
                    made.setBlendMode(blend);
                    place(made);
                    return made;
                });
                assertDrawnOnceLoaded(runner, scene, rectangle, BATCH);
            }
        });
    }

    @Test
    void aProgramIsNotReplacedWhileItIsBuilt(SceneRunner runner) {
        inScene(runner, scene -> {
            RectangleRenderer rectangle = get(scene, () -> {
                RectangleRenderer made = new RectangleRenderer("lateShape2D");
                made.setColorMode(new Color4f(0f, 1f, 0f, 1f));
                place(made);
                return made;
            });
            assertDrawnOnceLoaded(runner, scene, rectangle, BATCH);
        });
    }

    // Laid out with the fallback font meanwhile: a layout made from its size has something to read
    @Test
    void aTextIsMeasuredButNotDrawnWhileItsFontLoads(SceneRunner runner) {
        inScene(runner, scene -> {
            Text text = get(scene, () -> {
                Text made = new Text();
                made.setFont("engineSansBold").setFontSize(24).setColor(new Color4f(1f, 1f, 1f, 1f))
                        .setPosition(new Vector2f(60, 60)).setText("Late");
                return made;
            });
            assertTrue(text.size().x > 0 && text.size().y > 0);
            assertDrawnOnceLoaded(runner, scene, text, BATCH);
        });
    }

    // Without an update after the loading (a paused scene): the display reads the frame itself
    @Test
    void anAnimationIsNotDrawnWhileItsSetLoads(SceneRunner runner) {
        inScene(runner, scene -> {
            Animation2DRenderer animation = get(scene, () -> {
                Animator animator = new Animator(Views.engine().resources().getResource(AnimationSetData.class,
                        "lateSprite"));
                animator.play("still");
                Animation2DRenderer made = new Animation2DRenderer(EngineResources.TEXTURE_2D);
                made.init(animator);
                made.setPosition(new Vector2f(100, 80));
                return made;
            });
            assertDrawnOnceLoaded(runner, scene, animation, "lateset");
        });
    }

    // Nothing loads them: they would stay missing without a word. A texture by its GL element, the others by
    // their data; each reported once by engine, so these belong to this test
    @Test
    void whatNothingLoadsIsReported(SceneRunner runner) {
        for (String name : new String[]{"forgottenPicture", "engineSansItalic", "forgottenSprite"})
            runner.engine().expectProblem(ELogLevel.WARNING, name + " is drawn but nothing loads it");
        inScene(runner, scene -> {
            List<Renderer> renderers = get(scene, () -> {
                RectangleRenderer rectangle = new RectangleRenderer(EngineResources.TEXTURE_2D);
                rectangle.setMainTextureChannel("forgottenPicture");
                place(rectangle);
                Text text = new Text();
                text.setFont("engineSansItalic").setText("Late");
                Animator animator = new Animator(Views.engine().resources().getResource(AnimationSetData.class,
                        "forgottenSprite"));
                animator.play("still");
                Animation2DRenderer animation = new Animation2DRenderer(EngineResources.TEXTURE_2D);
                animation.init(animator);
                return List.of(rectangle, text, animation);
            });
            for (Renderer renderer : renderers)
                draw(runner, scene, renderer, EBatch2DMode.OFF);
            runner.frames(2);
            run(scene, () -> renderers.forEach(Renderer::unload));
        });
    }

    @Test
    void aFailedTextureIsDrawnByItsFallback(SceneRunner runner) {
        runner.engine().expectProblem(ELogLevel.WARNING, "lateMissing");
        inScene(runner, scene -> {
            RectangleRenderer rectangle = get(scene, () -> {
                Views.engine().resources().addResourceAndSetUp(TextureData.class,
                        new TextureData("lateMissing", "textures/missing/lateMissing.png"));
                RectangleRenderer made = new RectangleRenderer(EngineResources.TEXTURE_2D);
                made.setMainTextureChannel("lateMissing");
                place(made);
                return made;
            });
            runner.engine().loadUntilDone();
            runner.frames(3);
            for (EBatch2DMode mode : MODES)
                assertTrue(magentaPixels(draw(runner, scene, rectangle, mode)) > 0, "the checkerboard, " + mode);

            run(scene, () -> {
                rectangle.unload();
                Views.engine().resources().deleteResource(TextureData.class, "lateMissing");
            });
        });
    }
}
