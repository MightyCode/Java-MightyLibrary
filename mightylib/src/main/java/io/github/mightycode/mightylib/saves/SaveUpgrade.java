package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.entities.EntityStates;
import io.github.mightycode.mightylib.registry.Identifier;
import org.json.JSONObject;

import java.util.Objects;
import java.util.Optional;

/**
 * What a step of conversion ({@link ISaveUpgrade}) reads and changes: the section of its plugin, its objects in JSON,
 * and the states of the entities of the save. Used during the step only.
 */
public final class SaveUpgrade {
    private final String namespace;
    private final SaveSection section;
    private final EntityStates states;

    SaveUpgrade(String namespace, SaveSection section, EntityStates states) {
        this.namespace = namespace;
        this.section = section;
        this.states = states;
    }

    /** The simple values of the section. */
    public SavedValues values() {
        return section.values();
    }

    /**
     * An object as its {@link SavedObject} wrote it, to change in place; empty if the save has none (the game had not
     * used it yet).
     *
     * @param name the identifier without its namespace: "inventory" for "mygame:inventory"
     */
    public Optional<JSONObject> object(String name) {
        return Optional.ofNullable(section.unread().get(checked(name)));
    }

    /** Puts an object in the save, or replaces it. */
    public SaveUpgrade setObject(String name, JSONObject json) {
        section.unread().put(checked(name), Objects.requireNonNull(json, "json"));
        return this;
    }

    /** Takes an object out; nothing for one the save does not have. */
    public SaveUpgrade removeObject(String name) {
        section.unread().remove(checked(name));
        return this;
    }

    /**
     * The states of the entities of all the maps, those of the mods included: {@link EntityStates#move} for an object
     * that has another identifier in its map, {@link EntityStates#renameMap}.
     */
    public EntityStates states() {
        return states;
    }

    // A mistake in the name would otherwise look like an absent object
    private String checked(String name) {
        return Identifier.of(namespace, name).path();
    }
}
