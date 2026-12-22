package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.resources.map.TileMapSlice;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of the backgrounds of the maps of Tiled runs with its files (assets/parallax of its jar): the sky, the
// hills, the ground and the wall are four slices, the wall fades while the player is behind it and comes back after;
// the kit fails the test on an ERROR or a leak
@MightySceneTest(config = ParallaxRoomTest.Config.class)
class ParallaxRoomTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return ParallaxRoom.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    @Test
    void theWallFadesWhileThePlayerIsBehindIt(SceneRunner runner) {
        runner.start(ParallaxRoom::new).untilLoaded().frames(1);
        ParallaxRoom room = (ParallaxRoom) runner.scene();

        List<TileMapSlice> slices = room.map().slices();
        assertEquals(4, slices.size(), "Sky, Hills, Ground, Front");
        assertNotNull(slices.get(0).imageLayer());
        assertEquals(0.25f, slices.get(0).parallaxX());
        assertEquals(0.5f, slices.get(1).parallaxX());
        assertEquals(1f, room.frontOpacity());

        walkTo(runner, room, 17 * 16);
        assertEquals(0.4f, room.frontOpacity(), 1e-4f);

        walkTo(runner, room, 24 * 16);
        assertEquals(1f, room.frontOpacity(), 1e-4f);
    }

    private static void walkTo(SceneRunner runner, ParallaxRoom room, float x) {
        for (int i = 0; i < 1000 && room.playerX() < x; ++i)
            runner.frames(1);
        assertTrue(room.playerX() >= x, "the player walks to " + x);
    }
}
