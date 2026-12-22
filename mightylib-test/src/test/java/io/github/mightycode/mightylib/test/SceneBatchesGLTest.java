package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.IGUIDrawable;
import io.github.mightycode.mightylib.graphics.gui.SVGDrawable;
import io.github.mightycode.mightylib.graphics.gui.TextureDrawable;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The batches of a scene chosen by its arguments: loaded, preloaded and unloaded as they were asked
@MightySceneTest(config = SceneBatchesGLTest.Config.class, sources = "src/test/resources/texture-unload")
class SceneBatchesGLTest {
    private static final String PAINTING = "unloadedPainting";
    // Of no batch
    private static final String BUTTON = "unloadedButton";

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new TextureUnloadGLTest.Config().get().addPlugin(new SVGRendererGLTest.Plugin());
        }
    }

    // The batch of the painting for the argument "painting" only
    static final class ChoosingScene extends Scene {
        boolean forgets;

        @Override
        protected String[] getInvolvedBatch() {
            return !forgets && Arrays.asList(args()).contains("painting") ? new String[]{"unloadpainting"}
                    : new String[0];
        }

        void preload(Scene next, String... args) {
            sceneManager().preloadScene(next, args);
        }

        void cancelPreload() {
            sceneManager().cancelPreload();
        }
    }

    private static boolean isPaintingLoaded(SceneRunner runner) {
        return runner.engine().engine().resources().getResource(TextureData.class, PAINTING).isLoaded();
    }

    @Test
    void theArgumentsOfASceneChooseItsBatches(SceneRunner runner) {
        runner.start(ChoosingScene::new).untilLoaded();
        assertFalse(isPaintingLoaded(runner), "not asked without the argument");

        runner.start(ChoosingScene::new, "painting").untilLoaded();
        assertTrue(isPaintingLoaded(runner), "asked by the argument");

        runner.start(ChoosingScene::new).untilLoaded();
        runner.engine().loadUntilDone();
        assertFalse(isPaintingLoaded(runner), "unloaded with the scene that asked it");
    }

    @Test
    void whatWasLoadedForASceneIsUnloadedWhateverItAnswersLater(SceneRunner runner) {
        ChoosingScene scene = started(runner, "painting");
        assertTrue(isPaintingLoaded(runner));

        scene.forgets = true;
        runner.start(ChoosingScene::new).untilLoaded();
        runner.engine().loadUntilDone();
        assertFalse(isPaintingLoaded(runner));
    }

    @Test
    void aPreloadKnowsTheArgumentsOfTheScene(SceneRunner runner) {
        ChoosingScene scene = started(runner);
        try (Views.Scope ignored = Views.enter(scene)) {
            scene.preload(new ChoosingScene(), "painting");
        }
        // loadUntilDone does not wait for what is only preloaded
        long end = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (!isPaintingLoaded(runner) && System.nanoTime() < end)
            runner.engine().step();
        assertTrue(isPaintingLoaded(runner), "preloaded");

        scene.cancelPreload();
        runner.engine().loadUntilDone();
        assertFalse(isPaintingLoaded(runner), "nothing else wants it");
    }

    // The warnings about this file of its drawing drawn twice in the scene running
    private static List<String> warningsOf(SceneRunner runner, String file, IGUIDrawable drawable) {
        List<String> warnings = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING && entry.message().contains(file))
                warnings.add(entry.message());
        };
        runner.engine().engine().log().addListener(listener);
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            for (int i = 0; i < 2; ++i)
                runner.captureDrawing(() -> drawable.draw(Views.current().camera2D(), 0, 0, 8, 8, EGUIState.NORMAL));
            drawable.unload();
        } finally {
            runner.engine().engine().log().removeListener(listener);
        }
        return warnings;
    }

    @Test
    void aDrawableOfAFileOutOfTheBatchesOfTheSceneIsWarnedOnce(SceneRunner runner) {
        started(runner, "painting");
        assertEquals(List.of(), warningsOf(runner, PAINTING, new TextureDrawable(PAINTING)), "in the batch");

        started(runner);
        runner.engine().loadUntilDone();
        assertEquals(1, warningsOf(runner, PAINTING, new TextureDrawable(PAINTING)).size(), "in no batch");
        assertEquals(1, warningsOf(runner, BUTTON, new SVGDrawable(BUTTON)).size(), "an SVG file in no batch");
    }

    private static ChoosingScene started(SceneRunner runner, String... args) {
        runner.start(ChoosingScene::new, args).untilLoaded();
        return (ChoosingScene) runner.scene();
    }
}
