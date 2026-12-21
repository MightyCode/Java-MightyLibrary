package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import org.joml.Vector4f;

/**
 * What a factory knows when it makes the entity of a map object ({@link IEntityFactory}): the world, the group of the
 * map, the object layer, and the box of the object in units of the world (its box in the map divided by the pixels per
 * unit of the map, plus the offset of the group). One context per {@link EntityWorld#spawnMap}, valid during the call
 * of the factory only.
 */
public final class EntitySpawnContext {
    private final EntityWorld world;
    private final EntityGroup group;
    private final Vector4f box = new Vector4f();
    private MapObject object;
    private ObjectLayer layer;
    private int layerIndex;

    EntitySpawnContext(EntityWorld world, EntityGroup group) {
        this.world = world;
        this.group = group;
    }

    void set(MapObject object, ObjectLayer layer, int layerIndex) {
        this.object = object;
        this.layer = layer;
        this.layerIndex = layerIndex;
        object.boxInUnits(group.map(), box);
        box.x += group.offsetX();
        box.y += group.offsetY();
    }

    /** The world the entity is made for. */
    public EntityWorld world() {
        return world;
    }

    /** The group of the map being spawned. */
    public EntityGroup group() {
        return group;
    }

    /** The map. */
    public TileMap map() {
        return group.map();
    }

    // The object of the map being spawned (MapRoutes)
    MapObject object() {
        return object;
    }

    /** The object layer of the object. */
    public ObjectLayer layer() {
        return layer;
    }

    /** The index of the object layer among the layers of the map ({@code TileMap.layers()}): the layer of the entity. */
    public int layerIndex() {
        return layerIndex;
    }

    /** The identifier the entity will have: the name of the group and the id of the object. */
    public EntityId id() {
        return new EntityId(group.name(), object.id());
    }

    /** The left side of the box of the object in the world, units. */
    public float x() {
        return box.x;
    }

    /** The top side, units. */
    public float y() {
        return box.y;
    }

    /** The width, units (0 for a point). */
    public float width() {
        return box.z;
    }

    /** The height, units (0 for a point). */
    public float height() {
        return box.w;
    }

    /**
     * Gives the entity the box of the object in the world ({@link #x()}, {@link #y()}, {@link #width()},
     * {@link #height()}).
     *
     * @return the entity
     */
    public <T extends Entity> T place(T entity) {
        entity.setBox(box.x, box.y, box.z, box.w);
        return entity;
    }
}
