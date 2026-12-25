package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.surface.ETextureWrap;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// The example of the guide Scrolling backgrounds runs with its files (assets/ground of its jar): the ground starts
// still, reaches its speed and holds in a pause, the mist repeats by "wrap"; the kit fails the test on an ERROR or a leak
@MightySceneTest(config = ScrollingGroundTest.Config.class)
class ScrollingGroundTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return ScrollingGround.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    @Test
    void theGroundStartsThenScrollsAtItsSpeed(SceneRunner runner) {
        runner.start(ScrollingGround::new).untilLoaded().frames(2);
        ScrollingGround scene = (ScrollingGround) runner.scene();
        assertSame(scene.scroll(), scene.ground().getScroll());
        assertTrue(scene.scroll().speedY() < ScrollingGround.SPEED / 4);
        assertEquals(ETextureWrap.REPEAT,
                runner.engine().resources().getResource(TextureData.class, "mist").getWrap());

        runner.frames(150);
        assertEquals(ScrollingGround.SPEED, scene.scroll().speedY());
        assertTrue(scene.scroll().y() > ScrollingGround.SPEED);

        runner.engine().engine().time().game().pause();
        runner.frames(2);
        double paused = scene.scroll().y();
        runner.frames(20);
        assertEquals(paused, scene.scroll().y());
        runner.engine().engine().time().game().resume();
    }
}
