package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

// The example of the guide about a button held and nobody playing: a short press does nothing, half a second is ready,
// in a pause too, thirty seconds without input go back to the title
class HoldAndIdleTest {
    private static EngineConfig config() {
        return HoldAndIdle.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
    }

    private static void play(TestEngine engine, double seconds, Runnable update) {
        for (int i = 0; i < Math.round(seconds * 60); ++i) {
            engine.step();
            engine.run(update);
        }
    }

    @Test
    void holdStartToBeReady() {
        try (TestEngine engine = MightyTest.headless(config()).start()) {
            HoldAndIdle.ReadyButton button = new HoldAndIdle.ReadyButton(engine.inputs());
            engine.press(HoldAndIdle.START, 10);
            play(engine, 1, button::update);
            assertFalse(button.isReady(), "too short");
            assertEquals(0, button.progress());

            engine.run(() -> engine.engine().time().game().pause());
            engine.hold(HoldAndIdle.START);
            play(engine, 0.25, button::update);
            assertFalse(button.isReady());
            assertEquals(0.5f, button.progress(), 0.05f);
            play(engine, 0.3, button::update);
            assertTrue(button.isReady());
            engine.release(HoldAndIdle.START);
            play(engine, 0.1, button::update);
            assertEquals(1, button.progress());
        }
    }

    @Test
    void nobodyPlayingGoesBackToTheTitle() {
        try (TestEngine engine = MightyTest.headless(config()).start()) {
            AtomicInteger titles = new AtomicInteger();
            play(engine, 40, () -> {});
            HoldAndIdle.WaitingRoom room = engine.supply(
                    () -> new HoldAndIdle.WaitingRoom(engine.inputs(), titles::incrementAndGet));
            play(engine, 20, room::update);
            engine.press(HoldAndIdle.START, 1);
            play(engine, 29, room::update);
            assertEquals(0, titles.get(), "the press counts from 0 again");
            play(engine, 1.1, room::update);
            assertTrue(titles.get() > 0);
        }
    }
}
