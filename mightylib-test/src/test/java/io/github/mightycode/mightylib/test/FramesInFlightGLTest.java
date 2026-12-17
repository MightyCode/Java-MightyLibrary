package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.KitEngineAccess;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The CPU never gets more than a few frames ahead of the GPU: a fence after each swap, the oldest one waited for and
// deleted. Frames stepped back to back (hidden windows, no vsync) never queue in the driver without end, and no sync
// object is left behind
@MightySceneTest(config = SceneRunnerTest.Config.class)
class FramesInFlightGLTest {
    @Test
    void theFencesOfTheFramesStayBounded(SceneRunner runner) {
        Engine engine = runner.engine().engine();
        int max = KitEngineAccess.maxFramesInFlight();

        for (int i = 0; i < 20; i++) {
            runner.frames(1);
            int pending = KitEngineAccess.framesInFlight(engine);
            assertTrue(pending >= 1 && pending <= max, pending + " frames in flight after frame " + i);
        }
        assertEquals(max, KitEngineAccess.framesInFlight(engine));
    }
}
