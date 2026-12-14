package io.github.mightycode.mightylib.entities;

/**
 * A light piece of behavior or of drawing carried by one {@link Entity} ({@link Entity#add}): a body, a sprite, later
 * a script. A project extends it and overrides its hooks, all called on the thread of the world, never during a
 * change of the lists they read.
 * <p>
 * Order: the components of an entity are added, awoken, updated, drawn, given the signals and removed in the order
 * they were added to it, before the hooks of the entity itself ({@link Entity#onAwake}, {@link Entity#update},
 * {@link Entity#draw}, {@link Entity#onSignal}). A component belongs to one entity for its whole life.
 */
public abstract class EntityComponent {
    private Entity entity;
    // onAdded called, onRemoved not yet: the component is in a world through its entity
    private boolean attached;
    // onAwake called since onAdded
    private boolean awoken;
    // Taken out of its entity while the entity went through its components, dropped at the end of that pass
    private boolean detached;

    /** A component that belongs to no entity yet. */
    protected EntityComponent() {}

    /** The entity of the component, from {@link Entity#add} on; {@code null} before. */
    public final Entity entity() {
        return entity;
    }

    /**
     * Called when the component starts to live in a world: when its entity is added to a world, or when it is added to
     * an entity already in one. It can create what it needs in the world (a physics body), read the entity, find
     * other entities. An exception removes the entity (ERROR).
     */
    protected void onAdded(Entity entity) {}

    /**
     * Called once the entities added with its entity are all in the world, before the {@link Entity#onAwake} of its
     * entity (its links resolved, for an entity of a map); for a component added to an entity already awake, right
     * after its {@link #onAdded}. An exception removes the entity (ERROR).
     */
    protected void onAwake() {}

    /**
     * Called for each signal delivered to its entity, before the {@link Entity#onSignal} of the entity, in the order
     * the components were added. An exception removes the entity (ERROR).
     *
     * @param signal the name of the signal (or the topic)
     * @param value  its value, maybe {@code null}
     * @param sender the entity that sent it, {@code null} for none
     */
    protected void onSignal(String signal, Object value, Entity sender) {}

    /**
     * Called once per {@link EntityWorld#update} while its entity is active, before the {@link Entity#update} of its
     * entity. Nothing to call.
     *
     * @param seconds the duration of the tick
     */
    protected void update(float seconds) {}

    /** Called by {@link EntityWorld#draw} for its entity, before the {@link Entity#draw} of the entity (main thread). */
    protected void draw() {}

    /**
     * Called when the component stops living in a world: its entity removed from it, or the component taken out of an
     * entity in a world. Frees what {@link #onAdded} created.
     */
    protected void onRemoved() {}

    /** The name of the class of the component (without its package), for the messages. */
    @Override
    public String toString() {
        return Entity.TypeName(getClass());
    }

    // Package access for Entity

    final void setEntity(Entity entity) {
        this.entity = entity;
    }

    final boolean isAttached() {
        return attached;
    }

    final void setAttached(boolean attached) {
        this.attached = attached;
    }

    final boolean isAwoken() {
        return awoken;
    }

    final void setAwoken(boolean awoken) {
        this.awoken = awoken;
    }

    final boolean isDetached() {
        return detached;
    }

    final void setDetached(boolean detached) {
        this.detached = detached;
    }
}
