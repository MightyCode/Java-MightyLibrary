package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scenes.Scene;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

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

    private static ChoosingScene started(SceneRunner runner, String... args) {
        runner.start(ChoosingScene::new, args).untilLoaded();
        return (ChoosingScene) runner.scene();
    }
}
