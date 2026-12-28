package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.EngineConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

// The tests of a game run as a packaged one: nothing is written in the folder of the user of the machine
@Isolated("sets a system property read by every engine")
class PackagedKitTest {
    @BeforeEach
    void packaged() {
        System.setProperty(EngineConfig.PACKAGED_PROPERTY, "true");
    }

    @AfterEach
    void clearProperty() {
        System.clearProperty(EngineConfig.PACKAGED_PROPERTY);
    }

    @Test
    void theKitKeepsItsTemporaryFolder(@TempDir Path game) {
        EngineConfig config = HeadlessTestEngineTest.config(game).setProjectName("PackagedKitTest");
        Path ofTheUser = Path.of(config.getPlayerDataFolder());
        assertEquals("PackagedKitTest", ofTheUser.getFileName().toString());

        try (TestEngine engine = MightyTest.headless(config).start()) {
            assertTrue(engine.playerDataFolder().getFileName().toString().startsWith(TestEngine.PLAYER_DATA_PREFIX),
                    engine.playerDataFolder().toString());
            engine.engine().playerData().write("saves/slot1.json", "{}").join();
        }
        assertFalse(Files.exists(ofTheUser), ofTheUser + " was written by a test");
    }

    @Test
    void theFolderGivenByTheGameIsKept(@TempDir Path game, @TempDir Path player) {
        try (TestEngine engine = MightyTest.headless(HeadlessTestEngineTest.config(game)
                .setPlayerDataFolder(player.toString())).start()) {
            assertEquals(player, engine.playerDataFolder());
        }
    }
}
