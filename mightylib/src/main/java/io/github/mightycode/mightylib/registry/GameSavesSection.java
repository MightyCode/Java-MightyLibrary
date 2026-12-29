package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.saves.SaveDeclaration;
import io.github.mightycode.mightylib.saves.SavedObject;

import java.util.ArrayList;
import java.util.List;

/**
 * What a plugin keeps in the saves of the game (EngineRegistry.saves), in the section of its namespace: its objects and
 * the version of their layout. A plugin that only keeps simple values (SaveSection.values) declares nothing: its
 * section is in version 1.
 */
public final class GameSavesSection {
    private static final int FIRST_VERSION = 1;

    private final Registrations registrations;
    private final EngineRegistry registry;
    // 0: not given
    private int version;
    private final List<SavedObject<?>> objects = new ArrayList<>();

    GameSavesSection(Registrations registrations, EngineRegistry registry) {
        this.registrations = registrations;
        this.registry = registry;
    }

    /**
     * The version of the layout of the section, from 1 (the default), to increase when a published game changes it. A
     * save whose section is of a later version is refused (ESaveState.TOO_RECENT).
     *
     * @throws IllegalArgumentException below 1
     * @throws IllegalStateException    if it was already given
     */
    public GameSavesSection version(int version) {
        registrations.checkOpen();
        if (version < FIRST_VERSION)
            throw new IllegalArgumentException("The version of the saves of " + registry.namespace() + " is from "
                    + FIRST_VERSION + ": " + version);
        if (this.version != 0)
            throw new IllegalStateException("The version of the saves of " + registry.namespace() + " is given twice: "
                    + this.version + ", " + version);
        this.version = version;
        return this;
    }

    /**
     * An object of the game, read with each save, then given by GameSave.get.
     *
     * @throws IllegalArgumentException if the identifier is outside the namespace of the plugin
     * @throws IllegalStateException    if an object has this identifier
     */
    public GameSavesSection object(SavedObject<?> object) {
        registrations.checkOpen();
        registry.checkNamespace(object.identifier());
        for (SavedObject<?> other : objects) {
            if (other.identifier().equals(object.identifier()))
                throw new IllegalStateException("The object " + object + " of the saves is declared twice");
        }
        objects.add(object);
        return this;
    }

    // At the freeze
    SaveDeclaration declaration() {
        return new SaveDeclaration(registry.namespace(), version == 0 ? FIRST_VERSION : version, objects);
    }
}
