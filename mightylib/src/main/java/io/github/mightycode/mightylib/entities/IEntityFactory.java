package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.resources.map.MapObject;

/**
 * Makes the entity of a map object of one class (registered by the class name of the object, as written in Tiled:
 * {@code EngineRegistry.entities()}, or in an {@link EntityFactories} given to the world). Called by
 * {@link EntityWorld#spawnMap} on the thread of the world, before the entity is added.
 */
@FunctionalInterface
public interface IEntityFactory {
    /**
     * Makes the entity of the object: placed by the factory (usually {@link EntitySpawnContext#place}); its
     * identifier and its layer are set by the world after the return.
     *
     * @param object  the object of the map (its name, class, properties, shape in pixels of the map)
     * @param context the map, the world, the box of the object in units of the world
     * @return the entity, or {@code null} to leave the object as data of the map
     */
    Entity create(MapObject object, EntitySpawnContext context);
}
