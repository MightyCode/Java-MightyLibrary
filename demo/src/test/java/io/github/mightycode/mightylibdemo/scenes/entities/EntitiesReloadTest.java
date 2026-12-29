package io.github.mightycode.mightylibdemo.scenes.entities;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.scenes.entities.DemoEntities.Player;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;

// A map read again (saved in Tiled, command reload, key T) makes its room again at the next tick: what the room
// remembers kept, the player where it stood unless a block of the new map is on it, an object removed from the map no
// longer an entity. The new versions of the room A are written in a source above the resources of the demo.
class EntitiesReloadTest {
    private static final float TICK = 1f / 60f;
    private static final String A = "entitiesRoomA";
    private static final Path ROOM_A = Paths.get("..", "resources", "tiled", A + ".tmj");

    @TempDir
    Path above;

    private TestEngine engine;
    private EntitiesLevel level;
    private final EntitiesInput input = new EntitiesInput();

    @BeforeEach
    void enterTheRoomA() {
        engine = MightyTest.headless(new DemoTestConfig().get()).addSource(above).start();
        // The rooms are held one by one in the scene (MapWorldPreloader): here all three, as a test owner
        engine.run(() -> {
            engine.resources().loadBatch("entities");
            for (String room : new String[]{"entitiesRoomA", "entitiesRoomB", "entitiesRoomC"})
                engine.resources().reference(TileMap.class, room, "entities-reload");
        });
        engine.loadUntilDone();
        level = engine.supply(() -> new EntitiesLevel("entities-reload", TICK,
                name -> engine.resources().getResource(TileMap.class, name), new GameSave(), () -> {}));
    }

    @AfterEach
    void close() {
        engine.run(() -> {
            level.unload();
            engine.resources().unloadBatch("entities");
            engine.resources().releaseAll("entities-reload");
        });
        engine.loadUntilDone();
        engine.close();
    }

    private void tick(int count) {
        engine.run(() -> {
            for (int i = 0; i < count; ++i)
                level.tick(input);
        });
    }

    private void standAt(float footX, float footY) {
        engine.run(() -> ((Player) level.player()).placeAt(footX, footY));
        tick(2);
    }

    private void interact() {
        input.clear().setInteract(true);
        tick(1);
        input.clear();
        tick(2);
    }

    private Entity find(String name) {
        return engine.supply(() -> level.world().find(name));
    }

    private static boolean blocks(Entity door) {
        return door.component(ArcadeBodyComponent.class).body().isInWorld();
    }

    // Writes the room A, changed, above the resources of the demo, then reads its map again
    private void readAgain(Consumer<JSONObject> change) {
        try {
            JSONObject map = new JSONObject(new String(Files.readAllBytes(ROOM_A), StandardCharsets.UTF_8));
            change.accept(map);
            Path file = above.resolve("tiled").resolve(A + ".tmj");
            Files.createDirectories(file.getParent());
            Files.write(file, map.toString(1).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        int version = engine.supply(() -> level.map().getVersion());
        engine.run(() -> engine.resources().reload(level.map()));
        engine.loadUntilDone();
        assertNotEquals(version, (int) engine.supply(() -> level.map().getVersion()), "the map was read again");
    }

    private static JSONArray layer(JSONObject map, String name) {
        JSONArray layers = map.getJSONArray("layers");
        for (int i = 0; i < layers.length(); ++i) {
            JSONObject layer = layers.getJSONObject(i);
            if (name.equals(layer.getString("name")))
                return "objectgroup".equals(layer.getString("type")) ? layer.getJSONArray("objects")
                        : layer.getJSONArray("data");
        }
        throw new AssertionError("No layer " + name);
    }

    @Test
    void theRoomMadeAgainKeepsWhatItRemembersAndThePlayer() {
        Entity door = find("door");
        Entity lever = find("lever");
        standAt(9.8f, 15);
        interact();
        assertFalse(blocks(door), "the lever opened the door");
        standAt(15.5f, 12.4f);
        assertEquals(1, (int) engine.supply(() -> level.gems()), "the gem taken");
        standAt(13f, 15);
        float x = level.player().x();

        readAgain(map -> {});
        tick(1);
        Entity door2 = find("door");
        assertNotSame(door, door2, "made again from the new map");
        assertNotSame(lever, find("lever"));
        assertFalse(blocks(door2), "the door kept open");
        assertNull(find("gem"), "a gem taken is not made again");
        assertEquals(x, level.player().x(), 1e-3f, "the player where it stood");
        assertEquals(A, level.room());
    }

    @Test
    void aBlockOfTheNewMapOnThePlayerSendsItToItsSpawn() {
        standAt(13f, 15);
        // The player covers the columns 12 and 13, the rows 13 and 14: a block at 12, 14
        readAgain(map -> {
            int width = map.getInt("width");
            layer(map, "Ground").put(14 * width + 12, 1);
        });
        tick(1);
        assertEquals(2f - 0.375f, level.player().x(), 1e-3f, "at the point Start");
    }

    @Test
    void onlyThePartOfAPartialTileOnThePlayerSendsItToItsSpawn() {
        standAt(13f, 15);
        float x = level.player().x();
        // The player (12.625 to 13.375, 13.5 to 15) is in the cells 12 and 13 of the rows 13 and 14: a quarter (the
        // bottom right of its cell) at 13, 13 is beside it
        readAgain(map -> {
            int width = map.getInt("width");
            layer(map, "Ground").put(13 * width + 13, 3);
        });
        tick(1);
        assertEquals(x, level.player().x(), 1e-3f, "the quarter is not on the player");

        // A half tile (the bottom of its cell) at 12, 13 is on its head
        readAgain(map -> {
            int width = map.getInt("width");
            layer(map, "Ground").put(13 * width + 12, 2);
        });
        tick(1);
        assertEquals(2f - 0.375f, level.player().x(), 1e-3f, "at the point Start");
    }

    @Test
    void anObjectRemovedFromTheMapIsNoLongerAnEntity() {
        standAt(13f, 15);
        float x = level.player().x();
        assertNotNull(find("walker"));
        readAgain(map -> {
            JSONArray objects = layer(map, "Logic");
            for (int i = objects.length() - 1; i >= 0; --i) {
                if ("walker".equals(objects.getJSONObject(i).getString("name")))
                    objects.remove(i);
            }
        });
        tick(1);
        assertNull(find("walker"), "the walker removed in Tiled");
        assertNotNull(find("lever"));
        assertEquals(x, level.player().x(), 1e-3f, "the player where it stood");
    }
}
