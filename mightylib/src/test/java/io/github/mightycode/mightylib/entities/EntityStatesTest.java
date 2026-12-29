package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.saves.SavedValues;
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
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import static io.github.mightycode.mightylib.entities.EntityWorldTest.TICK;
import static org.junit.jupiter.api.Assertions.*;

// The persistent state: values by identifier and by map, removals for good, kept across visits, saved as JSON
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
    void theStateOfAnEntity() {
        EntityStates states = new EntityStates();
        EntityId id = new EntityId("room", 1);
        assertFalse(states.has(id), "asking does not make it");
        assertFalse(states.isRemovedForGood(id));
        assertFalse(states.has(id));
        assertSame(states.of(id), states.of(id));
        assertTrue(states.has(id));
    }

    @Test
    void removedForGoodWithoutAnyValue() {
        EntityStates states = new EntityStates();
        EntityId key = new EntityId("room", 1), boss = new EntityId("cave", 2);
        states.setRemovedForGood(key, true).setRemovedForGood(boss, true);
        states.of(boss).setInt("hits", 3);
        assertTrue(states.has(key));
        assertTrue(states.isRemovedForGood(key));
        assertFalse(states.entities().containsKey(key), "no values made for it");
        assertEquals(List.of(key, boss), List.copyOf(states.removedForGood()));

        EntityStates read = EntityStates.FromJson(new JSONObject(states.toJson().toString()));
        assertEquals(Set.of(key, boss), read.removedForGood());
        assertEquals(3, read.of(boss).getInt("hits", 0));

        states.resetMap("room");
        assertFalse(states.has(key));
        assertTrue(states.isRemovedForGood(boss));
        states.setRemovedForGood(boss, false);
        assertFalse(states.isRemovedForGood(boss));
        assertEquals(3, states.of(boss).getInt("hits", 0), "its values stay");
        states.setRemovedForGood(boss, true).clear();
        assertFalse(states.has(boss));
    }

    @Test
    void jsonRoundTrip() {
        EntityStates states = new EntityStates();
        states.map("room").setBool("completed", true);
        states.of(new EntityId("room", 1)).setBool("open", true).setFloat("angle", 2.5f).setString("tag", "a");
        states.setRemovedForGood(new EntityId("cave", 4), true);
        // Empty: left out
        states.of(new EntityId("cave", 5));

        JSONObject json = states.toJson();
        assertEquals(Set.of("room#1", "cave#4"), json.getJSONObject("entities").keySet());
        EntityStates read = EntityStates.FromJson(new JSONObject(json.toString()));
        assertTrue(read.map("room").getBool("completed", false));
        SavedValues lever = read.of(new EntityId("room", 1));
        assertTrue(lever.getBool("open", false));
        assertEquals(2.5f, lever.getFloat("angle", 0));
        assertEquals("a", lever.getString("tag", ""));
        assertTrue(read.isRemovedForGood(new EntityId("cave", 4)));
        assertTrue(json.similar(read.toJson()));
    }

    // Read as absent, the wrong part would be lost at the next write
    @Test
    void whatIsNotAStoreIsRefused() {
        for (String json : List.of("{\"maps\": 3}", "{\"maps\": {\"room\": []}}", "{\"maps\": {\"\": {}}}",
                "{\"entities\": [1]}", "{\"entities\": {\"room\": {}}}", "{\"entities\": {\"room#1\": 1}}",
                "{\"entities\": {\"room#1\": {\"values\": 1}}}",
                "{\"entities\": {\"room#1\": {\"removedForGood\": 1}}}",
                "{\"entities\": {\"room#1\": {\"values\": {\"a\": [1]}}}}"))
            assertThrows(IllegalArgumentException.class, () -> EntityStates.FromJson(new JSONObject(json)), json);
        assertTrue(EntityStates.FromJson(new JSONObject()).entities().isEmpty());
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
        data.write("saves/object.json", "{\"maps\": {\"a\": [1]}}").get();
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
        states.resetMap("room");
        assertFalse(states.has(new EntityId("room", 1)));
        assertFalse(states.map("room").getBool("completed", false));
        assertTrue(states.of(new EntityId("cave", 1)).getBool("open", false));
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
