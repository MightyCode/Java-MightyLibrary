package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.scenes.transition.ScreenFade2D;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.Set;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of the page about the worlds of maps runs with its files (assets/rooms of its jar): the first room and
// its neighbour are held, a change of room fades out and back with the new room loaded; the kit fails the test on an
// ERROR or a leak
@MightySceneTest(config = MapWorldRoomsTest.Config.class)
class MapWorldRoomsTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return MapWorldRooms.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    @Test
    void theNextRoomIsLoadedBeforeTheFadeComesBack(SceneRunner runner) {
        runner.start(MapWorldRooms::new).untilLoaded().frames(30);
        MapWorldRooms scene = (MapWorldRooms) runner.scene();
        assertEquals(Set.of("west", "east"), scene.rooms().heldMaps(), "the room and its neighbour");
        assertTrue(scene.rooms().isReady("west"));

        scene.goTo("east");
        runner.frames(5);
        assertEquals(ScreenFade2D.EState.OUT, scene.fade().state());
        assertEquals("west", scene.room(), "changed once the screen is covered");

        runner.frames(120);
        assertEquals("east", scene.room());
        assertEquals(ScreenFade2D.EState.IDLE, scene.fade().state());
        assertTrue(scene.rooms().isReady("east"));
        assertEquals(Set.of("west", "east"), scene.rooms().heldMaps(), "the room left is a neighbour: kept");
    }
}
