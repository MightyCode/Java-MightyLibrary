package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.entities.combat.Hit;
import io.github.mightycode.mightylib.entities.internal.EntitiesAccess;
import io.github.mightycode.mightylib.entities.internal.EntitySpatialHash;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.saves.SavedValues;
import io.github.mightycode.mightylib.scheduling.SavedActions;
import io.github.mightycode.mightylib.scheduling.Scheduler;
import io.github.mightycode.mightylib.scheduling.internal.SchedulingAccess;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A thing of the game that lives in an {@link EntityWorld}: a player, a lever, a door, an enemy. A project extends it
 * and overrides its hooks, or uses it as it is with {@link EntityComponent components}; the world keeps a flat list
 * of them, updated in the order they were added.
 * <p>
 * Its box is in units of the world (the units of the game, like the physics and the boxes of the map objects): x and
 * y are its top left corner, y grows downward. Its layer and depth order its drawing ({@link EntityWorld#draw}).
 * <p>
 * Hooks, all called on the thread of the world, never while a list they read changes; an exception thrown by one is
 * logged (ERROR, naming the entity) and removes the entity, the game goes on:
 * <ul>
 * <li>{@link #onAdded}: the entity enters a world (its components first);</li>
 * <li>{@link #onAwake}: every entity added with it is in the world (its components first);</li>
 * <li>{@link #update}: once per {@link EntityWorld#update} while active (the actions of its {@link #scheduler()}, then
 * its components first);</li>
 * <li>{@link #draw}: by {@link EntityWorld#draw} (its components first);</li>
 * <li>{@link #onSignal}: a signal delivered after the update of the world (its components first);</li>
 * <li>{@link #onAnimationEvent}, {@link #onAnimationEnd}: an event or the end of an animation of its
 * {@link AnimationComponent}, during the update of the component (its components first);</li>
 * <li>{@link #onHit}, {@link #onHitLanded}: a hit received or given (the combat of its world, its components
 * first);</li>
 * <li>{@link #onRemoved}: the entity leaves its world (then its components).</li>
 * </ul>
 */
public class Entity {
    // The place of the entity in a world (EntityWorld)
    static final int FREE = 0;
    static final int PENDING_ADD = 1;
    static final int ADDED = 2;
    static final int PENDING_REMOVE = 3;

    static {
        EntitiesAccess.setEntityState(Entity::existingScheduler);
    }

    private EntityId id;
    // The object of its map it was made from (spawnMap), null for an entity made by the code
    private MapObject mapObject;
    private String name;
    private float x;
    private float y;
    // The position at the start of the last update of its world: drawn from there (without body nor carrier)
    private float previousX;
    private float previousY;
    private boolean interpolated = true;
    private float width;
    private float height;
    private int layer;
    private float depth;
    private boolean alwaysActive;
    // Multiplies the time of its updates and of its bodies
    private float timeScale = 1;
    // Its own times those of the entities that carry it
    private float totalTimeScale = 1;

    private final List<EntityComponent> components;
    private final List<EntityComponent> componentsView;
    // Passes running over the components: a component taken out meanwhile is dropped at the end
    private int componentPasses;
    private boolean componentsDetached;

    // Made when it is first asked for
    private Scheduler scheduler;

    // The offset of its drawings only (ShakeComponent), units
    private float shakeX;
    private float shakeY;

    // Carrying: the carrier of this entity and its offset, the entities this one carries
    private Entity carrier;
    private float carryOffsetX;
    private float carryOffsetY;
    private List<Entity> carried;
    private List<Entity> carriedView;

    // The group of the map it was made for, and its links (object properties of its map object, an entry by object of
    // a list of objects), null for none: the property and the target of each link, and the properties once each
    private EntityGroup group;
    private List<String> linkProperties;
    private List<String> linkNames;
    private List<String> linkNamesView;
    private List<Entity> linkTargets;
    // Topics of the bus this entity subscribed to, null for none
    private List<String> topics;

    private EntityWorld world;
    private int place;
    // Handle in the spatial index of its world, -1 when not listed
    private int spatialHandle = -1;
    // In the active area of its world at its last update (or always active)
    private boolean active = true;
    // onAdded called (so onRemoved is due)
    private boolean addedHookCalled;
    // Its awake phase began in its world: a component added from now on is awoken at once
    private boolean awake;
    // Its handle for the scripts of its engine (ScriptHandles), 0 for none; the scripts that gave it, null for none
    private long scriptHandle;
    private EntityScripts scripts;
    // The zone comparing its lists of entities now (ArcadeZoneComponent), null otherwise
    private Object zoneMark;
    // Order of the addition in its world: the order of the update and of the draws of equal layer and depth
    private long order;

    /** An entity without name nor identifier. */
    public Entity() {
        this("");
    }

    /**
     * @param name name of the entity, for {@link EntityWorld#find(String)} and the command; may be empty
     */
    public Entity(String name) {
        this.name = Objects.requireNonNull(name, "name");
        components = new ArrayList<>(2);
        componentsView = Collections.unmodifiableList(components);
    }

    // Hooks

    /**
     * Called when the entity enters a world, after the {@code onAdded} of its components. The other entities added
     * at the same time may not be there yet: read them in {@link #onAwake}.
     *
     * @param world the world of the entity, also {@link #world()}
     */
    protected void onAdded(EntityWorld world) {}

    /**
     * Called once after {@link #onAdded}, when every entity added with this one (the objects of a map, one
     * {@link EntityWorld#add} otherwise) is in the world, after the {@code onAwake} of its components: the place to
     * find the others.
     */
    protected void onAwake() {}

    /**
     * Called once per {@link EntityWorld#update} while the entity is active, after its components. Entities added or
     * removed meanwhile change the world at the end of the update.
     *
     * @param seconds the duration of the tick
     */
    protected void update(float seconds) {}

    /** Called by {@link EntityWorld#draw}, after its components (main thread of the engine that draws). */
    protected void draw() {}

    /**
     * Called when the entity leaves its world, before the {@code onRemoved} of its components; it is still in the
     * world ({@link #world()}). Not called when {@link #onAdded} never was (entity removed before being added).
     */
    protected void onRemoved() {}

    // Identity

    /** The identifier of an entity made from a map object, {@code null} for an entity made by the code. */
    public final EntityId id() {
        return id;
    }

    /**
     * The map object the entity was made from ({@link EntityWorld#spawnMap}): its class, properties, tile;
     * {@code null} for an entity made by the code. The object of the map as it was loaded: a map read again later
     * does not change it.
     */
    public final MapObject mapObject() {
        return mapObject;
    }

    /** The name of the entity, maybe empty. */
    public final String name() {
        return name;
    }

    /** Renames the entity (its world finds it by its new name). */
    public final Entity setName(String name) {
        Objects.requireNonNull(name, "name");
        if (!name.equals(this.name)) {
            String previous = this.name;
            this.name = name;
            if (world != null && place != PENDING_ADD)
                world.renamed(this, previous);
        }
        return this;
    }

    /** The group of the map the entity was made for ({@link EntityWorld#spawnMap}), {@code null} for none. */
    public final EntityGroup group() {
        return group;
    }

    // Persistent state

    /**
     * The persistent state of the entity in the store of its world ({@link EntityWorld#states()}), made at the first
     * call: what survives the removal of the entity and the end of the game once saved.
     *
     * @throws IllegalStateException for an entity without identifier (made by the code) or in no world
     */
    public final SavedValues state() {
        return storeOfStates().of(id);
    }

    // The waits of its script to save, in the store of its world; as state()
    final Map<String, SavedWait> savedWaits() {
        return storeOfStates().waitsOf(id);
    }

    final boolean hasSavedWaits() {
        return id != null && world != null && world.states().hasWaits(id);
    }

    final boolean isRemovedForGood() {
        return id != null && world != null && world.states().isRemovedForGood(id);
    }

    // Asked while it leaves for good: never made again
    private SavedActions savedActions() {
        return isRemovedForGood() ? new SavedActions() : storeOfStates().actionsOf(id);
    }

    private EntityStates storeOfStates() {
        if (id == null)
            throw new IllegalStateException(this + " has no identifier (made by the code): no persistent state");
        if (world == null)
            throw new IllegalStateException(this + " is in no world: no store of states");
        return world.states();
    }

    /**
     * Removes the entity from its world for good: the store of its world says so
     * ({@link EntityStates#setRemovedForGood}), its map no longer makes it.
     *
     * @throws IllegalStateException as {@link #state()}
     */
    public final void removeForGood() {
        storeOfStates().setRemovedForGood(id, true);
        removeFromWorld();
    }

    // Links

    /**
     * The entity a property of type object of its map object points to (a lever to its door), resolved when the
     * group of the map was spawned, before {@link #onAwake}; for a list of objects, the first of its entities still
     * linked ({@link #links} gives them all). {@code null} when there is no such property, or the object pointed to
     * made no entity (no factory, removed for good, in another map), or that entity is no longer in the world of this
     * one.
     */
    public final Entity link(String property) {
        if (linkProperties == null)
            return null;
        for (int i = 0; i < linkProperties.size(); ++i) {
            if (linkProperties.get(i).equals(property)) {
                Entity target = linked(linkTargets.get(i));
                if (target != null)
                    return target;
            }
        }
        return null;
    }

    /**
     * Every entity linked by a property ({@link #link}): one for a property of type object, those of its objects in
     * their order for a list of objects; an entity no longer in the world of this one left out. Allocates nothing.
     *
     * @param out cleared, then filled
     * @return out
     */
    public final List<Entity> links(String property, List<Entity> out) {
        out.clear();
        if (linkProperties != null) {
            for (int i = 0; i < linkProperties.size(); ++i) {
                if (linkProperties.get(i).equals(property)) {
                    Entity target = linked(linkTargets.get(i));
                    if (target != null)
                        out.add(target);
                }
            }
        }
        return out;
    }

    private Entity linked(Entity target) {
        return target.world() == null || target.world() != world || target.place != ADDED ? null : target;
    }

    /**
     * The names of the properties that link an entity of its group (see {@link #link}), each once, in the order of
     * the properties; empty for an entity made by the code.
     */
    public final List<String> linkNames() {
        return linkNamesView == null ? Collections.emptyList() : linkNamesView;
    }

    // Animations

    /**
     * Called for each event of a frame entered by the animation of one of its {@link AnimationComponent}s, during the
     * update of the component (before the update of the entity), after the {@link EntityComponent#onAnimationEvent} of
     * its components, in the order of the frames: the frames crossed by a long tick included. Nothing by default;
     * {@link AnimationComponent#setSignalEvents} also sends them as signals.
     *
     * @param event     the interned name of the event
     * @param frame     the index of the frame in its clip
     * @param component the component whose animation sent it
     */
    protected void onAnimationEvent(String event, int frame, AnimationComponent component) {}

    /**
     * Called when the last turn of a clip that does not loop of one of its {@link AnimationComponent}s is over, during
     * the update of the component, after the {@link EntityComponent#onAnimationEnd} of its components. Nothing by
     * default.
     */
    protected void onAnimationEnd(AnimationComponent component) {}

    // Combat

    /**
     * Called when a {@link io.github.mightycode.mightylib.entities.combat.Hitbox} hits a
     * {@link io.github.mightycode.mightylib.entities.combat.Hurtbox} of this entity (the combat of its world, after
     * the update of the entities, before the signals), after the {@link EntityComponent#onHit} of its components; its
     * knockback is already set and its invincibility started. It may emit signals, remove entities, freeze the time
     * of the game. Nothing by default. Not the {@code onHit} of {@code IArcadeListener} (a body against an obstacle).
     *
     * @param hit the hit, reused: valid during the call only
     */
    protected void onHit(Hit hit) {}

    /**
     * Called when a {@link io.github.mightycode.mightylib.entities.combat.Hitbox} of this entity hit another
     * entity, right after the {@link #onHit} of the target, after the {@link EntityComponent#onHitLanded} of its
     * components. Nothing by default.
     *
     * @param hit the hit, reused: valid during the call only
     */
    protected void onHitLanded(Hit hit) {}

    // Signals

    /**
     * Called for each signal delivered to this entity (after the update of the world, in the order of emission): sent
     * through a link ({@link #emit}, {@link #send}), by {@link EntitySignals#send}, or published on a topic it
     * subscribed to (the topic is the name). It may emit other signals, delivered in the same tick.
     *
     * @param signal the name of the signal (or the topic)
     * @param value  its value, maybe {@code null}
     * @param sender the entity that sent it, {@code null} for none
     */
    protected void onSignal(String signal, Object value, Entity sender) {}

    /**
     * Queues a signal to every entity linked to this one ({@link #links}), in the order of the properties, each
     * entity of a list of objects in its order.
     *
     * @return the number of signals queued
     * @throws IllegalStateException when the entity is in no world
     */
    public final int emit(String signal, Object value) {
        EntitySignals signals = requireWorld().signals();
        int count = 0;
        if (linkTargets != null) {
            for (int i = 0; i < linkTargets.size(); ++i) {
                Entity target = linked(linkTargets.get(i));
                if (target != null) {
                    signals.send(target, signal, value, this);
                    ++count;
                }
            }
        }
        return count;
    }

    /**
     * Queues a signal to every entity linked by a property ({@link #links}): one, or each of a list of objects in
     * its order.
     *
     * @return false when no entity is linked by it (nothing queued)
     * @throws IllegalStateException when the entity is in no world
     */
    public final boolean send(String property, String signal, Object value) {
        EntitySignals signals = requireWorld().signals();
        boolean sent = false;
        if (linkProperties != null) {
            for (int i = 0; i < linkProperties.size(); ++i) {
                if (linkProperties.get(i).equals(property)) {
                    Entity target = linked(linkTargets.get(i));
                    if (target != null) {
                        signals.send(target, signal, value, this);
                        sent = true;
                    }
                }
            }
        }
        return sent;
    }

    private EntityWorld requireWorld() {
        if (world == null)
            throw new IllegalStateException(this + " is in no world: it can't send signals");
        return world;
    }

    // Box, in units of the world

    /** The left side, units. */
    public final float x() {
        return x;
    }

    /** The top side, units (y grows downward). */
    public final float y() {
        return y;
    }

    /** The width, units. */
    public final float width() {
        return width;
    }

    /** The height, units. */
    public final float height() {
        return height;
    }

    /** The horizontal center, units. */
    public final float centerX() {
        return x + width / 2;
    }

    /** The vertical center, units. */
    public final float centerY() {
        return y + height / 2;
    }

    /**
     * The top left corner drawn by the frame drawn now, units: by its body when it has one in its physics world
     * ({@link ArcadeBodyComponent}, {@code ArcadeBody.drawPosition}), by its carrier when carried (the carrier drawn
     * plus the offset), otherwise between its position at the start of the last update of its world and its position
     * ({@link EntityWorld#drawFraction()}). Its position outside of a frame, out of a world, when the interpolation is
     * off ({@link #setInterpolated}, {@code EngineConfig.setInterpolation}). For what draws the entity (sprites,
     * animations, a game that draws itself); no allocation; on the thread of its world. The rules read {@link #x()}.
     * @return out
     */
    public final Vector2f drawPosition(Vector2f out) {
        if (!interpolated || world == null)
            return out.set(x, y);
        if (carrier != null) {
            carrier.drawPosition(out);
            return out.add(carryOffsetX, carryOffsetY);
        }
        for (int i = 0; i < components.size(); ++i) {
            EntityComponent component = components.get(i);
            if (component instanceof ArcadeBodyComponent && component.isAttached()
                    && ((ArcadeBodyComponent) component).drawPosition(out))
                return out;
        }
        float fraction = world.drawFraction();
        return out.set(previousX + (x - previousX) * fraction, previousY + (y - previousY) * fraction);
    }

    /**
     * The top left corner the frames of this tick move toward, units: its position ({@link #x()}), or in a slow motion
     * the one of its body ({@code ArcadeBody.steadyPosition}) or of its carrier, which moves on evenly at each tick
     * where the steps of the physics come every few ticks. For what follows the entity tick after tick (a smoothed
     * camera); no allocation; on the thread of its world.
     * @return out
     */
    public final Vector2f steadyPosition(Vector2f out) {
        if (!interpolated || world == null)
            return out.set(x, y);
        if (carrier != null)
            return carrier.steadyPosition(out).add(carryOffsetX, carryOffsetY);
        for (int i = 0; i < components.size(); ++i) {
            EntityComponent component = components.get(i);
            if (component instanceof ArcadeBodyComponent && component.isAttached()
                    && ((ArcadeBodyComponent) component).steadyPosition(out))
                return out;
        }
        return out.set(x, y);
    }

    /**
     * Its center, for a camera or a sound that follows it: at the tick, as drawn by each frame and evenly in a slow
     * motion. A new object, to keep; out of its world, the entity stays where it was.
     */
    public final ITarget2D centerTarget() {
        return new CenterTarget(this);
    }

    private static final class CenterTarget implements ITarget2D {
        private final Entity entity;

        private CenterTarget(Entity entity) {
            this.entity = entity;
        }

        @Override
        public void position(Vector2f out) {
            out.set(entity.centerX(), entity.centerY());
        }

        @Override
        public void drawPosition(Vector2f out) {
            entity.drawPosition(out).add(entity.width() * 0.5f, entity.height() * 0.5f);
        }

        @Override
        public void steadyPosition(Vector2f out) {
            entity.steadyPosition(out).add(entity.width() * 0.5f, entity.height() * 0.5f);
        }
    }

    /**
     * Draws the entity at its position from now on, without coming from where it was, its body too: a room built
     * again, a respawn (adding it to a world, {@code ArcadeBody.setPosition} already do it). A carried entity follows
     * its carrier.
     */
    public final Entity resetInterpolation() {
        previousX = x;
        previousY = y;
        for (int i = 0; i < components.size(); ++i) {
            EntityComponent component = components.get(i);
            if (component instanceof ArcadeBodyComponent)
                ((ArcadeBodyComponent) component).resetInterpolation();
        }
        return this;
    }

    /**
     * False: the entity is drawn at its position, never between two updates (true by default; what it carries
     * follows it).
     */
    public final Entity setInterpolated(boolean interpolated) {
        this.interpolated = interpolated;
        return this;
    }

    public final boolean isInterpolated() {
        return interpolated;
    }

    // At the start of an update of its world: the state drawn from
    final void keepPreviousPosition() {
        previousX = x;
        previousY = y;
    }

    /**
     * Moves the top left corner to (x, y), units: drawn from where it was between two updates (its world updates it
     * at each tick, its body copies itself there); {@link #resetInterpolation()} for a teleport.
     */
    public final Entity setPosition(float x, float y) {
        this.x = x;
        this.y = y;
        moved();
        return this;
    }

    /** Moves the entity by (dx, dy), units. */
    public final Entity moveBy(float dx, float dy) {
        return setPosition(x + dx, y + dy);
    }

    /** Changes the size, units, at least 0 each. */
    public final Entity setSize(float width, float height) {
        if (!(width >= 0) || !(height >= 0))
            throw new IllegalArgumentException("The size of an entity is at least 0: " + width + " x " + height);
        this.width = width;
        this.height = height;
        moved();
        return this;
    }

    /** Changes the top left corner and the size together, units. */
    public final Entity setBox(float x, float y, float width, float height) {
        setSize(width, height);
        return setPosition(x, y);
    }

    // The spatial index of the world follows the box
    private void moved() {
        if (world != null && place != PENDING_ADD)
            world.moved(this);
    }

    // Drawing order

    /** The layer of the entity: drawn above the lower layers, 0 by default (the index of its object layer in a map). */
    public final int layer() {
        return layer;
    }

    /** Changes the layer, see {@link #layer()}. */
    public final Entity setLayer(int layer) {
        if (layer != this.layer) {
            this.layer = layer;
            if (world != null)
                world.drawOrderChanged();
        }
        return this;
    }

    /** The depth in its layer: drawn above the lower depths, 0 by default. */
    public final float depth() {
        return depth;
    }

    /** Changes the depth, see {@link #depth()}. */
    public final Entity setDepth(float depth) {
        if (Float.compare(depth, this.depth) != 0) {
            this.depth = depth;
            if (world != null)
                world.drawOrderChanged();
        }
        return this;
    }

    // Activity

    /**
     * True when the entity was updated by the last {@link EntityWorld#update} of its world: in its active area, or
     * always active, or in a world without area. True before its first update.
     */
    public final boolean isActive() {
        return active;
    }

    /**
     * True when the box of the entity overlaps the area (x, y, width, height), units: sides of positive length overlap
     * when they share more than a point; a side of length 0 (a point) overlaps when it is in the area, its left (top)
     * side included, its right (bottom) side excluded.
     */
    public final boolean overlaps(float x, float y, float width, float height) {
        return EntitySpatialHash.Overlaps(this.x, this.y, this.width, this.height, x, y, x + width, y + height);
    }

    /** True when the entity is updated even out of the active area of its world, false by default. */
    public final boolean isAlwaysActive() {
        return alwaysActive;
    }

    /** See {@link #isAlwaysActive()}. */
    public final Entity setAlwaysActive(boolean alwaysActive) {
        this.alwaysActive = alwaysActive;
        return this;
    }

    /** The speed of the time given to this entity, 1 by default ({@link #setTimeScale}), its carriers aside. */
    public final float timeScale() {
        return timeScale;
    }

    /** The speed its time passes at: its own ({@link #timeScale()}) times those of the entities that carry it. */
    public final float totalTimeScale() {
        return totalTimeScale;
    }

    /**
     * Slows down or speeds up this entity and those it carries, over the speed of its world: the time given to its
     * scheduler, its components (script, animation, route) and its {@link #update}, the times of its hurtbox, its
     * bodies ({@code ArcadeBody.setTimeScale}), its particles ({@code ParticleStream.setTimeScale}) and its sounds
     * ({@link SoundComponent}: under a node of the gain tree that follows the time of the game). At 0 it stands still:
     * nothing of it is updated, as in a pause, but it is drawn, hit, and pushed by the solids. Not saved: a script
     * writes it in {@code self.saved} for an entity that must stay slow.
     *
     * @param scale 0 or more, from the next update
     * @throws IllegalArgumentException when negative or not finite
     */
    public final Entity setTimeScale(float scale) {
        if (!(scale >= 0) || Float.isInfinite(scale))
            throw new IllegalArgumentException("The time scale of an entity is 0 or more, got " + scale);
        timeScale = scale;
        applyTimeScale();
        return this;
    }

    // Its speed, given to what does not read it at each update, then to the entities it carries
    private void applyTimeScale() {
        totalTimeScale = timeScale * (carrier == null ? 1 : carrier.totalTimeScale);
        for (int i = 0; i < components.size(); ++i) {
            EntityComponent component = components.get(i);
            if (component instanceof ArcadeBodyComponent)
                ((ArcadeBodyComponent) component).scaleTime(totalTimeScale);
            else if (component instanceof SoundComponent)
                ((SoundComponent) component).scaleTime(totalTimeScale);
        }
        if (carried == null)
            return;
        for (int i = 0; i < carried.size(); ++i)
            carried.get(i).followCarrierTime();
    }

    // Carried, or let go: a scale the game gave to its body alone is kept while its speed does not change
    private void followCarrierTime() {
        if (totalTimeScale != timeScale * (carrier == null ? 1 : carrier.totalTimeScale))
            applyTimeScale();
    }

    // Its time stands still: it still goes where a solid pushed its body
    final void followBodies() {
        for (int i = 0; i < components.size(); ++i) {
            EntityComponent component = components.get(i);
            if (component instanceof ArcadeBodyComponent)
                ((ArcadeBodyComponent) component).follow();
        }
    }

    // World

    /** The world of the entity, from its {@link EntityWorld#add} until its removal is done; {@code null} otherwise. */
    public final EntityWorld world() {
        return world;
    }

    /** True from the end of its addition to a world until a removal is asked. */
    public final boolean isInWorld() {
        return place == ADDED;
    }

    /** Asks its world to remove the entity ({@link EntityWorld#remove}); false when it is in none. */
    public final boolean removeFromWorld() {
        return world != null && world.remove(this);
    }

    // Actions

    /**
     * The scheduler of the entity: what it holds is moved by the updates of the entity, before its components, so it
     * waits while its world is paused or the entity out of the active area. Asked before the entity enters a world, an
     * action waits for its first update. Everything is cancelled when the entity is removed from its world, but the
     * actions to save ({@link Scheduler#saved}, for an entity of a map) wait in {@link EntityWorld#states()} for its
     * next visit or a game loaded; an action that throws removes the entity, as its hooks do.
     */
    public final Scheduler scheduler() {
        if (scheduler == null) {
            scheduler = new Scheduler();
            SchedulingAccess.owned().keepIn(scheduler, this::savedActions);
        }
        return scheduler;
    }

    // Null while none was asked for
    final Scheduler existingScheduler() {
        return scheduler;
    }

    final void cancelScheduled() {
        if (scheduler != null)
            SchedulingAccess.owned().leave(scheduler);
    }

    // Carrying

    /**
     * Makes another entity carry this one (an object held above the head): from now on, at the end of each update of
     * the carrier, this entity is placed at the top left corner of the carrier plus the offset, and at once. One
     * carrier at a time (the previous one lets go); the carrier keeps a list of what it carries. Removing the carrier
     * from its world lets this entity go, it is not removed with it. No rotation nor scale is composed.
     *
     * @param offsetX horizontal offset of the top left corner of this entity from the one of the carrier, units
     * @param offsetY vertical offset, units
     * @throws IllegalArgumentException when the carrier is this entity or is carried by it (directly or not), or when
     *                                  both entities are in different worlds
     */
    public final Entity attachTo(Entity carrier, float offsetX, float offsetY) {
        Objects.requireNonNull(carrier, "carrier");
        for (Entity above = carrier; above != null; above = above.carrier) {
            if (above == this)
                throw new IllegalArgumentException(this + " can't be carried by " + carrier + ", which it carries");
        }
        if (world != null && carrier.world != null && world != carrier.world)
            throw new IllegalArgumentException(this + " and " + carrier + " are in different worlds");
        detach();
        this.carrier = carrier;
        carryOffsetX = offsetX;
        carryOffsetY = offsetY;
        if (carrier.carried == null) {
            carrier.carried = new ArrayList<>(2);
            carrier.carriedView = Collections.unmodifiableList(carrier.carried);
        }
        carrier.carried.add(this);
        followCarrierTime();
        setPosition(carrier.x + offsetX, carrier.y + offsetY);
        placeCarried();
        return this;
    }

    /** Lets go of the carrier, the entity stays where it is; does nothing when not carried. */
    public final Entity detach() {
        if (carrier != null) {
            carrier.carried.remove(this);
            carrier = null;
            followCarrierTime();
        }
        return this;
    }

    /** The entity that carries this one, {@code null} for none. */
    public final Entity carrier() {
        return carrier;
    }

    /** The horizontal offset from the carrier, units (0 when not carried). */
    public final float carryOffsetX() {
        return carrier == null ? 0 : carryOffsetX;
    }

    /** The vertical offset from the carrier, units (0 when not carried). */
    public final float carryOffsetY() {
        return carrier == null ? 0 : carryOffsetY;
    }

    /** The entities carried by this one, in the order they were attached, read-only. */
    public final List<Entity> carried() {
        return carriedView == null ? Collections.emptyList() : carriedView;
    }

    // Places the entities carried by this one (and the ones they carry) after its moves
    final void placeCarried() {
        if (carried == null)
            return;
        for (int i = 0; i < carried.size(); ++i) {
            Entity held = carried.get(i);
            held.setPosition(x + held.carryOffsetX, y + held.carryOffsetY);
            held.placeCarried();
        }
    }

    // Lets go of the carrier and of the entities carried (the entity leaves its world)
    final void dropCarrying() {
        detach();
        if (carried != null) {
            for (int i = carried.size() - 1; i >= 0; --i)
                carried.get(i).detach();
        }
    }

    // Components

    /**
     * Adds a component at the end of the components of the entity; its {@code onAdded} is called at once when the
     * entity is in a world, else when the entity is added to one.
     *
     * @return the component
     * @throws IllegalStateException when the component already belongs to an entity
     */
    public final <T extends EntityComponent> T add(T component) {
        Objects.requireNonNull(component, "component");
        if (component.entity() != null)
            throw new IllegalStateException("The component " + component + " already belongs to " + component.entity());
        component.setEntity(this);
        components.add(component);
        if (place == ADDED)
            world.attach(this, component);
        return component;
    }

    /**
     * Takes a component out of the entity (its {@code onRemoved} called if it was added to the world). It can't be
     * added again, to this entity or another.
     *
     * @return false when the component is not one of this entity
     */
    public final boolean remove(EntityComponent component) {
        if (component == null || component.entity() != this || component.isDetached())
            return false;
        component.setDetached(true);
        if (component.isAttached())
            world.detach(this, component);
        if (componentPasses > 0)
            componentsDetached = true;
        else
            components.remove(component);
        return true;
    }

    /** The first component of the entity of this type (subtypes included), {@code null} for none. */
    public final <T> T component(Class<T> type) {
        for (int i = 0; i < components.size(); ++i) {
            EntityComponent component = components.get(i);
            if (!component.isDetached() && type.isInstance(component))
                return type.cast(component);
        }
        return null;
    }

    /** The components, in their order, read-only. */
    public final List<EntityComponent> components() {
        return componentsView;
    }

    /** The type, the name and the identifier of the entity, for the messages. */
    @Override
    public String toString() {
        StringBuilder text = new StringBuilder(TypeName(getClass()));
        if (!name.isEmpty())
            text.append(" \"").append(name).append('"');
        if (id != null)
            text.append(' ').append(id);
        return text.toString();
    }

    // The name of a class without its package (an anonymous class has no simple name: Outer$1)
    static String TypeName(Class<?> type) {
        String name = type.getName();
        return name.substring(name.lastIndexOf('.') + 1);
    }

    // Package access for the world

    final void setId(EntityId id, MapObject object) {
        this.id = id;
        this.mapObject = object;
    }

    final void setGroup(EntityGroup group) {
        this.group = group;
    }

    // One more link of this property: a list of objects gives several, in its order
    final void addLink(String property, Entity target) {
        if (linkProperties == null) {
            linkProperties = new ArrayList<>(2);
            linkNames = new ArrayList<>(2);
            linkNamesView = Collections.unmodifiableList(linkNames);
            linkTargets = new ArrayList<>(2);
        }
        linkProperties.add(property);
        linkTargets.add(target);
        if (!linkNames.contains(property))
            linkNames.add(property);
    }

    // The links, living or not, for the debug drawing
    final int linkCount() {
        return linkTargets == null ? 0 : linkTargets.size();
    }

    // The entity of a link still in the world of this one, null otherwise
    final Entity linkAt(int index) {
        return linked(linkTargets.get(index));
    }

    // The n-th (from 1) entity of a property still linked (links), null past them: a list read by a script
    final Entity linkOf(String property, int n) {
        if (linkProperties == null || n < 1)
            return null;
        int seen = 0;
        for (int i = 0; i < linkProperties.size(); ++i) {
            if (linkProperties.get(i).equals(property)) {
                Entity target = linked(linkTargets.get(i));
                if (target != null && ++seen == n)
                    return target;
            }
        }
        return null;
    }

    final void addTopic(String topic) {
        if (topics == null)
            topics = new ArrayList<>(2);
        topics.add(topic);
    }

    final void removeTopic(String topic) {
        if (topics != null)
            topics.remove(topic);
    }

    final int topicCount() {
        return topics == null ? 0 : topics.size();
    }

    final String topic(int index) {
        return topics.get(index);
    }

    final void clearTopics() {
        if (topics != null)
            topics.clear();
    }

    final List<EntityComponent> componentList() {
        return components;
    }

    final void beginComponentPass() {
        ++componentPasses;
    }

    final void endComponentPass() {
        if (--componentPasses == 0 && componentsDetached) {
            componentsDetached = false;
            for (int i = components.size() - 1; i >= 0; --i) {
                if (components.get(i).isDetached())
                    components.remove(i);
            }
        }
    }

    final float shakeX() { return shakeX; }
    final float shakeY() { return shakeY; }

    final void setShake(float x, float y) {
        shakeX = x;
        shakeY = y;
    }

    final void setWorld(EntityWorld world) {
        this.world = world;
    }

    final Object zoneMark() {
        return zoneMark;
    }

    final void setZoneMark(Object zoneMark) {
        this.zoneMark = zoneMark;
    }

    final int place() {
        return place;
    }

    final void setPlace(int place) {
        this.place = place;
    }

    final boolean isAddedHookCalled() {
        return addedHookCalled;
    }

    final void setAddedHookCalled(boolean called) {
        addedHookCalled = called;
    }

    final long scriptHandle() {
        return scriptHandle;
    }

    final void setScriptHandle(long handle) {
        scriptHandle = handle;
    }

    final EntityScripts scripts() {
        return scripts;
    }

    final void setScripts(EntityScripts scripts) {
        this.scripts = scripts;
    }

    final boolean isAwake() {
        return awake;
    }

    final void setAwake(boolean awake) {
        this.awake = awake;
    }

    final int spatialHandle() {
        return spatialHandle;
    }

    final void setSpatialHandle(int handle) {
        spatialHandle = handle;
    }

    final void setActive(boolean active) {
        this.active = active;
    }

    final long order() {
        return order;
    }

    final void setOrder(long order) {
        this.order = order;
    }
}
