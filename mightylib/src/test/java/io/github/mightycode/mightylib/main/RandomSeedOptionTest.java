package io.github.mightycode.mightylib.main;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;

// -Dmightylib.random.seed wins over the configuration; not a number, it is ignored
class RandomSeedOptionTest {
    @AfterEach
    void clearProperty() {
        System.clearProperty(EngineConfig.RANDOM_SEED_PROPERTY);
    }

    @Test
    void theOptionWinsOverTheConfiguration() {
        EngineConfig config = new EngineConfig();
        assertEquals(OptionalLong.empty(), config.getRandomSeed());
        config.setRandomSeed(-5);
        assertEquals(OptionalLong.of(-5), config.getRandomSeed());

        System.setProperty(EngineConfig.RANDOM_SEED_PROPERTY, " 42 ");
        assertEquals(OptionalLong.of(42), config.getRandomSeed());

        System.setProperty(EngineConfig.RANDOM_SEED_PROPERTY, "lucky");
        assertEquals(OptionalLong.of(-5), config.getRandomSeed());
    }
}
