package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileChanges;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.saves.SavedValues;
import org.joml.Vector2i;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static io.github.mightycode.mightylib.entities.EntityWorldTest.TICK;
import static org.junit.jupiter.api.Assertions.*;

// The persistent state: values by identifier and by map, removals for good, kept across visits, saved as JSON
class EntityStatesTest {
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
        for (String json : List.of("{}", "{\"maps\": {}, \"tiles\": {}}", "{\"tiles\": {}, \"entities\": {}}",
                "{\"maps\": {}, \"entities\": {}}", store("3", "{}"),
                store("{\"room\": []}", "{}"), store("{\"\": {}}", "{}"), store("{}", "[1]"),
                store("{}", "{\"room\": {\"values\": {}}}"), store("{}", "{\"room#1\": 1}"),
                store("{}", "{\"room#1\": {}}"), store("{}", "{\"room#1\": {\"values\": 1}}"),
                store("{}", "{\"room#1\": {\"removedForGood\": 1, \"values\": {}}}"),
                store("{}", "{\"room#1\": {\"values\": {\"a\": [1]}}}"),
                store("{}", "{\"room#1\": {\"values\": {}, \"waits\": {\"shut\": {}}}}"),
                store("{}", "{\"room#1\": {\"values\": {}, \"waits\": {\"shut\": {\"left\": -1}}}}"),
                store("{}", "{\"room#1\": {\"values\": {}, \"waits\": {\"shut\": {\"left\": 1, \"period\": -1}}}}")))
            assertThrows(IllegalArgumentException.class, () -> EntityStates.FromJson(new JSONObject(json)), json);
        assertTrue(EntityStates.FromJson(new JSONObject(store("{}", "{}"))).entities().isEmpty());
    }

    private static String store(String maps, String entities) {
        return "{\"maps\": " + maps + ", \"tiles\": {}, \"entities\": " + entities + "}";
    }

    // One tile emptied in a layer without id
    private static TileChanges change(int x) {
        return TileChanges.FromJson(new JSONArray("[{\"tileLayer\": 0, \"cells\": [" + x + ", 0]}]"));
    }

    private static EntityStates withTiles(String map, TileChanges changes) {
        return EntityStates.FromJson(new JSONObject(store("{}", "{}"))
                .put("tiles", new JSONObject().put(map, changes.toJson())));
    }

    @Test
    void theTilesOfAMapAreWrittenWithIt() {
        EntityStates states = withTiles("room", change(3));
        assertSame(states.tiles("room"), states.tiles("room"));
        assertEquals(1, states.tiles("room").count());
        // Looked at, not changed: left out
        assertTrue(states.tiles("cave").isEmpty());
        assertEquals(Set.of("room", "cave"), states.tiles().keySet());
        assertEquals(Set.of("room"), states.toJson().getJSONObject("tiles").keySet());
        assertTrue(change(3).toJson().similar(states.toJson().getJSONObject("tiles").getJSONArray("room")));
        assertTrue(states.toString().contains("1 tiles changed"), states::toString);
        assertThrows(IllegalArgumentException.class, () -> states.tiles("a#b"));

        for (String tiles : List.of("[]", "{\"room\": {}}", "{\"\": []}", "{\"room\": [{\"layer\": 0, \"cells\": []}]}"))
            assertThrows(IllegalArgumentException.class, () -> EntityStates.FromJson(
                    new JSONObject(store("{}", "{}").replace("\"tiles\": {}", "\"tiles\": " + tiles))), tiles);
    }

    // The map in play holds them: emptied, never replaced
    @Test
    void theTilesOfAMapAreResetWithIt() {
        EntityStates states = withTiles("room", change(3));
        TileChanges held = states.tiles("room");
        states.resetMap("cave");
        assertEquals(1, held.count());
        states.resetMap("room");
        assertTrue(held.isEmpty());
        assertSame(held, states.tiles("room"));

        EntityStates cleared = withTiles("room", change(3));
        held = cleared.tiles("room");
        cleared.clear();
        assertTrue(held.isEmpty());
        assertSame(held, cleared.tiles("room"));
    }

    @Test
    void theTilesOfAMapAreRenamedWithIt() {
        EntityStates states = withTiles("room", change(3));
        states.tiles("hall");
        states.renameMap("room", "hall");
        assertEquals(1, states.tiles("hall").count());
        assertTrue(states.tiles("room").isEmpty());

        states.map("cave").setBool("completed", true);
        assertThrows(IllegalStateException.class, () -> states.renameMap("cave", "hall"), "tiles changed");
        assertEquals(1, states.tiles("hall").count());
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

    // Looking at a state makes empty values: a file has nothing of them
    @Test
    void valuesNeverWrittenAreNothingToMove() {
        EntityStates states = new EntityStates();
        EntityId old = new EntityId("room", 1), kept = new EntityId("hall", 1);
        states.of(kept).setInt("hits", 3);
        assertFalse(states.of(old).getBool("on", false));
        assertTrue(states.map("room").isEmpty());
        states.move(old, kept);
        states.renameMap("room", "hall");
        assertEquals(3, states.of(kept).getInt("hits", 0));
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
        EntityGroup visit = world.spawnMap(world.instance(room()), 0, 0);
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
        world.spawnMap(world.instance(room()), 0, 0);
        Lever again = (Lever) world.find(new EntityId("room", 1));
        assertNotSame(lever, again);
        assertTrue(again.on);
        assertEquals(3, ((Enemy) world.find(new EntityId("room", 2))).hp);
        assertNull(world.find(new EntityId("room", 3)));

        // A new world reads the saved store
        EntityStates saved = EntityStates.FromJson(world.states().toJson());
        EntityWorld next = new EntityWorld().setFactories(factories()).setStates(saved);
        next.spawnMap(next.instance(room()), 0, 0);
        assertTrue(((Lever) next.find(new EntityId("room", 1))).on);
        assertNull(next.find(new EntityId("room", 3)));

        // The room reset: as new
        next.states().resetMap("room");
        next.clear();
        next.spawnMap(next.instance(room()), 0, 0);
        assertFalse(((Lever) next.find(new EntityId("room", 1))).on);
        assertNotNull(next.find(new EntityId("room", 3)));
    }

    // An object made again in its map has another id
    @Test
    void aStateIsGivenToAnotherIdentifier() {
        EntityStates states = new EntityStates();
        EntityId lever = new EntityId("room", 1), key = new EntityId("room", 2), other = new EntityId("cave", 7);
        states.of(lever).setBool("on", true);
        states.setRemovedForGood(key, true);

        states.move(lever, other);
        assertFalse(states.has(lever));
        assertTrue(states.of(other).getBool("on", false));
        states.move(key, lever);
        assertFalse(states.has(key));
        assertTrue(states.isRemovedForGood(lever));

        // Nothing to move, even to an identifier that has a state
        states.move(key, other);
        states.move(other, other);
        assertTrue(states.of(other).getBool("on", false));

        String before = states.toJson().toString();
        assertThrows(IllegalStateException.class, () -> states.move(other, lever), "removed for good");
        assertThrows(IllegalStateException.class, () -> states.move(lever, other), "values");
        assertEquals(before, states.toJson().toString());
        // Values asked, never written: no file has them
        states.of(key);
        states.move(other, key);
        assertTrue(states.of(key).getBool("on", false));
    }

    @Test
    void aMapIsRenamedWithItsEntities() {
        EntityStates states = new EntityStates();
        states.map("room").setBool("completed", true);
        states.of(new EntityId("room", 1)).setInt("hits", 3);
        states.setRemovedForGood(new EntityId("room", 1), true).setRemovedForGood(new EntityId("room", 2), true);
        states.of(new EntityId("cave", 1)).setInt("hits", 5);

        states.renameMap("nowhere", "cave");
        String before = states.toJson().toString();
        assertThrows(IllegalStateException.class, () -> states.renameMap("room", "cave"), "a state of an entity");
        assertThrows(IllegalStateException.class, () -> states.renameMap("cave", "room"), "values of the map");
        assertThrows(IllegalArgumentException.class, () -> states.renameMap("room", "a#b"));
        states.renameMap("room", "room");
        assertEquals(before, states.toJson().toString());

        states.renameMap("room", "hall");
        assertEquals(Set.of("hall"), states.maps().keySet());
        assertTrue(states.map("hall").getBool("completed", false));
        assertEquals(3, states.of(new EntityId("hall", 1)).getInt("hits", 0));
        assertEquals(Set.of(new EntityId("hall", 1), new EntityId("hall", 2)), states.removedForGood());
        assertFalse(states.has(new EntityId("room", 1)));
        assertEquals(5, states.of(new EntityId("cave", 1)).getInt("hits", 0));
    }
}
