package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The entities made from the objects of one map by {@link EntityWorld#spawnMap}, at one offset: removed together by
 * {@link EntityWorld#removeGroup} (their persistent state is kept). The same map can be spawned twice at two offsets
 * (two groups whose entities share their identifiers).
 */
public final class EntityGroup {
    private final EntityWorld world;
    private final String name;
    private final TileMapInstance tiles;
    private final float offsetX;
    private final float offsetY;
    private final List<Entity> entities = new ArrayList<>();
    private final List<Entity> entitiesView = Collections.unmodifiableList(entities);
    private boolean removed;

    EntityGroup(EntityWorld world, String name, TileMapInstance tiles, float offsetX, float offsetY) {
        this.world = world;
        this.name = name;
        this.tiles = tiles;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
    }

    /** The world of the group. */
    public EntityWorld world() {
        return world;
    }

    /** The name of the map, the first part of the identifiers of its entities. */
    public String name() {
        return name;
    }

    /** The map as its file gives it: its objects, its properties. */
    public TileMap map() {
        return tiles.map();
    }

    /** The map in play: its tiles, read and changed by the game. */
    public TileMapInstance tiles() {
        return tiles;
    }

    /** The offset of the map in the world, units. */
    public float offsetX() {
        return offsetX;
    }

    /** The offset of the map in the world, units. */
    public float offsetY() {
        return offsetY;
    }

    /**
     * The entities made for the group, in the order of the objects of the map (removed ones included), then those its
     * scripts created, until they leave their world; read-only. The list is live: removing a created entity outside of
     * a pass takes it out at once, so a loop that removes entities walks the list from its end.
     */
    public List<Entity> entities() {
        return entitiesView;
    }

    /** True once {@link EntityWorld#removeGroup} or {@link EntityWorld#clear} removed it. */
    public boolean isRemoved() {
        return removed;
    }

    @Override
    public String toString() {
        return "group " + name + " (" + entities.size() + " entities at " + offsetX + ", " + offsetY + ")";
    }

    void addEntity(Entity entity) {
        entities.add(entity);
    }

    void removeEntity(Entity entity) {
        entities.remove(entity);
    }

    void setRemoved() {
        removed = true;
    }
}
