package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.entities.EntityStates;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.saves.internal.SavedJson;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * A game played, all that its file keeps: the states of the entities of its maps, and one section by namespace (the
 * game, each of its mods). The section of a mod that is no longer there stays in the save.
 *
 * <p>JSON: {@code {"format": 1, "summary": {}, "states": {...}, "sections": {"mygame": {"version": 1, "values":
 * {"coins": 12}, "objects": {"inventory": {...}}}}}}, the states as in {@link EntityStates}. One thread, the main one
 * for the save played.
 */
public final class GameSave {
    private final EntityStates states;
    private final Map<String, SaveSection> sections = new LinkedHashMap<>();

    /** A new game: nothing in it. */
    public GameSave() {
        this(new EntityStates());
    }

    private GameSave(EntityStates states) {
        this.states = states;
    }

    /** The states of the entities, to give to the world of the scene ({@code EntityWorld.setStates}). */
    public EntityStates states() {
        return states;
    }

    /**
     * The section of a namespace, made at the first call.
     *
     * @throws IllegalArgumentException for a name that is not a namespace (a-z 0-9 _ . -)
     */
    public SaveSection section(String namespace) {
        return sections.computeIfAbsent(checked(namespace), ignored -> new SaveSection(SaveSection.FIRST_VERSION));
    }

    /** The sections by namespace, in their order of creation, read-only. */
    public Map<String, SaveSection> sections() {
        return Collections.unmodifiableMap(sections);
    }

    // ---- Objects ----

    /**
     * The object of the game this save keeps, always the same one: made at the first call, or read from the file. The
     * game changes it as any object, each write of the save writes it as it is then.
     *
     * @throws IllegalStateException if another {@link SavedObject} with this identifier was used, or if it can't be read
     */
    public <T> T get(SavedObject<T> object) {
        return section(object.identifier().namespace()).get(object);
    }

    /**
     * Replaces the object by another one, that {@link #get} then gives; what kept the previous one no longer sees the
     * one of the save.
     *
     * @throws IllegalStateException if another {@link SavedObject} with this identifier was used
     */
    public <T> GameSave set(SavedObject<T> object, T value) {
        Objects.requireNonNull(value, "value");
        section(object.identifier().namespace()).set(object, value);
        return this;
    }

    private static String checked(String namespace) {
        if (!Identifier.IsNamespace(namespace))
            throw new IllegalArgumentException("Invalid namespace of a section of a save ->" + namespace
                    + "<- (allowed : a-z 0-9 _ . -)");
        return namespace;
    }

    // JSON

    /**
     * The save as its file holds it (see the class), to write and not to change: it may share parts with the save.
     *
     * @throws IllegalStateException if one of its objects can't be written
     */
    public JSONObject toJson() {
        JSONObject sectionsJson = new JSONObject();
        for (Map.Entry<String, SaveSection> entry : sections.entrySet()) {
            SaveSection section = entry.getValue();
            sectionsJson.put(entry.getKey(), new JSONObject().put("version", section.version())
                    .put("values", SavedJson.ToJson(section.values()))
                    .put("objects", section.objectsToJson()));
        }
        return new JSONObject().put(SaveFormat.KEY, SaveFormat.CURRENT).put("summary", new JSONObject())
                .put("states", states.toJson()).put("sections", sectionsJson);
    }

    /**
     * The save written by {@link #toJson}, which keeps parts of this JSON: it must not change afterwards.
     *
     * @throws IllegalArgumentException when the JSON is not a save, or is one of a later format
     */
    public static GameSave FromJson(JSONObject json) {
        long format = SaveFormat.Of(json);
        if (format > SaveFormat.CURRENT)
            throw new IllegalArgumentException("A save of the format " + format + ", later than the one of this engine ("
                    + SaveFormat.CURRENT + ")");
        try {
            // Always written: without them, something else or a save cut by hand, never an empty game
            json.getJSONObject("summary");
            GameSave save = new GameSave(EntityStates.FromJson(json.getJSONObject("states")));
            JSONObject sectionsJson = json.getJSONObject("sections");
            for (String namespace : sectionsJson.keySet()) {
                JSONObject sectionJson = sectionsJson.getJSONObject(namespace);
                SaveSection section = new SaveSection(SaveFormat.Version(sectionJson, namespace));
                SavedJson.Read(sectionJson.getJSONObject("values"), section.values());
                JSONObject objectsJson = sectionJson.getJSONObject("objects");
                for (String name : objectsJson.keySet())
                    section.unread().put(Identifier.of(namespace, name).path(), objectsJson.getJSONObject(name));
                save.sections.put(checked(namespace), section);
            }
            return save;
        } catch (JSONException e) {
            throw new IllegalArgumentException("Not a save: " + e.getMessage(), e);
        }
    }

    @Override
    public String toString() {
        return "GameSave (" + states + ", sections " + sections.keySet() + ")";
    }
}
