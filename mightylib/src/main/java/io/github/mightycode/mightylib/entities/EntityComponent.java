package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.entities.combat.Hit;

import java.util.regex.Pattern;

/**
 * A light piece of behavior or of drawing carried by one {@link Entity} ({@link Entity#add}): a body, a sprite, later
 * a script. A project extends it and overrides its hooks, all called on the thread of the world, never during a
 * change of the lists they read.
 * <p>
 * Order: the components of an entity are added, awoken, updated, drawn, given the signals and the animation events
 * and removed in the order they were added to it, before the hooks of the entity itself ({@link Entity#onAwake},
 * {@link Entity#update}, {@link Entity#draw}, {@link Entity#onSignal}, {@link Entity#onAnimationEvent}). A component
 * belongs to one entity for its whole life.
 */
public abstract class EntityComponent {
    private static final Pattern SCRIPT_NAME = Pattern.compile("[a-z][a-zA-Z0-9_]*");

    private Entity entity;
    // onAdded called, onRemoved not yet: the component is in a world through its entity
    private boolean attached;
    // onAwake called since onAdded
    private boolean awoken;
    // Taken out of its entity while the entity went through its components, dropped at the end of that pass
    private boolean detached;
    // The name of its sub-object for the scripts, null for the one of its class
    private String scriptName;
    // Its handle for the scripts of its engine (ScriptHandles), 0 for none
    private long scriptHandle;
    // Not seen by the scripts behind another component of its name: said once
    private boolean hiddenReported;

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
     * Called for each event of a frame entered by an {@link AnimationComponent} of its entity, before the
     * {@link Entity#onAnimationEvent} of the entity, in the order the components were added (the component that
     * plays included). An exception removes the entity (ERROR).
     *
     * @param event     the interned name of the event
     * @param frame     the index of the frame in its clip
     * @param component the component whose animation sent it
     */
    protected void onAnimationEvent(String event, int frame, AnimationComponent component) {}

    /**
     * Called when a clip that does not loop of an {@link AnimationComponent} of its entity is over, before the
     * {@link Entity#onAnimationEnd} of the entity, in the order the components were added. An exception removes the
     * entity (ERROR).
     */
    protected void onAnimationEnd(AnimationComponent component) {}

    /**
     * Called when a hitbox hits a hurtbox of its entity, before the {@link Entity#onHit} of the entity, in the order
     * the components were added. An exception removes the entity (ERROR).
     *
     * @param hit the hit, reused: valid during the call only
     */
    protected void onHit(Hit hit) {}

    /**
     * Called when a hitbox of its entity hit another entity, before the {@link Entity#onHitLanded} of the entity, in
     * the order the components were added. An exception removes the entity (ERROR).
     *
     * @param hit the hit, reused: valid during the call only
     */
    protected void onHitLanded(Hit hit) {}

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

    /**
     * Called in place of {@link #onAdded} on a component made for a script ({@link IDeclarationReader}) whose
     * declaration is refused for another of its components: it never enters its entity. Frees what its constructor
     * created (a renderer it owns).
     */
    protected void onDiscarded() {}

    /**
     * The name the scripts see the component by ({@code self.shadow}) instead of the one declared for its class
     * ({@code registry.scripting().component(...)}): for a second component of the same class on an entity, which
     * the scripts would not see otherwise. A component of a class no plugin declared is never seen.
     *
     * @param name a lower case letter, then letters, digits and '_'
     * @return this component
     * @throws IllegalStateException    once the component belongs to an entity
     * @throws IllegalArgumentException for a name that is refused
     */
    public final EntityComponent setScriptName(String name) {
        if (entity != null)
            throw new IllegalStateException("The script name of " + this + " is given before it is added to an "
                    + "entity");
        if (name != null && !SCRIPT_NAME.matcher(name).matches())
            throw new IllegalArgumentException("The script name ->" + name + "<- of " + this + " is refused: a "
                    + "lower case letter, then letters, digits and '_'");
        scriptName = name;
        return this;
    }

    /** The name given by {@link #setScriptName}, {@code null} for the one declared for its class. */
    public final String scriptName() {
        return scriptName;
    }

    /** The name of the class of the component (without its package), for the messages. */
    @Override
    public String toString() {
        return Entity.TypeName(getClass());
    }

    // Package access for Entity

    final long scriptHandle() {
        return scriptHandle;
    }

    final void setScriptHandle(long handle) {
        scriptHandle = handle;
    }

    final boolean hiddenReported() {
        return hiddenReported;
    }

    final void setHiddenReported() {
        hiddenReported = true;
    }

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
