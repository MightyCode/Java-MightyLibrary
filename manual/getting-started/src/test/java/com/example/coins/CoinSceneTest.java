package com.example.coins;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT;

// @start region=test
// The settings of the game, in a hidden window; the test fails on an error of the engine or a leak
@MightySceneTest(config = CoinSceneTest.GameConfig.class)
class CoinSceneTest {
    static final class GameConfig implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return Main.createConfig();
        }
    }

    @Test
    void rightArrowMovesThePlayerRight(SceneRunner runner) {
        runner.start(CoinScene::new).untilLoaded();
        CoinScene scene = (CoinScene) runner.scene();
        Vector2f before = scene.playerPosition();

        // The right arrow held during the next 10 ticks, then 10 ticks of the game
        runner.key(GLFW_KEY_RIGHT, 10).frames(10);

        Vector2f after = scene.playerPosition();
        assertTrue(after.x > before.x, "moved right: " + before + " -> " + after);
        assertEquals(before.y, after.y);
    }
}
// @end
