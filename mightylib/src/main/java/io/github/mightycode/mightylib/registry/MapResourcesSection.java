package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.map.MapResourceProperties;

/**
 * The properties of the map objects whose text names a resource (EngineRegistry.mapResources): the reader of a map
 * declares those resources as dependencies of the map. The property name is written in Tiled as it is (case
 * sensitive, no namespace: the property names are shared by the plugins). The engine registers {@code LuaScript}.
 */
public final class MapResourcesSection {
    private final Registrations registrations;
    private final EngineRegistry registry;

    MapResourcesSection(Registrations registrations, EngineRegistry registry) {
        this.registrations = registrations;
        this.registry = registry;
    }

    /**
     * The text of the property of this name names a resource of this type.
     *
     * @throws IllegalArgumentException for an empty name
     * @throws IllegalStateException    if a plugin already registered this property
     */
    public MapResourcesSection resource(String property, Class<? extends DataType> type) {
        registrations.checkOpen();
        MapResourceProperties.Check(property, type);
        registrations.mapResources.register(registry.namespace(), property, type);
        return this;
    }

    /**
     * Replaces the type of a property registered by a previous plugin (the engine included).
     *
     * @throws IllegalStateException if no plugin registered this property
     */
    public MapResourcesSection replace(String property, Class<? extends DataType> type) {
        registrations.checkOpen();
        MapResourceProperties.Check(property, type);
        registrations.mapResources.replace(registry.namespace(), property, type);
        return this;
    }
}
