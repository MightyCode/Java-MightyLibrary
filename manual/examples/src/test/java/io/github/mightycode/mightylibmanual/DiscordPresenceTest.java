package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.integrations.discord.DiscordPlugin;
import io.github.mightycode.mightylib.integrations.discord.EDiscordState;
import io.github.mightycode.mightylib.integrations.discord.IDiscordService;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// The example of the guide about Discord: the scene runs under the test kit without ERROR, the presence is off there
// (no connection to the Discord of the computer), the activity set by the level is the one wanted
@MightySceneTest(config = DiscordPresenceTest.Config.class)
class DiscordPresenceTest {
    public static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return DiscordPresence.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    @Test
    void theLevelSetsItsActivity(SceneRunner runner) {
        runner.start(DiscordPresence.ForestLevel::new).untilLoaded().frames(2);

        IDiscordService presence = DiscordPlugin.service(runner.engine().engine());
        assertNotNull(presence);
        assertEquals(EDiscordState.DISABLED, presence.state());
        assertEquals("Level 1 - The forest", presence.activity().details());
        assertNotNull(presence.activity().startedAt());
    }
}
