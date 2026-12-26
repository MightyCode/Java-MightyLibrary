package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylibmanual.PlayerOptions.EOpponent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The example of the guide "Options of the player": what the player set found again by the next run, and its screen
@MightySceneTest(config = PlayerOptionsTest.Config.class)
class PlayerOptionsTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return PlayerOptions.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    // @start region=test
    @Test
    void theNextRunFindsTheOptionsOfThePlayer(@TempDir Path player) {
        try (TestEngine engine = MightyTest.headless(new Config().get().setPlayerDataFolder(player.toString()))
                .start()) {
            engine.run(() -> {
                assertTrue(PlayerOptions.showsHint(engine.engine(), 5));
                engine.engine().options().set(PlayerOptions.HINTS, false);
                engine.engine().options().set(PlayerOptions.SPEED, 1.5f);
                PlayerOptions.championBeaten(engine.engine());
            });
        }

        try (TestEngine engine = MightyTest.headless(new Config().get().setPlayerDataFolder(player.toString()))
                .start()) {
            EngineOptions options = engine.engine().options();
            assertFalse(PlayerOptions.showsHint(engine.engine(), 5));
            assertEquals(EOpponent.CHAMPION, options.get(PlayerOptions.OPPONENT));
            // The effect ran at the start
            assertEquals(1.5f, engine.engine().time().game().scale());
            assertTrue(options.get(EngineOptionKeys.MUTED_WITHOUT_FOCUS));
        }
    }
    // @end

    private static void key(SceneRunner runner, int key) {
        runner.key(key, 1).frames(2);
    }

    @Test
    void thePageShowsAndChangesTheOptions(SceneRunner runner) {
        runner.toEmptyScene();
        Map<String, Integer> before = runner.leakSnapshot();
        EngineOptions options = runner.engine().engine().options();
        runner.scene().screens().open(new PlayerOptions.OptionsPage());
        runner.mouse(5, 5).frames(2);

        // The hints, the speed, the opponent, the volume of the engine
        key(runner, GLFW_KEY_ENTER);
        assertFalse(options.get(PlayerOptions.HINTS));
        key(runner, GLFW_KEY_DOWN);
        key(runner, GLFW_KEY_RIGHT);
        assertEquals(1.1f, options.get(PlayerOptions.SPEED), 1e-5f);
        key(runner, GLFW_KEY_DOWN);
        key(runner, GLFW_KEY_RIGHT);
        assertEquals(EOpponent.CHAMPION, options.get(PlayerOptions.OPPONENT));
        key(runner, GLFW_KEY_DOWN);
        key(runner, GLFW_KEY_LEFT);
        assertEquals(0.95f, options.get(EngineOptionKeys.MASTER_VOLUME), 1e-5f);

        // The page of the game goes back to its defaults, the volume stays
        key(runner, GLFW_KEY_DOWN);
        key(runner, GLFW_KEY_ENTER);
        assertTrue(options.isDefault(PlayerOptions.HINTS));
        assertTrue(options.isDefault(PlayerOptions.SPEED));
        assertFalse(options.isDefault(EngineOptionKeys.MASTER_VOLUME));
        options.resetAll();

        runner.scene().screens().closeAll();
        runner.toEmptyScene();
        runner.assertNoLeak(before);
    }
}
