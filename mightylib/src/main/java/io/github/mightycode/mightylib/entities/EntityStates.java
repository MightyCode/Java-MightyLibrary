package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.resources.map.TileChanges;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.SavedValues;
import io.github.mightycode.mightylib.saves.internal.SavedJson;
import io.github.mightycode.mightylib.scheduling.SavedActions;
import io.github.mightycode.mightylib.scheduling.internal.SavedWaits;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The persistent state of the entities of a game (one store per game played, the one of its save,
 * {@link GameSave#states}, given to its world by {@link EntityWorld#setStates}): the values of each entity of a map by
 * its identifier ({@link Entity#state()}), those of each map and its tiles changed ({@link #tiles(String)}), and the
 * entities removed for good. It survives the removal of the entities (a map left then visited again finds its levers as
 * they were). Everything else of an entity is transient: an enemy without state is made again at each visit.
 * <p>
 * The waits a script asks to save ({@link ScriptComponent#after(double, String, boolean)}) and the actions to save of the
 * scheduler of an entity ({@link io.github.mightycode.mightylib.scheduling.Scheduler#saved}) are kept with the entity.
 * <p>
 * JSON: {@code {"maps": {"room": {...}}, "tiles": {"room": [...]}, "entities": {"room#3": {"removedForGood": true,
 * "values": {...}, "waits": {"shut": {"left": 1.5}}, "actions": {"rain": {"left": 2, "period": 10}}}}}}, the tiles as
 * {@link TileChanges} writes them. One thread, the one of the world.
 */
public final class EntityStates {
    private final Map<String, SavedValues> maps = new LinkedHashMap<>();
    private final Map<String, TileChanges> tiles = new LinkedHashMap<>();
    private final Map<EntityId, SavedValues> entities = new LinkedHashMap<>();
    private final Set<EntityId> removedForGood = new LinkedHashSet<>();
    // The waits of the scripts to save, by the name of their function
    private final Map<EntityId, Map<String, SavedWait>> waits = new LinkedHashMap<>();
    // Those of their schedulers to save
    private final Map<EntityId, SavedActions> actions = new LinkedHashMap<>();

    /** An empty store. */
    public EntityStates() {}

    /** The values of a map (a room completed), made at the first call. */
    public SavedValues map(String name) {
        return maps.computeIfAbsent(EntityId.CheckMap(name), ignored -> new SavedValues());
    }

    /**
     * The tiles changed in a map, made at the first call: those of its {@link TileMapInstance}
     * ({@link EntityWorld#instance}), written as they are, nothing to copy.
     */
    public TileChanges tiles(String map) {
        return tiles.computeIfAbsent(EntityId.CheckMap(map), ignored -> new TileChanges());
    }

    // The map these changes are those of, null for the ones of nobody here (an instance that no save keeps)
    String mapOf(TileChanges changes) {
        for (Map.Entry<String, TileChanges> entry : tiles.entrySet()) {
            if (entry.getValue() == changes)
                return entry.getKey();
        }
        return null;
    }

    /** The values of an entity of a map, made at the first call. */
    public SavedValues of(EntityId id) {
        return entities.computeIfAbsent(Objects.requireNonNull(id, "id"), ignored -> new SavedValues());
    }

    // The waits of the script of an entity, made at the first call
    Map<String, SavedWait> waitsOf(EntityId id) {
        return waits.computeIfAbsent(Objects.requireNonNull(id, "id"), ignored -> new LinkedHashMap<>());
    }

    // The actions to save of the scheduler of an entity, made at the first call
    SavedActions actionsOf(EntityId id) {
        return actions.computeIfAbsent(Objects.requireNonNull(id, "id"), ignored -> new SavedActions());
    }

    private boolean hasActions(EntityId id) {
        SavedActions kept = actions.get(id);
        return kept != null && !kept.isEmpty();
    }

    /** True when the entity has values (maybe none written yet), waits or actions to save, or was removed for good. */
    public boolean has(EntityId id) {
        return entities.containsKey(id) || removedForGood.contains(id) || hasWaits(id) || hasActions(id);
    }

    boolean hasWaits(EntityId id) {
        Map<String, SavedWait> kept = waits.get(id);
        return kept != null && !kept.isEmpty();
    }

    /**
     * True when the entity was removed for good (a key picked up, an enemy beaten for ever):
     * {@link EntityWorld#spawnMap} no longer makes it.
     */
    public boolean isRemovedForGood(EntityId id) {
        return removedForGood.contains(id);
    }

    /**
     * See {@link #isRemovedForGood}; its values stay, not its waits nor its actions. An entity already in the world stays
     * there: {@link Entity#removeForGood()} does both.
     */
    public EntityStates setRemovedForGood(EntityId id, boolean removed) {
        Objects.requireNonNull(id, "id");
        if (removed) {
            removedForGood.add(id);
            waits.remove(id);
            actions.remove(id);
        } else {
            removedForGood.remove(id);
        }
        return this;
    }

    /** The entities that have values, in their order of creation, read-only. */
    public Map<EntityId, SavedValues> entities() {
        return Collections.unmodifiableMap(entities);
    }

    /** The entities removed for good, in the order of their removal, read-only. */
    public Set<EntityId> removedForGood() {
        return Collections.unmodifiableSet(removedForGood);
    }

    /** The maps that have values, in their order of creation, read-only. */
    public Map<String, SavedValues> maps() {
        return Collections.unmodifiableMap(maps);
    }

    /** The tiles changed by map, in their order of creation (maybe none in a map), read-only. */
    public Map<String, TileChanges> tiles() {
        return Collections.unmodifiableMap(tiles);
    }

    /**
     * Gives the state of an entity (its values, its removal for good) to another identifier: in the conversion of a save
     * (ISaveUpgrade), for an object made again in its map, or moved to another one. Nothing without state to move. Not
     * for an entity in a world, which keeps the values it has.
     *
     * @throws IllegalStateException if the other identifier has a state: nothing is moved
     */
    public void move(EntityId from, EntityId to) {
        Objects.requireNonNull(to, "to");
        if (!isWritten(from) || from.equals(to))
            return;
        if (isWritten(to))
            throw new IllegalStateException("The state of " + from + " can't be moved to " + to + ", which has one");
        moveState(from, to);
    }

    /**
     * Gives the values of a map, its tiles changed and the states of its entities to another name: in the conversion of
     * a save, as {@link #move}. Nothing for a map without any. Not for a map in play: its instance, made under a name,
     * keeps the tiles of this name.
     *
     * @throws IllegalStateException if the other map has values, tiles changed or states of entities: nothing is renamed
     */
    public void renameMap(String from, String to) {
        EntityId.CheckMap(to);
        Set<EntityId> moved = ofMap(from);
        if (from.equals(to) || !isWritten(from))
            return;
        if (isWritten(to))
            throw new IllegalStateException("The map " + from + " can't be renamed " + to + ", which has states");

        SavedValues renamed = maps.remove(from);
        if (renamed != null)
            maps.put(to, renamed);
        TileChanges renamedTiles = tiles.remove(from);
        if (renamedTiles != null)
            tiles.put(to, renamedTiles);
        for (EntityId id : moved)
            moveState(id, new EntityId(to, id.objectId()));
    }

    // What a file keeps of it: values made but never written are nothing
    private boolean isWritten(EntityId id) {
        SavedValues values = entities.get(id);
        return removedForGood.contains(id) || (values != null && !values.isEmpty()) || hasWaits(id)
                || hasActions(id);
    }

    private boolean isWritten(String map) {
        SavedValues values = maps.get(map);
        TileChanges changes = tiles.get(map);
        return (values != null && !values.isEmpty()) || (changes != null && !changes.isEmpty())
                || ofMap(map).stream().anyMatch(this::isWritten);
    }

    private void moveState(EntityId from, EntityId to) {
        SavedValues values = entities.remove(from);
        if (values != null)
            entities.put(to, values);
        Map<String, SavedWait> kept = waits.remove(from);
        if (kept != null)
            waits.put(to, kept);
        SavedActions keptActions = actions.remove(from);
        if (keptActions != null)
            actions.put(to, keptActions);
        if (removedForGood.remove(from))
            removedForGood.add(to);
    }

    // The entities of a map that have a state
    private Set<EntityId> ofMap(String name) {
        return Stream.of(entities.keySet(), removedForGood, waits.keySet(), actions.keySet()).flatMap(Set::stream)
                .filter(id -> id.map().equals(name)).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /**
     * Forgets the values of a map, its tiles changed and the states of its entities (the room as new); the other maps
     * keep theirs. An instance of the map in use shows the tiles of its file again.
     */
    public void resetMap(String name) {
        maps.remove(name);
        // Emptied, not replaced: the instances in use hold it
        TileChanges changes = tiles.get(name);
        if (changes != null)
            changes.clear();
        entities.keySet().removeIf(id -> id.map().equals(name));
        removedForGood.removeIf(id -> id.map().equals(name));
        waits.keySet().removeIf(id -> id.map().equals(name));
        actions.keySet().removeIf(id -> id.map().equals(name));
    }

    /** Forgets everything (a new game). */
    public void clear() {
        maps.clear();
        tiles.values().forEach(TileChanges::clear);
        entities.clear();
        removedForGood.clear();
        waits.clear();
        actions.clear();
    }

    // JSON

    /** The store in JSON (see the class), empty states left out. */
    public JSONObject toJson() {
        JSONObject mapsJson = new JSONObject();
        for (Map.Entry<String, SavedValues> entry : maps.entrySet()) {
            if (!entry.getValue().isEmpty())
                mapsJson.put(entry.getKey(), SavedJson.ToJson(entry.getValue()));
        }

        JSONObject tilesJson = new JSONObject();
        for (Map.Entry<String, TileChanges> entry : tiles.entrySet()) {
            if (!entry.getValue().isEmpty())
                tilesJson.put(entry.getKey(), entry.getValue().toJson());
        }

        JSONObject entitiesJson = new JSONObject();
        for (Map.Entry<EntityId, SavedValues> entry : entities.entrySet()) {
            if (!entry.getValue().isEmpty())
                entitiesJson.put(entry.getKey().toString(),
                        new JSONObject().put("values", SavedJson.ToJson(entry.getValue())));
        }
        for (EntityId id : removedForGood)
            EntityJson(entitiesJson, id).put("removedForGood", true);
        for (Map.Entry<EntityId, Map<String, SavedWait>> entry : waits.entrySet()) {
            if (entry.getValue().isEmpty())
                continue;
            JSONObject waitsJson = new JSONObject();
            entry.getValue().forEach((method, wait) -> SavedWaits.Put(waitsJson, method, wait.left, wait.period));
            EntityJson(entitiesJson, entry.getKey()).put("waits", waitsJson);
        }
        for (Map.Entry<EntityId, SavedActions> entry : actions.entrySet()) {
            if (!entry.getValue().isEmpty())
                EntityJson(entitiesJson, entry.getKey()).put("actions", entry.getValue().toJson());
        }
        return new JSONObject().put("maps", mapsJson).put("tiles", tilesJson).put("entities", entitiesJson);
    }

    private static JSONObject EntityJson(JSONObject entitiesJson, EntityId id) {
        JSONObject entity = entitiesJson.optJSONObject(id.toString());
        if (entity == null) {
            entity = new JSONObject().put("values", new JSONObject());
            entitiesJson.put(id.toString(), entity);
        }
        return entity;
    }

    private static void ReadWaits(JSONObject waitsJson, Map<String, SavedWait> waits) {
        // It puts itself among them
        SavedWaits.Read(waitsJson, (method, left, period) -> new SavedWait(waits, method, left, period));
    }

    /**
     * The store written by {@link #toJson}.
     *
     * @throws IllegalArgumentException when the JSON is not a store (a part missing, a value of another type, an
     *                                  identifier that is not {@code map#id})
     */
    public static EntityStates FromJson(JSONObject json) {
        EntityStates states = new EntityStates();
        try {
            // Each part is always written: read as empty, a missing one would be lost at the next write
            JSONObject mapsJson = json.getJSONObject("maps");
            for (String name : mapsJson.keySet())
                SavedJson.Read(mapsJson.getJSONObject(name), states.map(name));

            JSONObject tilesJson = json.getJSONObject("tiles");
            for (String name : tilesJson.keySet())
                states.tiles.put(EntityId.CheckMap(name), TileChanges.FromJson(tilesJson.getJSONArray(name)));

            JSONObject entitiesJson = json.getJSONObject("entities");
            for (String key : entitiesJson.keySet()) {
                JSONObject entity = entitiesJson.getJSONObject(key);
                EntityId id = EntityId.parse(key);
                if (entity.has("removedForGood") && entity.getBoolean("removedForGood"))
                    states.setRemovedForGood(id, true);
                JSONObject values = entity.getJSONObject("values");
                if (!values.isEmpty())
                    SavedJson.Read(values, states.of(id));
                // Not there before the engine saved them
                if (entity.has("waits"))
                    ReadWaits(entity.getJSONObject("waits"), states.waitsOf(id));
                if (entity.has("actions"))
                    states.actions.put(id, SavedActions.FromJson(entity.getJSONObject("actions")));
            }
        } catch (JSONException e) {
            throw new IllegalArgumentException("Not a store of entity states: " + e.getMessage(), e);
        }
        return states;
    }

    @Override
    public String toString() {
        return "EntityStates (" + entities.size() + " entities, " + removedForGood.size() + " removed for good, "
                + maps.size() + " maps, " + tiles.values().stream().mapToInt(TileChanges::count).sum()
                + " tiles changed)";
    }
}
