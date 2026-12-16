package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scenes.TemplateSceneLoading;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of the page about the life cycle of a scene runs with its files (assets/lifecycle of its jar): launched,
// it draws its squares with the texture made in init; left after its launch or while it still loads, that texture
// is gone. The kit fails the test on an ERROR or a leak
@MightySceneTest(config = SceneLifeCycleTest.Config.class)
class SceneLifeCycleTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return SceneLifeCycle.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    // The example kept on its loading scene: it is left before its launch
    static final class HeldSceneLifeCycle extends SceneLifeCycle {
        @Override
        protected TemplateSceneLoading createLoadingScene(String[] args) {
            return new HeldLoading();
        }
    }

    static final class HeldLoading extends TemplateSceneLoading {
        HeldLoading() {
            addElementToLoad(() -> false);
        }
    }

    private static boolean generatedTextureExists(SceneRunner runner) {
        return runner.engine().supply(() -> runner.engine().resources()
                .isExistingResource(TextureData.class, SceneLifeCycle.GENERATED_TEXTURE));
    }

    @Test
    void theSceneDrawsItsSquaresWithTheTextureOfInit(SceneRunner runner) {
        runner.start(SceneLifeCycle::new).untilLoaded().frames(3);
        SceneLifeCycle scene = (SceneLifeCycle) runner.scene();

        assertEquals(2, scene.squares().size(), "one square per entry of the JSON file");
        assertTrue(generatedTextureExists(runner));
    }

    @Test
    void aSceneLeftReleasesTheTextureOfInit(SceneRunner runner) {
        runner.start(SceneLifeCycle::new).untilLoaded().frames(2);
        SceneLifeCycle scene = (SceneLifeCycle) runner.scene();

        runner.toEmptyScene().untilLoaded().frames(2);
        assertTrue(scene.squares().isEmpty(), "unload releases the squares");
        assertFalse(generatedTextureExists(runner), "release deletes the texture");
    }

    @Test
    void aSceneLeftWhileItLoadsReleasesTheTextureOfInit(SceneRunner runner) {
        HeldSceneLifeCycle held = new HeldSceneLifeCycle();
        runner.start(() -> held).frames(3);
        assertTrue(generatedTextureExists(runner), "init has run");
        assertTrue(held.squares().isEmpty(), "never launched");

        runner.toEmptyScene().untilLoaded().frames(2);
        assertFalse(generatedTextureExists(runner), "release deletes the texture, without launch nor unload");
    }
}
