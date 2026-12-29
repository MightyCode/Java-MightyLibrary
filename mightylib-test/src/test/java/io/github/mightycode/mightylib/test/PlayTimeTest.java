package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.saves.GameSaves;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// The time played of the save played, advanced by the ticks of the engine
@MightyEngineTest(config = PlayTimeTest.Config.class)
class PlayTimeTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    // A tick lasts a float of seconds
    private static final double EPSILON = 1e-4;

    private TestEngine engine;
    private GameSaves saves;
    private Clock game;

    @BeforeEach
    void setUp(TestEngine engine) {
        this.engine = engine;
        saves = engine.engine().saves();
        game = engine.engine().time().game();
        engine.ticks(1);
        saves.create("played");
    }

    @AfterEach
    void tearDown() {
        saves.setPlayTimeCounted(true).close();
        saves.delete("played").join();
        engine.resetGameTime();
    }

    // What one tick of this many seconds adds
    private double tick(float seconds) {
        double before = saves.current().summary().playTime();
        float fixed = engine.engine().time().fixedDeltaTime();
        engine.advance(seconds - fixed).ticks(1);
        assertEquals(seconds, engine.engine().time().realDeltaTime(), EPSILON, "the test itself");
        return saves.current().summary().playTime() - before;
    }

    @Test
    void theRealTimeOfTheTicks() {
        assertEquals(0, saves.current().summary().playTime());
        assertEquals(0.05, tick(0.05f), EPSILON);
        // Beyond the longest delta of the game: a slow game counts its real time
        assertEquals(0.5, tick(0.5f), EPSILON);
        assertTrue(engine.engine().time().maxGameDelta() < 0.5f);
    }

    @Test
    void aTickCountsForOneSecondAtMost() {
        assertEquals(1, tick(10), EPSILON);
    }

    @Test
    void theSlowMotionAndTheFreezeAreRealTime() {
        game.setScale(0.1f);
        assertEquals(0.05, tick(0.05f), EPSILON);
        game.setScale(0);
        assertEquals(0.05, tick(0.05f), EPSILON);
        game.setScale(1);
        game.freeze(1);
        assertEquals(0.05, tick(0.05f), EPSILON);
    }

    @Test
    void notDuringAPauseWhoeverAskedIt() {
        Identifier menu = Identifier.parse("test:menu");
        game.pause(menu);
        assertEquals(0, tick(0.05f));
        game.pause();
        game.resume(menu);
        assertEquals(0, tick(0.05f));
        game.resume();
        assertEquals(0.05, tick(0.05f), EPSILON);
    }

    @Test
    void notWhenTheGameDoesNotCountIt() {
        assertTrue(saves.isPlayTimeCounted());
        saves.setPlayTimeCounted(false);
        assertEquals(0, tick(0.05f));
        saves.current().summary().setPlayTime(60);
        saves.setPlayTimeCounted(true);
        tick(0.05f);
        assertEquals(60.05, saves.current().summary().playTime(), EPSILON);
    }

    @Test
    void theOneOfTheSaveLoadedAgain() throws IOException {
        tick(0.5f);
        saves.write().join();
        tick(0.5f);
        saves.load("played");
        assertEquals(0.5, saves.current().summary().playTime(), EPSILON);
        saves.close();
        engine.ticks(5);
        assertEquals(0.5, saves.read("played").save().summary().playTime(), EPSILON);
    }
}
