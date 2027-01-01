package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.ESurfaceResolution;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The option of the guide Pixel-perfect display changes the surface of the window while the game runs, and works in an
// engine without window
@MightySceneTest(config = SmoothScrollingTest.Config.class)
class SmoothScrollingTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return SmoothScrolling.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    @Test
    void thePlayerChoosesTheScrolling(SceneRunner runner) {
        runner.start(Platformer::new).untilLoaded().frames(2);
        EngineOptions options = runner.engine().engine().options();
        WindowInfo window = runner.scene().context().getWindow().getInfo();
        assertEquals(1, window.getSurfaceScale());

        runner.engine().run(() -> options.set(SmoothScrolling.SMOOTH_SCROLLING, true));
        runner.frames(2);
        assertEquals(ESurfaceResolution.WINDOW, window.getSurfaceResolution());
        assertEquals(2, window.getSurfaceScale(), "a window of 960 x 540 for 480 x 270 virtual pixels");

        runner.engine().run(() -> options.reset(SmoothScrolling.SMOOTH_SCROLLING));
        runner.frames(2);
        assertEquals(1, window.getSurfaceScale());
    }

    @Test
    void theOptionNeedsNoWindow() {
        try (TestEngine engine = MightyTest.headless(new Config().get()).start()) {
            engine.run(() -> engine.engine().options().set(SmoothScrolling.SMOOTH_SCROLLING, true));
            assertTrue(engine.engine().options().get(SmoothScrolling.SMOOTH_SCROLLING));
        }
    }
}
