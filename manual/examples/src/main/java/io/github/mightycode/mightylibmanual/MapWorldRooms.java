package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.game.SlicedTileMapRenderer;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.map.MapWorldPreloader;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileMapLoader;
import io.github.mightycode.mightylib.resources.map.TileSetLoader;
import io.github.mightycode.mightylib.resources.map.tiled.Tiled;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.transition.ScreenFade2D;

/**
 * The example of the page about the worlds of maps: two rooms placed side by side in a world of Tiled
 * (assets/rooms/tiled/rooms.world), only the current room and its neighbour loaded, a fade to black at each change of
 * room.
 */
public class MapWorldRooms extends Scene {
    /** The settings of the game: add {@code setStartScene(MapWorldRooms::new)} in your main class. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new RoomsPlugin());
    }

    // The files of the game in its jar (src/main/resources/assets/rooms/), the maps and the files of Tiled (.world
    // included)
    private static final class RoomsPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "rooms";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath().add(new TileSetLoader()).add(new TileMapLoader());
            Tiled.register(registry);
        }
    }

    // @start region=preloader
    private MapWorldPreloader rooms;
    private String room = "west";

    @Override
    public void init(String[] args) {
        // Before the loading: the first room is wanted now, the loading screen waits for it
        rooms = new MapWorldPreloader(resources(), "rooms", "MapWorldRooms");
        rooms.setCurrent(room);
    }

    @Override
    public void release() {
        // Releases the world and every room it holds
        rooms.close();
    }
    // @end

    // @start region=fade
    private final ScreenFade2D fade = new ScreenFade2D();
    private SlicedTileMapRenderer slices;
    private TileMap shown;

    @Override
    public void launch(String[] args) {
        slices = new SlicedTileMapRenderer(EngineResources.TEXTURE_2D, false);
        // The way back waits for the map of the new room
        fade.holdWhile(() -> !rooms.isReady(room));
    }

    /** Fades to black, changes the room once the screen is covered, fades back once its map is loaded. */
    public void goTo(String next) {
        fade.play(0.3f, 0.3f, () -> {
            room = next;
            rooms.setCurrent(next);
        });
    }

    @Override
    public void update() {
        super.update();
        fade.update();
        // Follows a world loaded later or read again
        rooms.update();
        if (rooms.isReady(room) && (shown == null || !shown.getDataName().equals(room))) {
            shown = resources().getResource(TileMap.class, room);
            slices.setTileMap(new TileMapInstance(shown));
        }
        slices.update();
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        if (shown != null)
            slices.display();
        // Over the room (and under an interface drawn after it)
        fade.draw();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        slices.unload();
        fade.release();
    }
    // @end

    /** The preloader, for the tests. */
    public MapWorldPreloader rooms() {
        return rooms;
    }

    /** The fade, for the tests. */
    public ScreenFade2D fade() {
        return fade;
    }

    /** The room shown, for the tests. */
    public String room() {
        return room;
    }
}
