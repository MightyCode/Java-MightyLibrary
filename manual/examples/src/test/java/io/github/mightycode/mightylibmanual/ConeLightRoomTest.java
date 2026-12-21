package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// The example of a light written by the game runs with its shader (assets/cone of its jar): the cone drawn, with its
// shadows, the pillar in the occlusion image; the kit fails the test on an ERROR (a shader missing or that does not
// compile) or a leak (its material)
@MightySceneTest(config = ConeLightRoomTest.Config.class)
class ConeLightRoomTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return ConeLightRoom.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    @Test
    void theConeIsDrawnWithItsShadows(SceneRunner runner) {
        runner.start(ConeLightRoom::new).untilLoaded().frames(10);
        Lighting2D lighting = runner.scene().lighting2D();
        assertEquals(1, lighting.lastDrawnLights());
        assertEquals(1, lighting.lastShadowLights());
        assertTrue(lighting.isShadowed(((ConeLightRoom) runner.scene()).cone()));
        assertEquals(1, lighting.lastOccluders(), "the pillar");
    }
}
