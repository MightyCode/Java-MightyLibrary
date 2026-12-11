package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.joml.Vector2i;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static io.github.mightycode.mightylib.entities.EntityWorldTest.TICK;
import static org.junit.jupiter.api.Assertions.*;

// The persistent state: typed values by identifier, by map and of the game, kept across visits, saved as JSON
@ExtendWith(BareEngineExtension.class)
class EntityStatesTest {
    @TempDir
    Path folder;

    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;

    @BeforeEach
    void setUp() {
        Engine.current().log().addListener(listener);
    }

    @AfterEach
    void tearDown() {
        Engine.current().log().removeListener(listener);
    }

    private long warnings() {
        return logs.stream().filter(entry -> entry.level() == ELogLevel.WARNING
                && entry.category().equals("entities")).count();
    }

    @Test
    void typedValuesWithTheirDefaults() {
        EntityStates states = new EntityStates();
        EntityState state = states.of(new EntityId("room", 1));
        state.setBool("open", true).setInt("count", 3).setFloat("speed", 1.5f).setString("who", "Ana");

        assertTrue(state.getBool("open", false));
        assertEquals(3, state.getInt("count", 0));
        assertEquals(1.5f, state.getFloat("speed", 0));
        assertEquals(3f, state.getFloat("count", 0), "an int read as a float");
        assertEquals("Ana", state.getString("who", ""));
        // Absent or of another type: the default
        assertFalse(state.getBool("absent", false));
        assertEquals(7, state.getInt("open", 7));
        assertEquals(-1, state.getInt("speed", -1));
        assertEquals("x", state.getString("count", "x"));
        assertEquals(List.of("open", "count", "speed", "who"), List.copyOf(state.keys()));
        assertThrows(IllegalArgumentException.class, () -> state.setFloat("nan", Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> state.setInt("", 1));

        assertSame(state, states.of(new EntityId("room", 1)));
        assertFalse(states.isRemovedForGood(new EntityId("room", 2)));
        assertFalse(states.has(new EntityId("room", 2)), "asking does not make it");
    }

    @Test
    void jsonRoundTrip() {
        EntityStates states = new EntityStates();
        states.global().setInt("coins", 12);
        states.map("room").setBool("completed", true);
        states.of(new EntityId("room", 1)).setBool("open", true).setFloat("angle", 2.5f).setString("tag", "a");
        states.of(new EntityId("cave", 4)).setRemovedForGood(true);
        // Empty: left out
        states.of(new EntityId("cave", 5));

        JSONObject json = states.toJson();
        assertFalse(json.getJSONObject("entities").has("cave#5"));
        EntityStates read = EntityStates.FromJson(new JSONObject(json.toString()));
        assertEquals(12, read.global().getInt("coins", 0));
        assertTrue(read.map("room").getBool("completed", false));
        EntityState lever = read.of(new EntityId("room", 1));
        assertTrue(lever.getBool("open", false));
        assertEquals(2.5f, lever.getFloat("angle", 0));
        assertEquals("a", lever.getString("tag", ""));
        assertTrue(read.isRemovedForGood(new EntityId("cave", 4)));
        assertEquals(json.toString(), read.toJson().toString());
    }

    @Test
    void invalidJsonIsAWarningAndAnEmptyStore() throws Exception {
        PlayerData data = new PlayerData(folder);
        assertTrue(EntityStates.Load(data, "saves/absent.json").entities().isEmpty());
        assertEquals(0, warnings(), "an absent file is a new game");

        data.write("saves/broken.json", "{not json").get();
        assertTrue(EntityStates.Load(data, "saves/broken.json").entities().isEmpty());
        data.write("saves/wrong.json", "{\"entities\": {\"room\": {}}}").get();
        assertTrue(EntityStates.Load(data, "saves/wrong.json").entities().isEmpty());
        data.write("saves/object.json", "{\"global\": {\"a\": [1]}}").get();
        assertTrue(EntityStates.Load(data, "saves/object.json").entities().isEmpty());
        assertEquals(3, warnings());
    }

    @Test
    void savedAndLoadedByThePlayerData() throws Exception {
        PlayerData data = new PlayerData(folder);
        EntityStates states = new EntityStates();
        states.of(new EntityId("room", 1)).setBool("open", true);
        states.save(data, "saves/slot1/entities.json").get();
        EntityStates read = EntityStates.Load(data, "saves/slot1/entities.json");
        assertTrue(read.of(new EntityId("room", 1)).getBool("open", false));
    }

    @Test
    void resetAMapAlone() {
        EntityStates states = new EntityStates();
        states.map("room").setBool("completed", true);
        states.of(new EntityId("room", 1)).setBool("open", true);
        states.of(new EntityId("cave", 1)).setBool("open", true);
        states.global().setInt("coins", 3);
        states.resetMap("room");
        assertFalse(states.has(new EntityId("room", 1)));
        assertFalse(states.map("room").getBool("completed", false));
        assertTrue(states.of(new EntityId("cave", 1)).getBool("open", false));
        assertEquals(3, states.global().getInt("coins", 0));
    }

    @Test
    void anEntityWithoutIdentifierHasNoState() {
        EntityWorld world = new EntityWorld();
        Entity entity = new Entity("code");
        world.add(entity);
        assertThrows(IllegalStateException.class, entity::state);
        assertThrows(IllegalStateException.class, entity::removeForGood);
    }

    // A lever that keeps its position in its state, an enemy that keeps nothing, a key removed for good
    static final class Lever extends Entity {
        boolean on;

        @Override
        protected void onAwake() {
            on = state().getBool("on", false);
        }

        void pull() {
            on = !on;
            state().setBool("on", on);
        }
    }

    static final class Enemy extends Entity {
        int hp = 3;
    }

    private static TileMap room() {
        TileMap map = new TileMap("room", "room.tmj");
        map.setLayers(new Vector2i(2, 2), List.of(new ObjectLayer(new MapLayer.Attributes(), List.of(
                MapObject.builder(1).className("Lever").point(0, 0).properties(MapProperties.EMPTY).build(),
                MapObject.builder(2).className("Enemy").point(8, 0).build(),
                MapObject.builder(3).className("Key").point(4, 0).build()))));
        return map;
    }

    private static EntityFactories factories() {
        return EntityFactories.builder()
                .add("Lever", (object, context) -> context.place(new Lever()))
                .add("Enemy", (object, context) -> context.place(new Enemy()))
                .add("Key", (object, context) -> context.place(new Entity("key")))
                .build();
    }

    @Test
    void aMapLeftThenVisitedAgain() {
        EntityWorld world = new EntityWorld().setFactories(factories());
        EntityGroup visit = world.spawnMap(room(), 0, 0);
        Lever lever = (Lever) world.find(new EntityId("room", 1));
        Enemy enemy = (Enemy) world.find(new EntityId("room", 2));
        lever.pull();
        enemy.hp = 1;
        world.find(new EntityId("room", 3)).removeForGood();
        world.update(TICK);
        assertNull(world.find("key"));

        // Left, then visited again: the lever kept, the enemy made again, the key gone
        world.removeGroup(visit);
        assertEquals(0, world.size());
        world.spawnMap(room(), 0, 0);
        Lever again = (Lever) world.find(new EntityId("room", 1));
        assertNotSame(lever, again);
        assertTrue(again.on);
        assertEquals(3, ((Enemy) world.find(new EntityId("room", 2))).hp);
        assertNull(world.find(new EntityId("room", 3)));

        // A new world reads the saved store
        EntityStates saved = EntityStates.FromJson(world.states().toJson());
        EntityWorld next = new EntityWorld().setFactories(factories()).setStates(saved);
        next.spawnMap(room(), 0, 0);
        assertTrue(((Lever) next.find(new EntityId("room", 1))).on);
        assertNull(next.find(new EntityId("room", 3)));

        // The room reset: as new
        next.states().resetMap("room");
        next.clear();
        next.spawnMap(room(), 0, 0);
        assertFalse(((Lever) next.find(new EntityId("room", 1))).on);
        assertNotNull(next.find(new EntityId("room", 3)));
    }
}
