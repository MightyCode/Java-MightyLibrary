package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

// The lit example runs: its lighting enabled, its light drawn; the kit fails the test on an ERROR or a leak
@MightySceneTest(config = ManualTestConfig.class)
class LitRoomTest {
    @Test
    void theSceneIsLit(SceneRunner runner) {
        runner.start(LitRoom::new).untilLoaded().frames(10);
        assertNotNull(runner.scene().lighting2D());
        assertEquals(1, runner.scene().lighting2D().lastDrawnLights());
    }
}
