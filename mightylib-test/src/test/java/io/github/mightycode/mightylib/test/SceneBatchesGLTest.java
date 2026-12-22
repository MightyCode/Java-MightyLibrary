package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.TextureDrawable;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The batches of a scene chosen by its arguments: loaded, preloaded and unloaded as they were asked
@MightySceneTest(config = TextureUnloadGLTest.Config.class, sources = "src/test/resources/texture-unload")
class SceneBatchesGLTest {
    private static final String PAINTING = "unloadedPainting";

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
        runner.engine().loadUntilDone();
        assertTrue(isPaintingLoaded(runner), "preloaded");

        scene.cancelPreload();
        runner.engine().loadUntilDone();
        assertFalse(isPaintingLoaded(runner), "nothing else wants it");
    }

    // The warnings of a drawing of the painting drawn twice in the scene running
    private static List<String> warningsOfADrawable(SceneRunner runner) {
        List<String> warnings = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING && entry.message().contains(PAINTING))
                warnings.add(entry.message());
        };
        runner.engine().engine().log().addListener(listener);
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            TextureDrawable drawable = new TextureDrawable(PAINTING);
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
        assertEquals(List.of(), warningsOfADrawable(runner), "in the batch");

        started(runner);
        runner.engine().loadUntilDone();
        assertEquals(1, warningsOfADrawable(runner).size(), "in no batch");
    }

    private static ChoosingScene started(SceneRunner runner, String... args) {
        runner.start(ChoosingScene::new, args).untilLoaded();
        return (ChoosingScene) runner.scene();
    }
}
