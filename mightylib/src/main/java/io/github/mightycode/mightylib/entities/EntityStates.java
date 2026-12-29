package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.SavedValues;
import io.github.mightycode.mightylib.saves.internal.SavedJson;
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
 * its identifier ({@link Entity#state()}), those of each map, and the entities removed for good. It survives the
 * removal of the entities (a map left then visited again finds its levers as they were). Everything else of an entity
 * is transient: an enemy without state is made again at each visit.
 * <p>
 * JSON: {@code {"maps": {"room": {...}}, "entities": {"room#3": {"removedForGood": true, "values": {...}}}}}. One
 * thread, the one of the world.
 */
public final class EntityStates {
    private final Map<String, SavedValues> maps = new LinkedHashMap<>();
    private final Map<EntityId, SavedValues> entities = new LinkedHashMap<>();
    private final Set<EntityId> removedForGood = new LinkedHashSet<>();

    /** An empty store. */
    public EntityStates() {}

    /** The values of a map (a room completed), made at the first call. */
    public SavedValues map(String name) {
        return maps.computeIfAbsent(EntityId.CheckMap(name), ignored -> new SavedValues());
    }

    /** The values of an entity of a map, made at the first call. */
    public SavedValues of(EntityId id) {
        return entities.computeIfAbsent(Objects.requireNonNull(id, "id"), ignored -> new SavedValues());
    }

    /** True when the entity has values (maybe none written yet) or was removed for good. */
    public boolean has(EntityId id) {
        return entities.containsKey(id) || removedForGood.contains(id);
    }

    /**
     * True when the entity was removed for good (a key picked up, an enemy beaten for ever):
     * {@link EntityWorld#spawnMap} no longer makes it.
     */
    public boolean isRemovedForGood(EntityId id) {
        return removedForGood.contains(id);
    }

    /**
     * See {@link #isRemovedForGood}; its values stay. An entity already in the world stays there:
     * {@link Entity#removeForGood()} does both.
     */
    public EntityStates setRemovedForGood(EntityId id, boolean removed) {
        Objects.requireNonNull(id, "id");
        if (removed)
            removedForGood.add(id);
        else
            removedForGood.remove(id);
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
     * Gives the values of a map and the states of its entities to another name: in the conversion of a save, as
     * {@link #move}. Nothing for a map without any.
     *
     * @throws IllegalStateException if the other map has values, or states of entities: nothing is renamed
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
        for (EntityId id : moved)
            moveState(id, new EntityId(to, id.objectId()));
    }

    // What a file keeps of it: values made but never written are nothing
    private boolean isWritten(EntityId id) {
        SavedValues values = entities.get(id);
        return removedForGood.contains(id) || (values != null && !values.isEmpty());
    }

    private boolean isWritten(String map) {
        SavedValues values = maps.get(map);
        return (values != null && !values.isEmpty()) || ofMap(map).stream().anyMatch(this::isWritten);
    }

    private void moveState(EntityId from, EntityId to) {
        SavedValues values = entities.remove(from);
        if (values != null)
            entities.put(to, values);
        if (removedForGood.remove(from))
            removedForGood.add(to);
    }

    // The entities of a map that have a state
    private Set<EntityId> ofMap(String name) {
        return Stream.concat(entities.keySet().stream(), removedForGood.stream()).filter(id -> id.map().equals(name))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Forgets the values of a map and the states of its entities (the room as new); the other maps keep theirs. */
    public void resetMap(String name) {
        maps.remove(name);
        entities.keySet().removeIf(id -> id.map().equals(name));
        removedForGood.removeIf(id -> id.map().equals(name));
    }

    /** Forgets everything (a new game). */
    public void clear() {
        maps.clear();
        entities.clear();
        removedForGood.clear();
    }

    // JSON

    /** The store in JSON (see the class), empty states left out. */
    public JSONObject toJson() {
        JSONObject mapsJson = new JSONObject();
        for (Map.Entry<String, SavedValues> entry : maps.entrySet()) {
            if (!entry.getValue().isEmpty())
                mapsJson.put(entry.getKey(), SavedJson.ToJson(entry.getValue()));
        }

        JSONObject entitiesJson = new JSONObject();
        for (Map.Entry<EntityId, SavedValues> entry : entities.entrySet()) {
            if (!entry.getValue().isEmpty())
                entitiesJson.put(entry.getKey().toString(),
                        new JSONObject().put("values", SavedJson.ToJson(entry.getValue())));
        }
        for (EntityId id : removedForGood) {
            JSONObject entity = entitiesJson.optJSONObject(id.toString());
            if (entity == null) {
                entity = new JSONObject().put("values", new JSONObject());
                entitiesJson.put(id.toString(), entity);
            }
            entity.put("removedForGood", true);
        }
        return new JSONObject().put("maps", mapsJson).put("entities", entitiesJson);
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

            JSONObject entitiesJson = json.getJSONObject("entities");
            for (String key : entitiesJson.keySet()) {
                JSONObject entity = entitiesJson.getJSONObject(key);
                EntityId id = EntityId.parse(key);
                if (entity.has("removedForGood") && entity.getBoolean("removedForGood"))
                    states.setRemovedForGood(id, true);
                JSONObject values = entity.getJSONObject("values");
                if (!values.isEmpty())
                    SavedJson.Read(values, states.of(id));
            }
        } catch (JSONException e) {
            throw new IllegalArgumentException("Not a store of entity states: " + e.getMessage(), e);
        }
        return states;
    }

    @Override
    public String toString() {
        return "EntityStates (" + entities.size() + " entities, " + removedForGood.size() + " removed for good, "
                + maps.size() + " maps)";
    }
}
