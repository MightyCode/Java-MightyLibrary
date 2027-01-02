package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.achievements.EngineAchievements;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.scenes.screen.AchievementsScreen;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The example of the guide "Achievements": what the player has found again by the next run, and their list
@MightySceneTest(config = PlayerAchievementsTest.Config.class)
class PlayerAchievementsTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return PlayerAchievements.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    // @start region=test
    @Test
    void theNextRunFindsWhatThePlayerHas(@TempDir Path player) {
        try (TestEngine engine = MightyTest.headless(new Config().get().setPlayerDataFolder(player.toString()))
                .start()) {
            engine.run(() -> {
                PlayerAchievements.roundWon(engine.engine(), true);
                PlayerAchievements.gameOver(engine.engine(), true, 3);
                PlayerAchievements.gameOver(engine.engine(), false, 0);
            });
        }

        try (TestEngine engine = MightyTest.headless(new Config().get().setPlayerDataFolder(player.toString()))
                .start()) {
            EngineAchievements achievements = engine.engine().achievements();
            assertTrue(achievements.isUnlocked(PlayerAchievements.BLUFF));
            assertFalse(achievements.isUnlocked(PlayerAchievements.EMPTY_HAND), "no game won without a card");
            assertEquals(1, achievements.value(PlayerAchievements.WINS));
            assertEquals(0.1f, achievements.progress(PlayerAchievements.TEN_WINS), 1e-5f);
        }
    }
    // @end

    @Test
    void aGameWithCheatsUnlocksNothing(@TempDir Path player) {
        try (TestEngine engine = MightyTest.headless(new Config().get().setPlayerDataFolder(player.toString()))
                .start()) {
            engine.run(() -> {
                PlayerAchievements.gameStarted(engine.engine(), true);
                PlayerAchievements.gameOver(engine.engine(), true, 0);
                assertEquals(0, engine.engine().achievements().value(PlayerAchievements.WINS));
                PlayerAchievements.gameStarted(engine.engine(), false);
                PlayerAchievements.gameOver(engine.engine(), true, 0);
                assertTrue(engine.engine().achievements().isUnlocked(PlayerAchievements.EMPTY_HAND));
            });
        }
    }

    @Test
    void theTitleOpensTheList(SceneRunner runner) {
        runner.toEmptyScene();
        runner.scene().screens().open(PlayerAchievements.title());
        runner.mouse(5, 5).frames(2);
        runner.key(GLFW_KEY_DOWN, 1).frames(2).key(GLFW_KEY_ENTER, 1).frames(3);
        assertInstanceOf(AchievementsScreen.class, runner.scene().screens().top());
        runner.scene().screens().closeAll();
        runner.toEmptyScene();
    }
}
