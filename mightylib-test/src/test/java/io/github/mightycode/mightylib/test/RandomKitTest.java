package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.registry.Identifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

// The random draws of a test engine: the same ones at each run
class RandomKitTest {
    @TempDir
    Path gameFolder;

    private TestEngine start(EngineConfig config) {
        return MightyTest.headless(config.setResourcesFolder(gameFolder.toString())).start();
    }

    @Test
    void twoEnginesDrawTheSameValues() {
        long first;
        try (TestEngine engine = start(new EngineConfig())) {
            assertEquals(TestEngine.RANDOM_SEED, engine.engine().random().seed());
            first = engine.engine().random().game().nextLong();
        }
        try (TestEngine engine = start(new EngineConfig())) {
            assertEquals(first, engine.engine().random().game().nextLong());
        }
    }

    @Test
    void theSeedOfTheConfigurationIsKeptByResetRandom() {
        try (TestEngine engine = start(new EngineConfig().setRandomSeed(77))) {
            assertEquals(77, engine.engine().random().seed());
            SeededRandom game = engine.engine().random().game();
            SeededRandom loot = engine.engine().random().stream(Identifier.of("kitgame", "loot"));
            long firstGame = game.nextLong();
            long firstLoot = loot.nextLong();

            engine.engine().random().setSeed(5);
            assertNotEquals(firstGame, game.nextLong());

            engine.resetRandom();
            assertEquals(77, engine.engine().random().seed());
            assertEquals(firstGame, game.nextLong());
            assertEquals(firstLoot, loot.nextLong());
        }
    }
}
