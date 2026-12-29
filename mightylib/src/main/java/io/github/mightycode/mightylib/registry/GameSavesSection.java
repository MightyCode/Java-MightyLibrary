package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.saves.ISaveUpgrade;
import io.github.mightycode.mightylib.saves.SaveDeclaration;
import io.github.mightycode.mightylib.saves.SavedObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What a plugin keeps in the saves of the game (EngineRegistry.saves), in the section of its namespace: its objects, the
 * version of their layout and the steps that convert the older ones. A plugin that only keeps simple values
 * (SaveSection.values) declares nothing: its section is in version 1.
 */
public final class GameSavesSection {
    private static final int FIRST_VERSION = 1;

    private final Registrations registrations;
    private final EngineRegistry registry;
    // 0: not given
    private int version;
    private final List<SavedObject<?>> objects = new ArrayList<>();
    private final Map<Integer, ISaveUpgrade> upgrades = new HashMap<>();

    GameSavesSection(Registrations registrations, EngineRegistry registry) {
        this.registrations = registrations;
        this.registry = registry;
    }

    /**
     * The version of the layout of the section, from 1 (the default), to increase when a published game changes it, or
     * renames a map or an entity whose state is saved: each number needs its step ({@link #upgrade}), or the engine does
     * not start. A save whose section is of a later version is refused (ESaveState.TOO_RECENT).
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

    /**
     * The step that converts the sections of a version to the next one. The steps are called in their order, from the
     * version of the save to the one of the plugin; between plugins, in the order of the plugins. They all stay: a
     * player may come back with a save of the first version.
     *
     * @param from from 1 to the version before {@link #version}
     * @throws IllegalArgumentException below 1
     * @throws IllegalStateException    if this version has a step
     */
    public GameSavesSection upgrade(int from, ISaveUpgrade step) {
        registrations.checkOpen();
        Objects.requireNonNull(step, "step");
        if (from < FIRST_VERSION)
            throw new IllegalArgumentException("A step converts the saves of " + registry.namespace()
                    + " from a version, from " + FIRST_VERSION + ": " + from);
        if (upgrades.putIfAbsent(from, step) != null)
            throw new IllegalStateException("Two steps convert the saves of " + registry.namespace()
                    + " from the version " + from);
        return this;
    }

    // At the freeze: refuses a step missing, or one too many
    SaveDeclaration declaration() {
        return new SaveDeclaration(registry.namespace(), version == 0 ? FIRST_VERSION : version, objects,
                upgrades);
    }
}
