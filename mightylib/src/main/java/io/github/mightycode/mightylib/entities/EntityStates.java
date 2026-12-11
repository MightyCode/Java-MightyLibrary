package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * The persistent state of a game (one store per game played, given to its world by {@link EntityWorld#setStates}):
 * the state of each entity of a map by its identifier ({@link Entity#state()}), of each map, and of the game. It
 * survives the removal of the entities (a map left then visited again finds its levers as they were) and is saved by
 * the game where and when it chooses ({@link #save}, {@link #Load}: its save slot). Everything else of an entity is
 * transient: an enemy without state is made again at each visit.
 * <p>
 * JSON: {@code {"global": {...}, "maps": {"room": {...}}, "entities": {"room#3": {"removedForGood": true, "values":
 * {...}}}}}. One thread, the one of the world.
 */
public final class EntityStates {
    private final EntityState global = new EntityState();
    private final Map<String, EntityState> maps = new LinkedHashMap<>();
    private final Map<EntityId, EntityState> entities = new LinkedHashMap<>();

    /** An empty store. */
    public EntityStates() {}

    /** The values of the game. */
    public EntityState global() {
        return global;
    }

    /** The values of a map (a room completed), made at the first call. */
    public EntityState map(String name) {
        return maps.computeIfAbsent(EntityId.CheckMap(name), ignored -> new EntityState());
    }

    /** The state of an entity of a map, made at the first call. */
    public EntityState of(EntityId id) {
        return entities.computeIfAbsent(Objects.requireNonNull(id, "id"), ignored -> new EntityState());
    }

    /** True when the entity has a state (maybe empty). */
    public boolean has(EntityId id) {
        return entities.containsKey(id);
    }

    /** True when the entity of this identifier was removed for good, without making its state. */
    public boolean isRemovedForGood(EntityId id) {
        EntityState state = entities.get(id);
        return state != null && state.isRemovedForGood();
    }

    /** The identifiers that have a state, in their order of creation, read-only. */
    public Map<EntityId, EntityState> entities() {
        return Collections.unmodifiableMap(entities);
    }

    /** The maps that have values, in their order of creation, read-only. */
    public Map<String, EntityState> maps() {
        return Collections.unmodifiableMap(maps);
    }

    /** Forgets the values of a map and the states of its entities (the room as new); the other maps keep theirs. */
    public void resetMap(String name) {
        maps.remove(name);
        entities.keySet().removeIf(id -> id.map().equals(name));
    }

    /** Forgets everything (a new game). */
    public void clear() {
        global.clear();
        maps.clear();
        entities.clear();
    }

    // JSON

    /** The store in JSON (see the class), empty states left out. */
    public JSONObject toJson() {
        JSONObject json = new JSONObject();
        json.put("global", ValuesToJson(global));
        JSONObject mapsJson = new JSONObject();
        for (Map.Entry<String, EntityState> entry : maps.entrySet()) {
            if (!entry.getValue().isEmpty())
                mapsJson.put(entry.getKey(), ValuesToJson(entry.getValue()));
        }
        json.put("maps", mapsJson);
        JSONObject entitiesJson = new JSONObject();
        for (Map.Entry<EntityId, EntityState> entry : entities.entrySet()) {
            EntityState state = entry.getValue();
            if (state.isEmpty())
                continue;
            JSONObject entity = new JSONObject();
            if (state.isRemovedForGood())
                entity.put("removedForGood", true);
            entity.put("values", ValuesToJson(state));
            entitiesJson.put(entry.getKey().toString(), entity);
        }
        json.put("entities", entitiesJson);
        return json;
    }

    private static JSONObject ValuesToJson(EntityState state) {
        JSONObject json = new JSONObject();
        for (Map.Entry<String, Object> entry : state.values().entrySet())
            json.put(entry.getKey(), entry.getValue());
        return json;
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
            ValuesFromJson(json.optJSONObject("global"), states.global);
            JSONObject mapsJson = json.optJSONObject("maps");
            if (mapsJson != null) {
                for (String name : mapsJson.keySet())
                    ValuesFromJson(mapsJson.getJSONObject(name), states.map(name));
            }
            JSONObject entitiesJson = json.optJSONObject("entities");
            if (entitiesJson != null) {
                for (String id : entitiesJson.keySet()) {
                    JSONObject entity = entitiesJson.getJSONObject(id);
                    EntityState state = states.of(EntityId.parse(id));
                    state.setRemovedForGood(entity.optBoolean("removedForGood", false));
                    ValuesFromJson(entity.optJSONObject("values"), state);
                }
            }
        } catch (JSONException e) {
            throw new IllegalArgumentException("Not a store of entity states: " + e.getMessage(), e);
        }
        return states;
    }

    private static void ValuesFromJson(JSONObject json, EntityState state) {
        if (json == null)
            return;
        for (String key : json.keySet()) {
            Object value = json.get(key);
            if (value instanceof Boolean)
                state.setBool(key, (Boolean) value);
            else if (value instanceof String)
                state.setString(key, (String) value);
            else if (value instanceof Integer)
                state.setInt(key, (Integer) value);
            else if (value instanceof Number)
                state.setFloat(key, ((Number) value).floatValue());
            else
                throw new IllegalArgumentException("The value " + key + " is not a boolean, a number nor a string: "
                        + value);
        }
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
        return "EntityStates (" + entities.size() + " entities, " + maps.size() + " maps)";
    }
}
