package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.entities.IEntityFactory;

import java.util.Objects;

/**
 * The entity factories of a plugin by class name of the map objects (EngineRegistry.entities): the class written in
 * Tiled, as it is (case sensitive, no namespace: the class names are shared by the plugins). An object of a class
 * without factory stays data of its map. Read by each EntityWorld made on a thread of the engine.
 */
public final class EntitiesSection {
    private final Registrations registrations;
    private final EngineRegistry registry;

    EntitiesSection(Registrations registrations, EngineRegistry registry) {
        this.registrations = registrations;
        this.registry = registry;
    }

    /**
     * @throws IllegalArgumentException for an empty class name
     * @throws IllegalStateException    if a plugin already registered a factory for this class
     */
    public EntitiesSection register(String className, IEntityFactory factory) {
        registrations.checkOpen();
        check(className, factory);
        registrations.entityFactories.register(registry.namespace(), className, factory);
        return this;
    }

    /**
     * Replaces the factory of a previous plugin (the engine included) for this class: a mod that changes an entity.
     *
     * @throws IllegalStateException if no factory has this class
     */
    public EntitiesSection replace(String className, IEntityFactory factory) {
        registrations.checkOpen();
        check(className, factory);
        registrations.entityFactories.replace(registry.namespace(), className, factory);
        return this;
    }

    private static void check(String className, IEntityFactory factory) {
        Objects.requireNonNull(className, "className");
        Objects.requireNonNull(factory, "factory");
        if (className.isEmpty())
            throw new IllegalArgumentException("An entity factory has a class name");
    }
}
