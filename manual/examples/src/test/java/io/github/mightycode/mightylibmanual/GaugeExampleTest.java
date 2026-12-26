package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_H;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;

// The example of the guide Gauges: the life at once and its loss late, the power that recharges; the kit fails the test
// on an ERROR or a leak
@MightySceneTest(config = GaugeExampleTest.Config.class)
class GaugeExampleTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return GaugeExample.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    private static int frames(SceneRunner runner, float seconds) {
        return Math.round(seconds / runner.engine().engine().time().fixedDeltaTime());
    }

    @Test
    void theLossIsShownLate(SceneRunner runner) {
        runner.start(GaugeExample::new).untilLoaded().frames(2);
        GaugeExample scene = (GaugeExample) runner.scene();
        assertEquals(1, scene.lifeBar().getValue());
        assertEquals(1, scene.lostBar().getValue());

        runner.key(GLFW_KEY_H, 1).frames(2);
        assertEquals(1 - 1f / GaugeExample.MAX_LIFE, scene.lifeBar().getValue());
        assertTrue(scene.lostBar().getValue() > scene.lifeBar().getValue());
        runner.frames(frames(runner, GaugeExample.LATE) + 2);
        assertEquals(scene.lifeBar().getValue(), scene.lostBar().getValue(), 1e-5f);

        runner.engine().run(() -> scene.hurt(100));
        runner.frames(frames(runner, GaugeExample.LATE) + 2);
        assertEquals(0, scene.lifeBar().getValue());
        assertEquals(0, scene.lostBar().getValue(), 1e-5f);
    }

    @Test
    void thePowerRecharges(SceneRunner runner) {
        runner.start(GaugeExample::new).untilLoaded().frames(2);
        GaugeExample scene = (GaugeExample) runner.scene();
        assertEquals(1, scene.powerIcon().getValue());

        runner.key(GLFW_KEY_SPACE, 1).frames(frames(runner, GaugeExample.RECHARGE / 2));
        assertEquals(0.5f, scene.powerIcon().getValue(), 0.05f);
        assertEquals(scene.powerIcon().getValue(), scene.clipShadow().getValue());
        runner.frames(frames(runner, GaugeExample.RECHARGE / 2) + 2);
        assertEquals(1, scene.powerIcon().getValue());
    }
}
