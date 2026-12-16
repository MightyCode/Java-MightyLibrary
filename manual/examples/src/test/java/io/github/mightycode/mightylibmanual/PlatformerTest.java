package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of the pages about the display at the pixel, the arcade physics and the follow camera runs with its
// settings; the kit fails the test on an ERROR or a leak when it is left
@MightySceneTest(config = PlatformerTest.Config.class)
class PlatformerTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return Platformer.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    @Test
    void theRightActionMovesThePlayerRight(SceneRunner runner) {
        runner.start(Platformer::new).untilLoaded().frames(10);
        ArcadeBody player = ((Platformer) runner.scene()).player();
        int before = player.pixelX();

        runner.press(Platformer.RIGHT, 10).frames(10);

        // 15 tiles per second: 4 pixels per tick
        assertEquals(before + 40, player.pixelX());
        assertTrue(player.isOnGround());
    }
}
