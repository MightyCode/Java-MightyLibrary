package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of the page about the saves: a progress kept beside them, its first format converted
class LevelProgressTest {
    private static final String FILE = "progress.json";

    @Test
    void theLevelsWonAreThereAtTheNextLaunch() {
        try (TestEngine engine = MightyTest.headless(new ManualTestConfig().get()).start()) {
            PlayerData data = engine.engine().playerData();
            LevelProgress progress = new LevelProgress(data);
            assertFalse(progress.isWon("cave"));
            progress.win("cave");
            progress.win("tower");

            LevelProgress next = new LevelProgress(data);
            assertTrue(next.isKept());
            assertTrue(next.isWon("cave") && next.isWon("tower"));
        }
    }

    @Test
    void theFirstFormatIsConverted() {
        try (TestEngine engine = MightyTest.headless(new ManualTestConfig().get()).start()) {
            PlayerData data = engine.engine().playerData();
            data.write(FILE, "{\"format\": 1, \"last\": \"cave\"}").join();
            LevelProgress progress = new LevelProgress(data);
            progress.win("tower");

            LevelProgress next = new LevelProgress(data);
            assertTrue(next.isWon("cave") && next.isWon("tower"));
        }
    }
}
