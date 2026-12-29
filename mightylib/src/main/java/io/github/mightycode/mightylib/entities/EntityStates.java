package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.saves.SavedValues;
import io.github.mightycode.mightylib.saves.internal.SavedJson;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * The persistent state of the entities of a game (one store per game played, given to its world by
 * {@link EntityWorld#setStates}): the values of each entity of a map by its identifier ({@link Entity#state()}), those
 * of each map, and the entities removed for good. It survives the removal of the entities (a map left then visited
 * again finds its levers as they were). Everything else of an entity is transient: an enemy without state is made
 * again at each visit.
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
     * @throws IllegalArgumentException when the JSON is not a store (a value of another type, an identifier that is
     *                                  not {@code map#id})
     */
    public static EntityStates FromJson(JSONObject json) {
        EntityStates states = new EntityStates();
        try {
            JSONObject mapsJson = SavedJson.Optional(json, "maps");
            for (String name : mapsJson.keySet())
                SavedJson.Read(mapsJson.getJSONObject(name), states.map(name));

            JSONObject entitiesJson = SavedJson.Optional(json, "entities");
            for (String key : entitiesJson.keySet()) {
                JSONObject entity = entitiesJson.getJSONObject(key);
                EntityId id = EntityId.parse(key);
                if (entity.has("removedForGood") && entity.getBoolean("removedForGood"))
                    states.setRemovedForGood(id, true);
                JSONObject values = SavedJson.Optional(entity, "values");
                if (!values.isEmpty())
                    SavedJson.Read(values, states.of(id));
            }
        } catch (JSONException e) {
            throw new IllegalArgumentException("Not a store of entity states: " + e.getMessage(), e);
        }
        return states;
    }

    // Player data

    /**
     * Writes the store in the folder of the player (asynchronous, atomic: {@link PlayerData#write}).
     *
     * @param path path in the folder of the player, a save slot chosen by the game ({@code saves/slot1/entities.json})
     */
    public CompletableFuture<Void> save(PlayerData data, String path) {
        return data.write(path, toJson().toString(2));
    }

    /**
     * Reads a store written by {@link #save}: an empty store when the file is absent; an empty store and a WARNING
     * when it can't be read or is not a store (the game goes on, its save lost).
     */
    public static EntityStates Load(PlayerData data, String path) {
        Optional<String> text;
        try {
            text = data.readString(path);
        } catch (IOException e) {
            Logger.Warn(Logger.CATEGORY_ENTITIES, "Entity states " + path + " can't be read, empty states: " + e);
            return new EntityStates();
        }
        if (text.isEmpty())
            return new EntityStates();
        try {
            return FromJson(new JSONObject(text.get()));
        } catch (JSONException | IllegalArgumentException e) {
            Logger.Warn(Logger.CATEGORY_ENTITIES, "Entity states " + path + " are not valid, empty states: "
                    + e.getMessage());
            return new EntityStates();
        }
    }

    @Override
    public String toString() {
        return "EntityStates (" + entities.size() + " entities, " + removedForGood.size() + " removed for good, "
                + maps.size() + " maps)";
    }
}
