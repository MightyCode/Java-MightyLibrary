package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of the page about the time of the game: the worlds stop in the pause while the menu moves, a hit stops
// the game a few ticks, the slow motion steps the physics one tick out of two, a row paused alone
class GameClockTest {
    @Test
    void pauseHitSlowMotionAndARowPausedAlone() {
        try (TestEngine engine = MightyTest.headless(new ManualTestConfig().get()).start()) {
            GameClock clock = engine.supply(GameClock::new);
            engine.step();
            engine.run(() -> clock.update(false));
            assertEquals(1, (long) engine.supply(clock::steps));

            // Paused at the next tick: the world stops, the menu moves
            engine.step();
            engine.run(() -> clock.update(true));
            for (int i = 0; i < 3; ++i) {
                engine.step();
                engine.run(() -> clock.update(false));
            }
            assertEquals(2, (long) engine.supply(clock::steps), "the tick of the press still stepped");
            assertTrue(engine.supply(clock::menuTime) > 0);
            engine.step();
            engine.run(() -> clock.update(true));

            // The menu opened then closed over a dialog: the game waits for the end of the dialog
            Clock game = engine.engine().time().game();
            engine.run(() -> clock.showDialog(true));
            engine.run(game::pause);
            engine.run(game::resume);
            assertTrue(engine.supply(game::isPaused));
            engine.run(() -> clock.showDialog(false));
            assertFalse(engine.supply(game::isPaused));

            // A hit stop of 80 ms: about 5 ticks of 1 / 60 s without step
            engine.run(clock::onHit);
            long before = engine.supply(clock::steps);
            for (int i = 0; i < 5; ++i) {
                engine.step();
                engine.run(() -> clock.update(false));
            }
            assertTrue(engine.supply(clock::steps) - before <= 1);

            // Half speed: 10 steps in 20 ticks
            engine.run(() -> clock.slowMotion(true));
            before = engine.supply(clock::steps);
            for (int i = 0; i < 20; ++i) {
                engine.step();
                engine.run(() -> clock.update(false));
            }
            assertEquals(10, engine.supply(clock::steps) - before);
            engine.run(() -> clock.slowMotion(false));

            // The row alone
            engine.run(() -> clock.pauseRow(true));
            long row = engine.supply(clock::rowSteps);
            before = engine.supply(clock::steps);
            for (int i = 0; i < 3; ++i) {
                engine.step();
                engine.run(() -> clock.update(false));
            }
            assertEquals(row, (long) engine.supply(clock::rowSteps));
            assertEquals(3, engine.supply(clock::steps) - before);

            engine.supply(GameClock::soundsFollowTheGame);
            engine.run(clock::unload);
        }
    }
}
