package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffects2D;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.test.CapturedImage;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// The example of the full screen effects runs with its shader and its table (assets/ambiance of its jar): the world
// changes with the ambiance, the interface never does; the kit fails the test on an ERROR or a leak
@MightySceneTest(config = AmbianceRoomTest.Config.class)
class AmbianceRoomTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return AmbianceRoom.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    private static int red(int rgb) {
        return (rgb >> 16) & 0xFF;
    }

    private static int blue(int rgb) {
        return rgb & 0xFF;
    }

    @Test
    void theAmbianceChangesTheWorldAndNotTheInterface(SceneRunner runner) {
        runner.start(AmbianceRoom::new).untilLoaded().frames(3);
        AmbianceRoom scene = (AmbianceRoom) runner.scene();
        ScreenEffects2D effects = scene.screenEffects2D();
        CapturedImage calm = runner.capture();

        scene.setDanger(true);
        assertTrue(effects.isTransitioning());
        effects.transitionTo(effects.preset(), 0);
        assertFalse(effects.isTransitioning());
        runner.frames(2);
        assertTrue(effects.lastPasses() >= 3, "the haze, the grading and the vignette: " + effects.lastPasses());
        CapturedImage danger = runner.capture();
        int x = danger.width() / 2;
        int y = danger.height() / 2;
        assertTrue(red(danger.rgb(x, y)) - blue(danger.rgb(x, y)) > red(calm.rgb(x, y)) - blue(calm.rgb(x, y)) + 20,
                "redder: " + Integer.toHexString(calm.rgb(x, y)) + " to " + Integer.toHexString(danger.rgb(x, y)));

        int barX = danger.width() * 40 / 320;
        int barY = danger.height() * 12 / 180;
        assertEquals(calm.rgb(barX, barY), danger.rgb(barX, barY), "the life bar");
        scene.lightning();
        runner.frames(1);
        assertEquals(calm.rgb(barX, barY), runner.capture().rgb(barX, barY), "the life bar under the lightning");
    }
}
