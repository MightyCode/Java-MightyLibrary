package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of the page about the maps of Tiled runs with its files (assets/room of its jar): the room is read in two
// slices, the player starts at the point Spawn and lands on the half tiles of the Ground layer; the kit fails the test
// on an ERROR or a leak
@MightySceneTest(config = TiledRoomTest.Config.class)
class TiledRoomTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return TiledRoom.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    @Test
    void thePlayerLandsOnAHalfTile(SceneRunner runner) {
        runner.start(TiledRoom::new).untilLoaded().frames(120);
        TiledRoom room = (TiledRoom) runner.scene();
        assertEquals(2, room.map().slices().size(), "Ground, then Front after the object layer");

        ArcadeBody player = room.player();
        assertTrue(player.isOnGround());
        // The half tiles of the row 6: their top at 6 * 16 + 8 = 104
        assertEquals(104 - 14, player.pixelY());
        assertEquals(88, player.pixelX(), "at the point Spawn");
    }
}
