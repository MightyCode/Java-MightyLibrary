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
 * A game played, all that its file keeps: the states of the entities of its maps, one section by namespace (the game,
 * each of its mods), and the summary that a menu shows. The section of a mod that is no longer there stays in the save.
 *
 * <p>JSON: {@code {"format": 1, "summary": {"id": "...", "slot": "slot1", "date": "2026-12-29T15:04:05Z", "playTime":
 * 1234.5, "version": "1.2.0", "values": {"mygame": {"room": "Cave"}}}, "states": {...}, "sections": {"mygame":
 * {"version": 1, "values": {"coins": 12}, "objects": {"inventory": {...}}}}}}, the states as in {@link EntityStates};
 * what the summary does not know is absent. One thread, the main one for the save played.
 */
public final class GameSave {
    private final EntityStates states;
    private final SaveDeclarations declarations;
    private final SaveSummary summary;
    private final Map<String, SaveSection> sections = new LinkedHashMap<>();

    /**
     * A new game, nothing in it, for a test or a tool: it knows no plugin, and takes any object. The save of a game
     * played is made by {@link GameSaves#create}.
     */
    public GameSave() {
        this(new EntityStates(), SaveDeclarations.UNKNOWN, new SaveSummary());
    }

    private GameSave(EntityStates states, SaveDeclarations declarations, SaveSummary summary) {
        this.states = states;
        this.declarations = declarations;
        this.summary = summary;
    }

    // A new game with these plugins, the section of each in its version
    static GameSave Create(SaveDeclarations declarations) {
        GameSave save = new GameSave(new EntityStates(), declarations, new SaveSummary());
        for (SaveDeclaration declaration : declarations.all())
            save.section(declaration.namespace());
        return save;
    }

    /** What a menu shows of the save: its date, the time played, values of the game. Always the same object. */
    public SaveSummary summary() {
        return summary;
    }

    /** The states of the entities, to give to the world of the scene ({@code EntityWorld.setStates}). */
    public EntityStates states() {
        return states;
    }

    /**
     * The section of a namespace, made at the first call; in the save of a game played, those of the plugins are always
     * there.
     *
     * @throws IllegalArgumentException for a name that is not a namespace (a-z 0-9 _ . -)
     */
    public SaveSection section(String namespace) {
        return sections.computeIfAbsent(checked(namespace), name -> new SaveSection(declarations.version(name)));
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
     * @throws IllegalStateException if no plugin declared it (EngineRegistry.saves), if another {@link SavedObject} with
     *                               this identifier was used, or if it can't be read; a save made by the constructor or
     *                               by {@link #FromJson} takes any object
     */
    public <T> T get(SavedObject<T> object) {
        declarations.checkDeclared(object);
        return section(object.identifier().namespace()).get(object);
    }

    /**
     * Whether the save keeps this object, read from its file or already used: {@link #get} would not make a new one.
     * Makes nothing, not even its section, to know what a save holds (the one of another game in the same folder).
     *
     * @throws IllegalStateException if no plugin declared it, or if another {@link SavedObject} with this identifier
     *                               was used
     */
    public boolean has(SavedObject<?> object) {
        declarations.checkDeclared(object);
        SaveSection section = sections.get(object.identifier().namespace());
        return section != null && section.has(object);
    }

    /**
     * Replaces the object by another one, that {@link #get} then gives; what kept the previous one no longer sees the
     * one of the save.
     *
     * @throws IllegalStateException as {@link #get}
     */
    public <T> GameSave set(SavedObject<T> object, T value) {
        Objects.requireNonNull(value, "value");
        declarations.checkDeclared(object);
        section(object.identifier().namespace()).set(object, value);
        return this;
    }

    static boolean isNamespace(String name) {
        return Identifier.IsNamespace(name);
    }

    static String checked(String namespace) {
        if (!isNamespace(namespace))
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
        return new JSONObject().put(SaveFormat.KEY, SaveFormat.CURRENT).put("summary", summary.toJson())
                .put("states", states.toJson()).put("sections", sectionsJson);
    }

    /**
     * The save written by {@link #toJson}, which keeps parts of this JSON: it must not change afterwards.
     * For a test or a tool: nothing is converted, any object is accepted.
     *
     * @throws IllegalArgumentException when the JSON is not a save, or is one of a later format
     */
    public static GameSave FromJson(JSONObject json) {
        return FromJson(json, SaveDeclarations.UNKNOWN);
    }

    // As the file holds it: neither converted nor its objects read (SaveReading)
    static GameSave FromJson(JSONObject json, SaveDeclarations declarations) {
        long format = SaveFormat.Of(json);
        if (format > SaveFormat.CURRENT)
            throw new IllegalArgumentException("A save of the format " + format + ", later than the one of this engine ("
                    + SaveFormat.CURRENT + ")");
        try {
            // Always written: without them, something else or a save cut by hand, never an empty game
            SaveSummary summary = SaveSummary.FromJson(json.get("summary"));
            GameSave save = new GameSave(EntityStates.FromJson(json.getJSONObject("states")), declarations, summary);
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
