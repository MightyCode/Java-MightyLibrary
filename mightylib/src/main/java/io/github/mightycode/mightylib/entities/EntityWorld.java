package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The entities of a game: a flat list of {@link Entity}, updated in the order they were added
 * ({@link #update(float)}, once per tick in the update of the scene), drawn by layer then depth ({@link #draw()}),
 * found by name, identifier or type.
 * <p>
 * Changes are never made during a pass: an entity added or removed during {@link #update} or {@link #draw} (by a hook)
 * joins or leaves the world at the end of that pass, an entity added during an update is updated from the next one;
 * an entity whose removal is asked is no longer updated nor drawn. Outside a pass, {@link #add} and {@link #remove}
 * take effect at once.
 * <p>
 * Plain Java: no OpenGL nor engine for its logic, deterministic, nothing allocated per update once its lists have
 * grown. Not thread-safe: created, changed and updated on one thread.
 */
public final class EntityWorld {
    /** Name of a world created without a name. */
    public static final String DEFAULT_NAME = "entities";

    private final String name;

    private final ArrayList<Entity> entities;
    private final List<Entity> entitiesView;
    private final ArrayList<Entity> pendingAdds;
    private final ArrayList<Entity> batch;
    private boolean pendingRemovals;
    // A pass (update, draw, hooks of a change) runs: changes wait for its end
    private boolean passing;
    private long nextOrder;

    private final OrderedIndex<String> byName;
    // The types asked to the type queries, each with its entities in their order (subtypes included)
    private final Map<Class<?>, ArrayList<Entity>> byType;
    private final ArrayList<Class<?>> trackedTypes;
    private final ArrayList<ArrayList<Entity>> trackedLists;

    /** A world named {@link #DEFAULT_NAME}. */
    public EntityWorld() {
        this(DEFAULT_NAME);
    }

    /**
     * @param name name of the world for the command {@code entities}
     */
    public EntityWorld(String name) {
        this.name = Objects.requireNonNull(name, "name");
        entities = new ArrayList<>();
        entitiesView = Collections.unmodifiableList(entities);
        pendingAdds = new ArrayList<>();
        batch = new ArrayList<>();
        byName = new OrderedIndex<>();
        byType = new HashMap<>();
        trackedTypes = new ArrayList<>();
        trackedLists = new ArrayList<>();
    }

    /** The name of the world. */
    public String name() {
        return name;
    }

    // Changes

    /**
     * Adds an entity: at once outside a pass (its {@code onAdded} then {@code onAwake} called before the return), at
     * the end of the pass during one.
     *
     * @throws IllegalStateException when the entity is in a world, this one included
     */
    public void add(Entity entity) {
        Objects.requireNonNull(entity, "entity");
        if (entity.world() != null)
            throw new IllegalStateException(entity + " is already in the world " + entity.world().name());
        entity.setWorld(this);
        entity.setPlace(Entity.PENDING_ADD);
        entity.setOrder(nextOrder++);
        pendingAdds.add(entity);
        if (!passing)
            applyChanges();
    }

    /**
     * Removes an entity: at once outside a pass (its {@code onRemoved} called before the return), at the end of the
     * pass during one, the entity no longer updated nor drawn meanwhile. An entity whose addition was not done yet
     * leaves without any hook.
     *
     * @return false when the entity is not in this world or its removal was already asked
     */
    public boolean remove(Entity entity) {
        if (entity == null || entity.world() != this)
            return false;
        switch (entity.place()) {
            case Entity.PENDING_ADD:
                pendingAdds.remove(entity);
                entity.setWorld(null);
                entity.setPlace(Entity.FREE);
                return true;
            case Entity.ADDED:
                entity.setPlace(Entity.PENDING_REMOVE);
                pendingRemovals = true;
                if (!passing)
                    applyChanges();
                return true;
            default:
                return false;
        }
    }

    /** Removes every entity (see {@link #remove}). */
    public void clear() {
        for (int i = pendingAdds.size() - 1; i >= 0; --i)
            remove(pendingAdds.get(i));
        boolean wasPassing = passing;
        passing = true;
        for (int i = 0; i < entities.size(); ++i)
            remove(entities.get(i));
        passing = wasPassing;
        if (!passing)
            applyChanges();
    }

    // The additions and removals asked, in their order, until none is left (hooks may ask more)
    private void applyChanges() {
        while (pendingRemovals || !pendingAdds.isEmpty()) {
            if (pendingRemovals)
                applyRemovals();
            if (!pendingAdds.isEmpty())
                applyAdditions();
        }
    }

    private void applyRemovals() {
        pendingRemovals = false;
        int kept = 0;
        for (int i = 0; i < entities.size(); ++i) {
            Entity entity = entities.get(i);
            if (entity.place() == Entity.PENDING_REMOVE)
                batch.add(entity);
            else
                entities.set(kept++, entity);
        }
        for (int i = entities.size() - 1; i >= kept; --i)
            entities.remove(i);
        // Out of the queries before any hook runs
        for (int i = 0; i < batch.size(); ++i)
            unindex(batch.get(i));

        passing = true;
        try {
            for (int i = 0; i < batch.size(); ++i)
                leave(batch.get(i));
        } finally {
            passing = false;
            batch.clear();
        }
    }

    private void leave(Entity entity) {
        if (entity.isAddedHookCalled()) {
            entity.setAddedHookCalled(false);
            try {
                entity.onRemoved();
            } catch (RuntimeException e) {
                Logger.Error(Logger.CATEGORY_ENTITIES, "Entity " + entity + ": onRemoved threw", e);
            }
        }
        List<EntityComponent> components = entity.componentList();
        entity.beginComponentPass();
        try {
            for (int i = 0; i < components.size(); ++i) {
                EntityComponent component = components.get(i);
                if (component.isAttached())
                    detachComponent(entity, component);
            }
        } finally {
            entity.endComponentPass();
        }
        entity.setPlace(Entity.FREE);
        entity.setWorld(null);
    }

    private void applyAdditions() {
        batch.addAll(pendingAdds);
        pendingAdds.clear();
        for (int i = 0; i < batch.size(); ++i) {
            Entity entity = batch.get(i);
            entity.setPlace(Entity.ADDED);
            entities.add(entity);
            index(entity);
        }

        passing = true;
        try {
            for (int i = 0; i < batch.size(); ++i)
                enter(batch.get(i));
            for (int i = 0; i < batch.size(); ++i) {
                Entity entity = batch.get(i);
                if (entity.place() != Entity.ADDED)
                    continue;
                try {
                    entity.onAwake();
                } catch (RuntimeException e) {
                    fail(entity, "onAwake", e);
                }
            }
        } finally {
            passing = false;
            batch.clear();
        }
    }

    private void enter(Entity entity) {
        List<EntityComponent> components = entity.componentList();
        entity.beginComponentPass();
        try {
            for (int i = 0; i < components.size() && entity.place() == Entity.ADDED; ++i) {
                EntityComponent component = components.get(i);
                if (!component.isAttached() && !component.isDetached())
                    attach(entity, component);
            }
        } finally {
            entity.endComponentPass();
        }
        if (entity.place() != Entity.ADDED)
            return;
        entity.setAddedHookCalled(true);
        try {
            entity.onAdded(this);
        } catch (RuntimeException e) {
            fail(entity, "onAdded", e);
        }
    }

    // A component starts to live in the world (Entity.add on an entity in it, or its entity entering it)
    void attach(Entity entity, EntityComponent component) {
        component.setAttached(true);
        try {
            component.onAdded(entity);
        } catch (RuntimeException e) {
            fail(entity, component + ".onAdded", e);
        }
    }

    // A component taken out of an entity in the world
    void detach(Entity entity, EntityComponent component) {
        detachComponent(entity, component);
    }

    private static void detachComponent(Entity entity, EntityComponent component) {
        component.setAttached(false);
        try {
            component.onRemoved();
        } catch (RuntimeException e) {
            Logger.Error(Logger.CATEGORY_ENTITIES, "Entity " + entity + ": " + component + ".onRemoved threw", e);
        }
    }

    // A hook threw: the entity leaves the world, the game goes on
    private void fail(Entity entity, String hook, RuntimeException e) {
        Logger.Error(Logger.CATEGORY_ENTITIES, "Entity " + entity + ": " + hook + " threw, the entity is removed", e);
        remove(entity);
    }

    // Passes

    /**
     * Updates the active entities in the order they were added (each one: its components then
     * {@link Entity#update}), then applies the additions and removals asked meanwhile. Called once per tick.
     *
     * @param seconds the duration of the tick
     * @throws IllegalStateException when called during a pass of this world (by a hook)
     */
    public void update(float seconds) {
        beginPass("update");
        try {
            int count = entities.size();
            for (int i = 0; i < count; ++i) {
                Entity entity = entities.get(i);
                if (entity.place() == Entity.ADDED)
                    updateEntity(entity, seconds);
            }
        } finally {
            passing = false;
        }
        applyChanges();
    }

    private void updateEntity(Entity entity, float seconds) {
        List<EntityComponent> components = entity.componentList();
        entity.beginComponentPass();
        try {
            int count = components.size();
            for (int i = 0; i < count && entity.place() == Entity.ADDED; ++i) {
                EntityComponent component = components.get(i);
                if (!component.isAttached())
                    continue;
                try {
                    component.update(seconds);
                } catch (RuntimeException e) {
                    fail(entity, component + ".update", e);
                }
            }
        } finally {
            entity.endComponentPass();
        }
        if (entity.place() != Entity.ADDED)
            return;
        try {
            entity.update(seconds);
        } catch (RuntimeException e) {
            fail(entity, "update", e);
        }
    }

    /**
     * Draws the entities (each one: its components then {@link Entity#draw}), then applies the additions and
     * removals asked meanwhile. Main thread of the engine that draws.
     *
     * @throws IllegalStateException when called during a pass of this world (by a hook)
     */
    public void draw() {
        beginPass("draw");
        try {
            int count = entities.size();
            for (int i = 0; i < count; ++i) {
                Entity entity = entities.get(i);
                if (entity.place() == Entity.ADDED)
                    drawEntity(entity);
            }
        } finally {
            passing = false;
        }
        applyChanges();
    }

    private void drawEntity(Entity entity) {
        List<EntityComponent> components = entity.componentList();
        entity.beginComponentPass();
        try {
            int count = components.size();
            for (int i = 0; i < count && entity.place() == Entity.ADDED; ++i) {
                EntityComponent component = components.get(i);
                if (!component.isAttached())
                    continue;
                try {
                    component.draw();
                } catch (RuntimeException e) {
                    fail(entity, component + ".draw", e);
                }
            }
        } finally {
            entity.endComponentPass();
        }
        if (entity.place() != Entity.ADDED)
            return;
        try {
            entity.draw();
        } catch (RuntimeException e) {
            fail(entity, "draw", e);
        }
    }

    private void beginPass(String pass) {
        if (passing)
            throw new IllegalStateException("The world " + name + " can't " + pass + " during one of its passes");
        passing = true;
    }

    // Changes of an entity in the world

    void renamed(Entity entity, String previous) {
        byName.remove(previous, entity);
        if (!entity.name().isEmpty())
            byName.add(entity.name(), entity);
    }

    void moved(Entity entity) {
        // The spatial index follows the box of the entity
    }

    void drawOrderChanged() {
        // The draws are ordered by layer and depth
    }

    private void index(Entity entity) {
        if (!entity.name().isEmpty())
            byName.add(entity.name(), entity);
        for (int i = 0; i < trackedTypes.size(); ++i) {
            if (trackedTypes.get(i).isInstance(entity))
                trackedLists.get(i).add(entity);
        }
    }

    private void unindex(Entity entity) {
        if (!entity.name().isEmpty())
            byName.remove(entity.name(), entity);
        for (int i = 0; i < trackedTypes.size(); ++i) {
            if (trackedTypes.get(i).isInstance(entity))
                trackedLists.get(i).remove(entity);
        }
    }

    // Queries

    /** The entities of the world, in their order of addition, read-only (an addition asked is there once done). */
    public List<Entity> entities() {
        return entitiesView;
    }

    /** The number of entities in the world. */
    public int size() {
        return entities.size();
    }

    /** The first entity added of this name, {@code null} for none (an empty name finds nothing). */
    public Entity find(String name) {
        return byName.first(name);
    }

    /**
     * Puts the entities of this name in {@code out} (cleared first), in their order of addition.
     *
     * @return out
     */
    public List<Entity> findAll(String name, List<Entity> out) {
        out.clear();
        byName.all(name, out);
        return out;
    }

    /**
     * The first entity added of this type (subtypes and interfaces included), {@code null} for none. The first query
     * of a type makes its index, kept up to date at each addition and removal: nothing allocated afterwards.
     */
    public <T> T first(Class<T> type) {
        ArrayList<Entity> list = typeList(type);
        return list.isEmpty() ? null : type.cast(list.get(0));
    }

    /**
     * Puts the entities of this type (subtypes and interfaces included) in {@code out} (cleared first), in their order
     * of addition. Nothing allocated once the type is indexed and {@code out} has grown (see {@link #first}).
     *
     * @return out
     */
    public <T> List<T> all(Class<T> type, List<T> out) {
        out.clear();
        ArrayList<Entity> list = typeList(type);
        for (int i = 0; i < list.size(); ++i)
            out.add(type.cast(list.get(i)));
        return out;
    }

    /** The number of entities of this type (see {@link #first}). */
    public int count(Class<?> type) {
        return typeList(type).size();
    }

    private ArrayList<Entity> typeList(Class<?> type) {
        Objects.requireNonNull(type, "type");
        ArrayList<Entity> list = byType.get(type);
        if (list == null) {
            list = new ArrayList<>();
            for (int i = 0; i < entities.size(); ++i) {
                if (type.isInstance(entities.get(i)))
                    list.add(entities.get(i));
            }
            byType.put(type, list);
            trackedTypes.add(type);
            trackedLists.add(list);
        }
        return list;
    }

    @Override
    public String toString() {
        return "EntityWorld " + name + " (" + entities.size() + " entities)";
    }
}
