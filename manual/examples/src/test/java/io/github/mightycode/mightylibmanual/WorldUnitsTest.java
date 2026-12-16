package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;

// The example of the page about the units of the world runs with its files (assets/units of its jar): both emblems are
// 2 units wide, the text is 16 times smaller than its pixels of font; the kit fails the test on an ERROR or a leak
@MightySceneTest(config = WorldUnitsTest.Config.class)
class WorldUnitsTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return WorldUnits.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    @Test
    void bothEmblemsHaveTheSameSize(SceneRunner runner) {
        runner.start(WorldUnits::new).untilLoaded().frames(2);
        WorldUnits scene = (WorldUnits) runner.scene();

        assertEquals(2f, scene.emblem().scale().x);
        assertEquals(2f, scene.emblem().scale().y);
        assertEquals(2f, scene.emblemHD().scale().x, "64 pixels at 32 per unit");
        assertEquals(2f, scene.emblemHD().scale().y);
        assertEquals(16f, scene.title().getFontSize());
        assertEquals(scene.title().lineHeight(), scene.title().size().y, 1e-4f);
    }
}
