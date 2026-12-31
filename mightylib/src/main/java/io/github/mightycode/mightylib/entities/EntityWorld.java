package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.entities.combat.EntityCombat;
import io.github.mightycode.mightylib.entities.combat.Hit;
import io.github.mightycode.mightylib.entities.combat.internal.CombatAccess;
import io.github.mightycode.mightylib.entities.internal.EntitiesAccess;
import io.github.mightycode.mightylib.entities.internal.EntitySpatialHash;
import io.github.mightycode.mightylib.entities.internal.EntityWorlds;
import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.graphics.game.SlicedTileMapRenderer;
import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.DrawFraction;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.route.Route;
import io.github.mightycode.mightylib.registry.Registrations;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.resources.map.EPropertyType;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.MapPropertyList;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileMapSlice;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scheduling.Scheduler;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The entities of a game: a flat list of {@link Entity}, updated in the order they were added
 * ({@link #update(float)}, once per tick in the update of the scene), drawn by layer then depth ({@link #draw()}),
 * found by name, identifier, type or area.
 * <p>
 * An active area ({@link #setActiveArea}, {@link #followCamera}) limits the update to the entities that overlap it
 * (and the ones {@link Entity#setAlwaysActive always active}): far from the camera, nothing runs. Without an area,
 * every entity is active. The drawing is not limited by it (the renderers cull what is out of the view).
 * <p>
 * Changes are never made during a pass: an entity added or removed during {@link #update} or {@link #draw} (by a hook)
 * joins or leaves the world at the end of that pass, an entity added during an update is updated from the next one;
 * an entity whose removal is asked is no longer updated nor drawn. Outside a pass, {@link #add} and {@link #remove}
 * take effect at once.
 * <p>
 * Plain Java: no OpenGL nor engine for its logic, deterministic, nothing allocated per update once its lists have
 * grown. Not thread-safe: created, changed and updated on one thread.
 * <p>
 * Created on the main thread of an engine, the world is listed by the command {@code entities} of that engine, which
 * shows its entities, their links and states, sends signals and draws them: weakly (nothing to free), until
 * {@link #unregister} (in the {@code unload} of its scene) or its last reference. A world created on another thread
 * is not listed.
 */
public final class EntityWorld {
    /** Name of a world created without a name. */
    public static final String DEFAULT_NAME = "entities";
    private static final Color4f ACTIVE_COLOR = new Color4f(0.3f, 1f, 0.45f, 1f);
    private static final Color4f INACTIVE_COLOR = new Color4f(0.55f, 0.55f, 0.55f, 1f);
    private static final Color4f LINK_COLOR = new Color4f(1f, 0.8f, 0.2f, 1f);
    private static final Color4f CARRY_COLOR = new Color4f(0.4f, 0.7f, 1f, 1f);
    private static final Color4f ROUTE_COLOR = new Color4f(1f, 0.6f, 0.2f, 0.8f);
    private static final Color4f AREA_COLOR = new Color4f(1f, 0.35f, 0.9f, 1f);
    // Side of a cell of the spatial index, in pixels of the project (divided by its pixels per unit)
    private static final float DEFAULT_CELL_PIXELS = 64;

    private final String name;
    // The worlds of the command entities listing this one, null when not listed
    private EntityWorlds registry;
    private boolean debugDrawEnabled;
    // A drawn position, for the debug drawing
    private final Vector2f debugPosition = new Vector2f();
    private boolean animationDebugDrawEnabled;

    private final ArrayList<Entity> entities;
    private final List<Entity> entitiesView;
    private final ArrayList<Entity> pendingAdds;
    // Entities a script made while the changes were applied (in an init, an onRemoved): they enter at the next update,
    // so that a script creating itself in its init grows by one entity per update instead of never ending
    private final ArrayList<Entity> nextUpdateAdds = new ArrayList<>();
    // In applyChanges, and in a clear until its removals are applied (nothing a script creates then enters)
    private boolean applying;
    private boolean clearing;
    private final ArrayList<Entity> batch;
    // Made by spawnMap, until removeGroup or clear
    private final List<EntityGroup> groups = new ArrayList<>();
    private final List<EntityGroup> groupsView = Collections.unmodifiableList(groups);
    private boolean pendingRemovals;
    // A pass (update, draw, hooks of a change) runs: changes wait for its end
    private boolean passing;
    private long nextOrder;

    private final OrderedIndex<String> byName;
    private final OrderedIndex<EntityId> byId;
    private EntityFactories factories;
    private final EntitySignals signals;
    // Made by combat(), null until then: no work for a world without boxes
    private EntityCombat combat;
    private EntityStates states;
    private ArcadeWorld2D physics;
    // The 2D lighting of the scene, and the lights carried by the entities of the world (Light2DComponent)
    private Lighting2D lighting2D;
    private final List<Light2DComponent> lightComponents = new ArrayList<>();
    private final List<Occluder2DComponent> occluderComponents = new ArrayList<>();
    private final List<AmbientLightZone2DComponent> ambientZoneComponents = new ArrayList<>();
    // The cutout zones of the scene, and the zones carried by the entities of the world (Cutout2DComponent)
    private CutoutSet2D cutouts;
    private final List<Cutout2DComponent> cutoutComponents = new ArrayList<>();
    // The zones of the physics carried by the entities of the world (ArcadeZoneComponent)
    private final List<ArcadeZoneComponent> zoneComponents = new ArrayList<>();
    // The types asked to the type queries, each with its entities in their order (subtypes included)
    private final Map<Class<?>, ArrayList<Entity>> byType;
    private final ArrayList<Class<?>> trackedTypes;
    private final ArrayList<ArrayList<Entity>> trackedLists;
    // The entities in their drawing order: layer, depth, order of addition (sorted before a draw when changed)
    private final ArrayList<Entity> drawOrder;
    private final List<Entity> drawOrderView;
    private boolean drawOrderDirty;
    private final EntitySpatialHash<Entity> spatial;
    // Entities read by an area query before the filter
    private final ArrayList<Entity> scratch;

    // Active area (units), fixed or the view of a camera plus a margin
    private boolean hasActiveArea;
    private float activeX;
    private float activeY;
    private float activeWidth;
    private float activeHeight;
    private Camera2D followedCamera;
    private float cameraMargin;

    // Read by update(): the time of the game of the engine of its creation by default, null without engine
    private IClock clock;
    // Made at the first sound of an entity
    private IClock soundClock;
    // The time of the engine of its creation (frame drawn, interpolation), null without engine
    private final GameTime time;
    // The time of the clock at the last update(): a second call in the same tick does nothing
    private double updatedAt = Double.NaN;
    // The time of the clock at the last update(seconds) (NaN before, or without clock) and its seconds: the frames are
    // drawn from that update, by hand or not
    private final DrawFraction drawFraction = new DrawFraction();
    // Its particles, made at the first call of particles(), and the components that carry a stream of them
    private Particles2D particles;
    private final List<ParticleComponent> particleComponents = new ArrayList<>();

    /** A world named {@link #DEFAULT_NAME}. */
    public EntityWorld() {
        this(DEFAULT_NAME);
    }

    /**
     * @param name name of the world for the command {@code entities}, followed by #2, #3... if a world alive of the
     *             engine of the thread already has it
     */
    public EntityWorld(String name) {
        Objects.requireNonNull(name, "name");
        entities = new ArrayList<>();
        entitiesView = Collections.unmodifiableList(entities);
        pendingAdds = new ArrayList<>();
        batch = new ArrayList<>();
        byName = new OrderedIndex<>();
        byId = new OrderedIndex<>();
        signals = new EntitySignals(this);
        states = new EntityStates();
        byType = new HashMap<>();
        trackedTypes = new ArrayList<>();
        trackedLists = new ArrayList<>();
        Engine engine = Engine.currentOrNull();
        // Listed only on the main thread of its engine, where the command entities reads it
        if (engine != null && engine.mainThread().isCurrent()) {
            registry = EntityWorlds.of(engine);
            this.name = registry.register(this, name);
        } else {
            this.name = name;
        }
        clock = engine != null ? engine.time().game() : null;
        time = engine != null ? engine.time() : null;
        Registrations registrations = engine != null ? engine.registrations() : null;
        // The factories of the plugins (EngineRegistry.entities), none without engine
        factories = registrations != null ? registrations.entityFactories() : EntityFactories.NONE;
        // 64 pixels of the project (EngineConfig.setPixelsPerUnit), 64 units without engine
        spatial = new EntitySpatialHash<>(DEFAULT_CELL_PIXELS / (engine != null ? engine.config().getPixelsPerUnit() : 1));
        scratch = new ArrayList<>();
        drawOrder = new ArrayList<>();
        drawOrderView = Collections.unmodifiableList(drawOrder);
    }

    /** The name of the world. */
    public String name() {
        return name;
    }

    /**
     * Takes the world out of the list of the command {@code entities} of its engine, its name free again for a new
     * world: call it when the scene that updates it ends ({@code unload}), else it stays listed until it is garbage
     * collected. The world still works. Does nothing for a world not listed.
     */
    public void unregister() {
        if (registry != null) {
            registry.unregister(this);
            registry = null;
        }
        if (particles != null)
            particles.unload();
    }

    // Particles

    /**
     * The particles of this world, made at the first call: simulated at the end of each {@link #update(float)} by
     * the seconds of the update (so in a world updated by hand too), against the grid of its physics
     * ({@link #setPhysics}) for the emitters that collide, and drawn with its entities by layer then depth, the
     * particles after the entities of the same layer and depth, between their two last states as the entities.
     * Emptied by {@link #clear()}, and by {@link #unregister()} which also gives back what they took to be drawn.
     */
    public Particles2D particles() {
        if (particles == null) {
            particles = new Particles2D(name);
            if (clock != null)
                particles.setClock(clock);
            if (physics != null)
                particles.setGrid(physics.grid(), physics.pixelsPerUnit());
        }
        return particles;
    }

    void addParticles(ParticleComponent component) {
        particleComponents.add(component);
    }

    void removeParticles(ParticleComponent component) {
        particleComponents.remove(component);
    }

    // Debug drawing

    /** Whether {@link #debugDraw} draws (off by default; also switched by the command {@code entities draw}). */
    public boolean isDebugDrawEnabled() {
        return debugDrawEnabled;
    }

    /** See {@link #isDebugDrawEnabled()}. */
    public EntityWorld setDebugDrawEnabled(boolean enabled) {
        debugDrawEnabled = enabled;
        return this;
    }

    /**
     * Whether {@link #debugDraw} draws the points and boxes of the frames of the {@link AnimationComponent}s (off by
     * default; also switched by the command {@code anim draw}).
     */
    public boolean isAnimationDebugDrawEnabled() {
        return animationDebugDrawEnabled;
    }

    /** See {@link #isAnimationDebugDrawEnabled()}. */
    public EntityWorld setAnimationDebugDrawEnabled(boolean enabled) {
        animationDebugDrawEnabled = enabled;
        return this;
    }

    /**
     * Draws the boxes of the entities (green when active, grey when not), an arrow along each link, a line from each
     * carrier to what it carries, the active area and the boxes of its combat ({@link EntityCombat#debugDraw}), in
     * units of the game, when {@link #isDebugDrawEnabled}, and the points and boxes of the frames of the animations
     * when {@link #isAnimationDebugDrawEnabled}; the entities at their drawn position ({@link Entity#drawPosition}):
     * called in the display of the scene, the boxes stay on the sprites; called in the update, at the state of the
     * tick. The drawings last one frame. The camera of the view shows units of the game.
     */
    public void debugDraw(DebugDraw2D draw) {
        if (draw == null || !draw.isEnabled())
            return;
        if (animationDebugDrawEnabled)
            debugDrawAnimations(draw);
        if (!debugDrawEnabled)
            return;
        if (hasActiveArea)
            draw.rect(activeX, activeY, activeWidth, activeHeight, AREA_COLOR);
        for (int i = 0; i < entities.size(); ++i) {
            Entity entity = entities.get(i);
            if (entity.place() != Entity.ADDED)
                continue;
            entity.drawPosition(debugPosition);
            float x = debugPosition.x;
            float y = debugPosition.y;
            if (entity.width() > 0 || entity.height() > 0)
                draw.rect(x, y, entity.width(), entity.height(), entity.isActive() ? ACTIVE_COLOR : INACTIVE_COLOR);
            else
                draw.cross(x, y, cellSize() / 16, entity.isActive() ? ACTIVE_COLOR : INACTIVE_COLOR);
            float centerX = x + entity.width() / 2;
            float centerY = y + entity.height() / 2;
            for (int link = 0; link < entity.linkCount(); ++link) {
                Entity target = entity.linkAt(link);
                if (target != null) {
                    target.drawPosition(debugPosition);
                    draw.arrow(centerX, centerY, debugPosition.x + target.width() / 2,
                            debugPosition.y + target.height() / 2, LINK_COLOR);
                }
            }
            Entity carrier = entity.carrier();
            if (carrier != null) {
                carrier.drawPosition(debugPosition);
                draw.line(debugPosition.x + carrier.width() / 2, debugPosition.y + carrier.height() / 2, centerX,
                        centerY, CARRY_COLOR);
            }
            debugDrawRoutes(entity, draw);
        }
        if (combat != null)
            combat.debugDraw(draw);
    }

    // The polyline of each route of the entity, the path of its anchor
    private static void debugDrawRoutes(Entity entity, DebugDraw2D draw) {
        List<EntityComponent> components = entity.components();
        for (int c = 0; c < components.size(); ++c) {
            if (!(components.get(c) instanceof RouteComponent))
                continue;
            Route route = ((RouteComponent) components.get(c)).route();
            for (int i = 1; i < route.vertexCount(); ++i)
                draw.line(route.vertexX(i - 1), route.vertexY(i - 1), route.vertexX(i), route.vertexY(i), ROUTE_COLOR);
        }
    }

    private void debugDrawAnimations(DebugDraw2D draw) {
        for (int i = 0; i < entities.size(); ++i) {
            Entity entity = entities.get(i);
            if (entity.place() != Entity.ADDED)
                continue;
            List<EntityComponent> components = entity.components();
            for (int c = 0; c < components.size(); ++c) {
                if (components.get(c) instanceof AnimationComponent)
                    ((AnimationComponent) components.get(c)).debugDraw(draw);
            }
        }
    }

    // Changes

    /**
     * Adds an entity: at once outside a pass (its {@code onAdded} then {@code onAwake} called before the return), at
     * the end of the pass during one.
     *
     * @throws IllegalStateException when the entity is in a world, this one included
     */
    public void add(Entity entity) {
        enqueue(entity, pendingAdds);
        if (!passing)
            applyChanges();
    }

    /**
     * Adds an entity at the end of the pass, or of the next update outside of one or while the changes are applied
     * (made in an init or an onRemoved): never at once (an entity a script creates, its table given before it enters).
     *
     * @throws IllegalStateException when the entity is in a world, this one included
     */
    void addAtEndOfPass(Entity entity) {
        enqueue(entity, applying ? nextUpdateAdds : pendingAdds);
    }

    // The entity waits in this queue to enter the world
    private void enqueue(Entity entity, List<Entity> queue) {
        Objects.requireNonNull(entity, "entity");
        if (entity.world() != null)
            throw new IllegalStateException(entity + " is already in the world " + entity.world().name());
        entity.setWorld(this);
        entity.setPlace(Entity.PENDING_ADD);
        entity.setOrder(nextOrder++);
        queue.add(entity);
    }

    /**
     * False while the world is cleared or the group of the caller removed: what a script creates then (in an
     * {@code onRemoved}) would stay in the world after its room.
     */
    boolean takesCreatedBy(Entity caller) {
        EntityGroup group = caller.group();
        return !clearing && (group == null || !group.isRemoved());
    }

    /**
     * Plays a clip of a set of animations once, the origin of its frames at (x, y), units: an entity without script,
     * added as {@link #add} does, that leaves the world and frees its drawing at the end of the clip, out of the active
     * area too ({@link Entity#setAlwaysActive always active}). Main thread.
     *
     * @return the entity of the effect; null and nothing made while the world is cleared
     * @throws IllegalArgumentException for a set not loaded, a clip unknown or one that loops, a position not finite
     * @throws IllegalStateException    in an engine with windows, out of a view that has a 2D camera
     */
    public Entity effect(AnimationSetData set, String clip, float x, float y) {
        return effect(set, clip, x, y, EffectOptions.NONE);
    }

    /**
     * Plays a clip of a set of animations once with these options (size, mirrors, layer, speed, movement, creator),
     * the origin of its frames at (x, y), units: an entity without script, added as {@link #add} does, that leaves the
     * world and frees its drawing at the end of the clip, out of the active area too
     * ({@link Entity#setAlwaysActive always active}). Main thread.
     *
     * @return the entity of the effect; null and nothing made while the world is cleared or the group of its creator
     *         removed
     * @throws IllegalArgumentException for a set not loaded, a clip unknown or one that loops, a position not finite,
     *                                  a creator or a followed entity out of this world, or an effect that both
     *                                  moves and follows an entity
     * @throws IllegalStateException    in an engine with windows, out of a view that has a 2D camera
     */
    public Entity effect(AnimationSetData set, String clip, float x, float y, EffectOptions options) {
        return effect(scriptSource != null ? scriptSource.resources() : null, set, clip, x, y, options);
    }

    // The same, its animator reading these resources (null: those of the engine of the current view)
    Entity effect(Resources resources, AnimationSetData set, String clip, float x, float y, EffectOptions options) {
        Objects.requireNonNull(set, "set");
        Objects.requireNonNull(clip, "clip");
        Objects.requireNonNull(options, "options");
        Entity creator = options.creator();
        Entity carrier = options.carrier();
        boolean moves = options.velocityX() != 0 || options.velocityY() != 0 || options.frame() != null;
        if (creator != null && creator.world() != this)
            throw new IllegalArgumentException("the creator " + creator + " is not in the world " + name);
        if (carrier != null && carrier.world() != this)
            throw new IllegalArgumentException("the followed entity " + carrier + " is not in the world " + name);
        if (carrier != null && moves)
            throw new IllegalArgumentException("an effect moves or follows an entity, not both");
        if (set.hasFailed())
            throw new IllegalArgumentException("the set of animations '" + set.getDataName() + "' failed to load");
        if (!set.isLoaded())
            throw new IllegalArgumentException("the set of animations '" + set.getDataName() + "' is not loaded");
        if (!Float.isFinite(x) || !Float.isFinite(y))
            throw new IllegalArgumentException("a finite position expected, got " + x + ", " + y);
        AnimationClip played = set.clip(clip);
        if (played == null)
            throw new IllegalArgumentException("no clip '" + clip + "' in the set " + set.getDataName());
        if (played.isLooping())
            throw new IllegalArgumentException("the clip '" + clip + "' of " + set.getDataName() + " loops: an effect "
                    + "plays a clip that ends");
        if (clearing || (creator != null && !takesCreatedBy(creator)))
            return null;

        // Everything is checked before the component is made: its renderer would be left to nobody
        Animator animator = new Animator(resources, set);
        AnimationComponent component = AnimationComponent.of(animator);
        animator.play(clip);
        animator.setCurrentAnimationSpeed(options.speed());
        component.setRemoveEntityWhenFinished(true).setFlipX(options.flipX()).setFlipY(options.flipY());
        Animation2DRenderer renderer = component.renderer();
        if (renderer != null && (options.scaleX() != 1f || options.scaleY() != 1f))
            renderer.setScale(new Vector2f(options.scaleX(), options.scaleY()));

        Entity entity = new Entity();
        // A point out of the active area would never reach the end of its clip, its renderer kept
        entity.setAlwaysActive(true);
        entity.setPosition(x, y);
        entity.setLayer(options.layerOr(creator != null ? creator.layer() : 0));
        entity.setDepth(options.depthOr(creator != null ? creator.depth() : 0f));
        entity.add(component);
        if (moves)
            entity.add(new EffectDrift(options.velocityX(), options.velocityY(), options.frame()));
        if (creator != null)
            ScriptSpawns.JoinGroup(entity, creator);
        if (carrier != null)
            entity.attachTo(carrier, x - carrier.x(), y - carrier.y());
        add(entity);
        return entity;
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
                if (!pendingAdds.remove(entity))
                    nextUpdateAdds.remove(entity);
                signals.left(entity);
                // A table a script made for it before it entered dies (EntityScripts.release)
                if (entity.scripts() != null)
                    entity.scripts().release(entity);
                leaveGroup(entity);
                entity.cancelScheduled();
                entity.setWorld(null);
                entity.setPlace(Entity.FREE);
                return true;
            case Entity.ADDED:
                entity.setPlace(Entity.PENDING_REMOVE);
                entity.cancelScheduled();
                pendingRemovals = true;
                if (!passing)
                    applyChanges();
                return true;
            default:
                return false;
        }
    }

    /** Removes every entity (see {@link #remove}), every group, every particle and every stream of {@link #particles()}. */
    public void clear() {
        clearing = true;
        for (EntityGroup group : groups)
            group.setRemoved();
        groups.clear();
        for (int i = nextUpdateAdds.size() - 1; i >= 0; --i)
            remove(nextUpdateAdds.get(i));
        for (int i = pendingAdds.size() - 1; i >= 0; --i)
            remove(pendingAdds.get(i));
        boolean wasPassing = passing;
        passing = true;
        for (int i = 0; i < entities.size(); ++i)
            remove(entities.get(i));
        passing = wasPassing;
        if (!passing)
            applyChanges();
        if (particles != null)
            particles.clear();
    }

    // The additions and removals asked, in their order, until none is left (hooks may ask more)
    private void applyChanges() {
        applying = true;
        try {
            while (pendingRemovals || !pendingAdds.isEmpty()) {
                if (pendingRemovals)
                    applyRemovals();
                if (!pendingAdds.isEmpty())
                    applyAdditions();
            }
        } finally {
            applying = false;
            clearing = false;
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
        // One pass over each list, not one search per entity removed
        dropRemoved(drawOrder);
        for (int i = 0; i < trackedLists.size(); ++i)
            dropRemoved(trackedLists.get(i));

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
        // What its hooks asked while it left
        entity.cancelScheduled();
        entity.dropCarrying();
        signals.left(entity);
        entity.setAwake(false);
        // Its table in the scripts is no longer its (a script that kept it reads "entity removed")
        if (entity.scripts() != null)
            entity.scripts().release(entity);
        leaveGroup(entity);
        entity.setPlace(Entity.FREE);
        entity.setWorld(null);
    }

    // An entity without map id never comes back with its group (a script made it): it leaves it, so that a group
    // whose scripts make entities all the time does not keep them
    private static void leaveGroup(Entity entity) {
        EntityGroup group = entity.group();
        if (group != null && entity.id() == null) {
            group.removeEntity(entity);
            entity.setGroup(null);
        }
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
                awake(entity);
            }
            // Drawn where its hooks placed it, without coming from elsewhere
            for (int i = 0; i < batch.size(); ++i)
                batch.get(i).resetInterpolation();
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

    // The awake phase of an entity: its components not awoken yet (added meanwhile included), then the entity
    private void awake(Entity entity) {
        entity.setAwake(true);
        List<EntityComponent> components = entity.componentList();
        entity.beginComponentPass();
        try {
            for (int i = 0; i < components.size() && entity.place() == Entity.ADDED; ++i) {
                EntityComponent component = components.get(i);
                if (component.isAttached() && !component.isAwoken())
                    awake(entity, component);
            }
        } finally {
            entity.endComponentPass();
        }
        if (entity.place() != Entity.ADDED)
            return;
        try {
            entity.onAwake();
        } catch (RuntimeException e) {
            fail(entity, "onAwake", e);
        }
    }

    private void awake(Entity entity, EntityComponent component) {
        component.setAwoken(true);
        try {
            component.onAwake();
        } catch (RuntimeException e) {
            fail(entity, component + ".onAwake", e);
        }
    }

    // A component starts to live in the world (Entity.add on an entity in it, or its entity entering it); awoken at
    // once when its entity already is
    void attach(Entity entity, EntityComponent component) {
        component.setAttached(true);
        // A name of its own: the scripts that already met the entity read it as a sub-object
        if (component.scriptName() != null && entity.scripts() != null)
            entity.scripts().knowComponentName(component.scriptName());
        try {
            component.onAdded(entity);
        } catch (RuntimeException e) {
            fail(entity, component + ".onAdded", e);
            return;
        }
        if (entity.isAwake() && entity.place() == Entity.ADDED && component.isAttached() && !component.isAwoken())
            awake(entity, component);
    }

    // A component taken out of an entity in the world
    void detach(Entity entity, EntityComponent component) {
        detachComponent(entity, component);
    }

    private static void detachComponent(Entity entity, EntityComponent component) {
        // Its sub-object of the scripts is dead
        if (component.scriptHandle() != 0 && entity.scripts() != null)
            entity.scripts().releaseComponent(component);
        component.setAttached(false);
        component.setAwoken(false);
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

    // Persistent state

    /** The persistent state of the game played in this world: a new empty store by default. */
    public EntityStates states() {
        return states;
    }

    /** Uses this persistent state from now on (the store of the game loaded, one store per game played). */
    public EntityWorld setStates(EntityStates states) {
        this.states = Objects.requireNonNull(states, "states");
        return this;
    }

    /**
     * The physics world of the bodies the entities declare themselves (the scripts' {@code components}) and of their
     * zones ({@link ArcadeZoneComponent}), set by the scene; {@code null} until then: a body declared without one is
     * an error of its script.
     */
    public ArcadeWorld2D physics() {
        return physics;
    }

    /**
     * Gives the physics world of the scene to the bodies declared from now on, and its grid to the
     * {@link #particles()}; {@code null}: none.
     */
    public EntityWorld setPhysics(ArcadeWorld2D physics) {
        this.physics = physics;
        if (particles != null) {
            if (physics != null)
                particles.setGrid(physics.grid(), physics.pixelsPerUnit());
            else
                particles.setGrid(null, particles.pixelsPerUnit());
        }
        return this;
    }

    /** The 2D lighting of the scene, {@code null} until set. */
    public Lighting2D lighting2D() {
        return lighting2D;
    }

    /**
     * Gives the 2D lighting of the scene to the lights, the occluders and the zones of ambient light of the entities
     * ({@link Light2DComponent}, {@link Occluder2DComponent}, {@link AmbientLightZone2DComponent}): those already in
     * the world move to it, those added later join it; {@code null}: none (they wait, nothing is drawn). The world
     * does not know its view: the scene gives it.
     */
    public EntityWorld setLighting2D(Lighting2D lighting) {
        if (lighting == lighting2D)
            return this;

        for (Light2DComponent component : lightComponents) {
            if (lighting2D != null)
                lighting2D.remove(component.light());
            if (lighting != null)
                lighting.add(component.light());
        }
        for (Occluder2DComponent component : occluderComponents) {
            if (lighting2D != null)
                component.leave(lighting2D);
            if (lighting != null)
                component.join(lighting);
        }
        for (AmbientLightZone2DComponent component : ambientZoneComponents) {
            if (lighting2D != null)
                lighting2D.removeAmbientZone(component.zone());
            if (lighting != null)
                lighting.addAmbientZone(component.zone());
        }
        lighting2D = lighting;
        return this;
    }

    /** The cutout set of the scene, {@code null} until set. */
    public CutoutSet2D cutouts() {
        return cutouts;
    }

    /**
     * Gives the cutout set of the scene to the zones of the entities ({@link Cutout2DComponent}): those already in
     * the world move to it, those added later join it; {@code null}: none (they wait, nothing is cut).
     */
    public EntityWorld setCutouts(CutoutSet2D set) {
        if (set == cutouts)
            return this;
        cutouts = set;
        for (Cutout2DComponent component : cutoutComponents)
            component.joinSet(set);
        return this;
    }

    // A zone carried by an entity joins the world (Cutout2DComponent.onAdded), and its set
    void addCutout(Cutout2DComponent component) {
        cutoutComponents.add(component);
        component.joinSet(cutouts);
    }

    void removeCutout(Cutout2DComponent component) {
        cutoutComponents.remove(component);
        component.joinSet(null);
    }

    // A zone of the physics carried by an entity (ArcadeZoneComponent.onAdded)
    void addZone(ArcadeZoneComponent component) {
        zoneComponents.add(component);
    }

    void removeZone(ArcadeZoneComponent component) {
        zoneComponents.remove(component);
    }

    // The lights carried by its entities, in its lighting or waiting for one (tests)
    int lightComponentCount() {
        return lightComponents.size();
    }

    // A light carried by an entity joins the world (Light2DComponent.onAdded), and its lighting
    void addLight(Light2DComponent component) {
        lightComponents.add(component);
        if (lighting2D != null)
            lighting2D.add(component.light());
    }

    void removeLight(Light2DComponent component) {
        lightComponents.remove(component);
        if (lighting2D != null)
            lighting2D.remove(component.light());
    }

    // An occluder carried by an entity joins the world (Occluder2DComponent.onAdded), and its lighting
    void addOccluder(Occluder2DComponent component) {
        occluderComponents.add(component);
        if (lighting2D != null)
            component.join(lighting2D);
    }

    void removeOccluder(Occluder2DComponent component) {
        occluderComponents.remove(component);
        if (lighting2D != null)
            component.leave(lighting2D);
    }

    // A zone of ambient light carried by an entity joins the world (AmbientLightZone2DComponent.onAdded), and its
    // lighting
    void addAmbientZone(AmbientLightZone2DComponent component) {
        ambientZoneComponents.add(component);
        if (lighting2D != null)
            lighting2D.addAmbientZone(component.zone());
    }

    void removeAmbientZone(AmbientLightZone2DComponent component) {
        ambientZoneComponents.remove(component);
        if (lighting2D != null)
            lighting2D.removeAmbientZone(component.zone());
    }

    // Maps

    /** The factories used by {@link #spawnMap}: those of the plugins of the engine of the thread at the creation. */
    public EntityFactories factories() {
        return factories;
    }

    /** Uses these factories from now on (a world without engine, a test). */
    public EntityWorld setFactories(EntityFactories factories) {
        this.factories = Objects.requireNonNull(factories, "factories");
        return this;
    }

    /** {@link #instance(String, TileMap)} under the name of the map resource. */
    public TileMapInstance instance(TileMap map) {
        return instance(map.getDataName(), map);
    }

    /**
     * A map in play whose tiles changed are those of {@link #states()} ({@link EntityStates#tiles(String)}): written with
     * the save, found again at the next visit. Given to the renderer of the map, to its grids and to {@link #spawnMap};
     * made after {@link #setStates}, whose states it holds.
     *
     * @param name name of the map in the states (not empty, without {@code #})
     */
    public TileMapInstance instance(String name, TileMap map) {
        return new TileMapInstance(map, states.tiles(name));
    }

    /**
     * {@link #spawnMap(String, TileMapInstance, float, float)} under the name given to {@link #instance}, so that the
     * states of the entities and the tiles go together; the one of the map resource for an instance that no save keeps.
     */
    public EntityGroup spawnMap(TileMapInstance tiles, float offsetX, float offsetY) {
        String name = states.mapOf(tiles.changes());
        return spawnMap(name != null ? name : tiles.map().getDataName(), tiles, offsetX, offsetY);
    }

    /**
     * Makes the entities of a map, at an offset in the world: for each object of each object layer (in the order of
     * the layers, then of the objects) whose class has a factory ({@link #factories()}), the entity of the factory,
     * with the identifier {@code name#objectId} and the layer of the index of its object layer. An object whose
     * property {@link ScriptComponent#PROPERTY} names a script gets its {@link ScriptComponent}: added after its
     * factory unless the factory added one, on an entity named after the object when its class has no factory.
     * The links of each
     * entity (properties of type object of its object, {@link Entity#link}) are resolved among the entities of the
     * group, then they are added together: every {@code onAdded}, then every {@code onAwake}. An object whose entity
     * was removed for good ({@link EntityStates#isRemovedForGood} of {@link #states()}) is skipped. A factory that
     * throws is an ERROR, its object is skipped.
     *
     * @param name    name of the map, the first part of the identifiers (not empty, without {@code #})
     * @param tiles   the map in play: {@link #instance}, or {@code new TileMapInstance(map)} for tiles that no save keeps
     * @param offsetX where the left side of the map is in the world, units
     * @param offsetY where the top side of the map is in the world, units
     * @return the group of the entities made
     */
    public EntityGroup spawnMap(String name, TileMapInstance tiles, float offsetX, float offsetY) {
        TileMap map = tiles.map();
        EntityId.CheckMap(name);
        EntityGroup group = new EntityGroup(this, name, tiles, offsetX, offsetY);
        EntitySpawnContext context = new EntitySpawnContext(this, group);
        Map<Integer, Entity> byObject = new HashMap<>();
        List<MapObject> objects = new ArrayList<>();

        List<MapLayer> layers = map.layers();
        for (int layerIndex = 0; layerIndex < layers.size(); ++layerIndex) {
            if (!(layers.get(layerIndex) instanceof ObjectLayer))
                continue;
            ObjectLayer layer = (ObjectLayer) layers.get(layerIndex);
            for (MapObject object : layer.objects()) {
                IEntityFactory factory = factories.get(object.className());
                String script = ScriptComponent.ScriptOf(object.properties());
                if ((factory == null && script.isEmpty()) || states.isRemovedForGood(new EntityId(name, object.id())))
                    continue;
                Entity entity = create(factory != null ? factory : SCRIPTED, object, layer, layerIndex, context);
                if (entity == null)
                    continue;
                // The script of the object, after its factory unless the factory added one
                if (!script.isEmpty() && entity.component(ScriptComponent.class) == null)
                    entity.add(new ScriptComponent(script, object.properties()));
                entity.setId(new EntityId(name, object.id()), object);
                entity.setLayer(layerIndex);
                entity.setGroup(group);
                group.addEntity(entity);
                byObject.put(object.id(), entity);
                objects.add(object);
            }
        }

        // Links among the entities of the group: a property of type object, or a list of objects only (an entry by
        // object, in order); an object of no entity of the group (0, another map, no factory) left out
        for (int i = 0; i < objects.size(); ++i) {
            MapProperties properties = objects.get(i).properties();
            Entity entity = group.entities().get(i);
            for (String property : properties.names()) {
                EPropertyType type = properties.type(property);
                if (type == EPropertyType.OBJECT) {
                    Entity target = byObject.get(properties.getObject(property, 0));
                    if (target != null)
                        entity.addLink(property, target);
                } else if (type == EPropertyType.LIST && IsListOfObjects(properties.getList(property))) {
                    MapPropertyList list = properties.getList(property);
                    for (int element = 0; element < list.size(); ++element) {
                        Entity target = byObject.get(list.getObject(element, 0));
                        if (target != null)
                            entity.addLink(property, target);
                    }
                }
            }
        }

        groups.add(group);
        // Added together: every onAdded, then every onAwake
        boolean wasPassing = passing;
        passing = true;
        try {
            for (Entity entity : group.entities())
                add(entity);
        } finally {
            passing = wasPassing;
        }
        if (!passing)
            applyChanges();
        return group;
    }

    // Whether a list holds objects only (a list of links): a list mixing objects and other values stays data, an empty
    // one links nothing
    static boolean IsListOfObjects(MapPropertyList list) {
        if (list.isEmpty())
            return false;
        for (int i = 0; i < list.size(); ++i) {
            if (list.type(i) != EPropertyType.OBJECT)
                return false;
        }
        return true;
    }

    // The factory of an object of a class without factory that names a script: an entity named after its object
    private static final IEntityFactory SCRIPTED = (object, context) ->
            context.place(object.name().isEmpty() ? new Entity() : new Entity(object.name()));

    // Where the scripts of the entities come from: the engine of the thread when null (a test sets its own)
    private ScriptSource scriptSource;

    ScriptSource scriptSource() {
        return scriptSource;
    }

    void setScriptSource(ScriptSource source) {
        scriptSource = source;
    }

    private static Entity create(IEntityFactory factory, MapObject object, ObjectLayer layer, int layerIndex,
                                 EntitySpawnContext context) {
        context.set(object, layer, layerIndex);
        try {
            Entity entity = factory.create(object, context);
            if (entity != null && entity.world() != null) {
                Logger.Error(Logger.CATEGORY_ENTITIES, "The factory of " + object.className() + " gave " + entity
                        + ", already in a world, for the object " + object.id() + " of " + context.group().name());
                return null;
            }
            return entity;
        } catch (RuntimeException e) {
            Logger.Error(Logger.CATEGORY_ENTITIES, "The factory of " + object.className() + " threw for the object "
                    + object.id() + " of " + context.group().name() + ": skipped", e);
            return null;
        }
    }

    /** The groups made by {@link #spawnMap}, in their order, until they are removed; read-only, live. */
    public List<EntityGroup> groups() {
        return groupsView;
    }

    /**
     * Removes the entities of a group still in this world (their persistent state is kept); the entities made by
     * the code stay.
     *
     * @throws IllegalArgumentException for a group of another world
     */
    public void removeGroup(EntityGroup group) {
        Objects.requireNonNull(group, "group");
        if (group.world() != this)
            throw new IllegalArgumentException("The " + group + " belongs to the world " + group.world().name());
        group.setRemoved();
        groups.remove(group);
        boolean wasPassing = passing;
        passing = true;
        try {
            // From the end: an entity of a script waiting to enter leaves the group at once
            List<Entity> entities = group.entities();
            for (int i = entities.size() - 1; i >= 0; --i)
                remove(entities.get(i));
        } finally {
            passing = wasPassing;
        }
        if (!passing)
            applyChanges();
    }

    // Passes

    /** The signals of the world: sent to entities, published on the topics of its bus. */
    public EntitySignals signals() {
        return signals;
    }

    /**
     * The combat of the world: the hitboxes and hurtboxes of its entities, whose hits it resolves at each
     * {@link #update}; made at the first call (a hitbox or a hurtbox entering the world makes it).
     */
    public EntityCombat combat() {
        if (combat == null)
            combat = CombatAccess.combat().create(this);
        return combat;
    }

    // The hooks deliverHook calls
    private static final int HOOK_SIGNAL = 0;
    private static final int HOOK_ANIMATION_EVENT = 1;
    private static final int HOOK_ANIMATION_END = 2;
    private static final int HOOK_HIT = 3;
    private static final int HOOK_HIT_LANDED = 4;

    static {
        EntitiesAccess.setWorldHits(new EntitiesAccess.IWorldHits() {
            @Override
            public void deliverHit(Entity entity, Hit hit, boolean landed) {
                EntityWorld world = entity.world();
                if (world != null)
                    world.deliverHook(entity, landed ? HOOK_HIT_LANDED : HOOK_HIT, null, hit, null, 0, null);
            }

            @Override
            public long order(Entity entity) {
                return entity.order();
            }

            @Override
            public EntityCombat existingCombat(EntityWorld world) {
                return world.combat;
            }
        });
    }

    // A signal of the queue reaches its target (EntitySignals.deliver, during a pass)
    void deliver(Entity target, String signal, Object value, Entity sender) {
        deliverHook(target, HOOK_SIGNAL, signal, value, sender, 0, null);
    }

    // An event (null: the end of the clip) of an animation component reaches its entity (AnimationComponent, during
    // its update)
    void deliverAnimation(Entity target, AnimationComponent source, String event, int frame) {
        deliverHook(target, event != null ? HOOK_ANIMATION_EVENT : HOOK_ANIMATION_END, event, null, null, frame,
                source);
    }

    // The hook of each attached component of the target, in their order, then that of the target, while it stays in
    // the world; a hook that throws removes the entity (fail)
    private void deliverHook(Entity target, int hook, String name, Object value, Entity sender, int frame,
                             AnimationComponent source) {
        if (target.world() != this || target.place() != Entity.ADDED)
            return;
        List<EntityComponent> components = target.componentList();
        if (!components.isEmpty()) {
            target.beginComponentPass();
            try {
                for (int i = 0; i < components.size() && target.place() == Entity.ADDED; ++i) {
                    EntityComponent component = components.get(i);
                    if (!component.isAttached())
                        continue;
                    try {
                        if (hook == HOOK_SIGNAL)
                            component.onSignal(name, value, sender);
                        else if (hook == HOOK_ANIMATION_EVENT)
                            component.onAnimationEvent(name, frame, source);
                        else if (hook == HOOK_ANIMATION_END)
                            component.onAnimationEnd(source);
                        else if (hook == HOOK_HIT)
                            component.onHit((Hit) value);
                        else
                            component.onHitLanded((Hit) value);
                    } catch (RuntimeException e) {
                        fail(target, component + "." + HookName(hook, name), e);
                    }
                }
            } finally {
                target.endComponentPass();
            }
            if (target.place() != Entity.ADDED)
                return;
        }
        try {
            if (hook == HOOK_SIGNAL)
                target.onSignal(name, value, sender);
            else if (hook == HOOK_ANIMATION_EVENT)
                target.onAnimationEvent(name, frame, source);
            else if (hook == HOOK_ANIMATION_END)
                target.onAnimationEnd(source);
            else if (hook == HOOK_HIT)
                target.onHit((Hit) value);
            else
                target.onHitLanded((Hit) value);
        } catch (RuntimeException e) {
            fail(target, HookName(hook, name), e);
        }
    }

    private static String HookName(int hook, String name) {
        switch (hook) {
            case HOOK_SIGNAL:
                return "onSignal(" + name + ")";
            case HOOK_ANIMATION_EVENT:
                return "onAnimationEvent(" + name + ")";
            case HOOK_ANIMATION_END:
                return "onAnimationEnd";
            case HOOK_HIT:
                return "onHit";
            default:
                return "onHitLanded";
        }
    }

    /**
     * The clock this world follows in {@link #update()}: the time of the game of the engine of the thread of its
     * creation by default ({@code null} without engine).
     */
    public IClock clock() {
        return clock;
    }

    /**
     * Gives this world its own clock: a child of the time of the game to pause or slow it down alone
     * ({@code Clock.child()}), the real time, or a clock of the game (replay, network).
     * @return this world
     */
    public EntityWorld setClock(IClock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
        updatedAt = Double.NaN;
        drawFraction.reset();
        if (particles != null)
            particles.setClock(clock);
        return this;
    }

    // For the sounds of its entities, those already launched included: its clock of the moment; null without clock
    IClock soundClock() {
        if (clock == null)
            return null;
        if (soundClock == null)
            soundClock = new CurrentClock();
        return soundClock;
    }

    private final class CurrentClock implements IClock {
        @Override
        public float delta() {
            return clock.delta();
        }

        @Override
        public double now() {
            return clock.now();
        }

        @Override
        public float scale() {
            return clock.scale();
        }

        @Override
        public float speed() {
            return clock.speed();
        }

        @Override
        public boolean isPaused() {
            return clock.isPaused();
        }

        @Override
        public boolean isFrozen() {
            return clock.isFrozen();
        }
    }

    /**
     * Where the frame drawn now is between the start of the last update (0) and its end (1), for the entities drawn
     * by their own position (neither a body nor a carrier): the time of its clock since that update plus the time it
     * passed since its advance ({@code IClock.sinceAdvance}), over the seconds of the update, bounded. Smooth for a
     * world updated by hand once every few ticks (a fixed step of the game in slow motion), fixed in a pause or a
     * freeze; 1 before the first update, after an update of 0 seconds, outside of a frame, when the interpolation is
     * off ({@code GameTime.isInterpolating}) or without engine.
     */
    public float drawFraction() {
        return drawFraction.get(time, clock);
    }

    /**
     * Updates the world by the delta of its clock ({@link #clock()}) when it moved at the last tick: in a pause or a
     * freeze, nothing is called (no update, no hook, no wait of a script) and the signals sent meanwhile wait for the
     * next update. Called once per tick; a second call in the same tick does nothing.
     *
     * @throws IllegalStateException without a clock (a world created without engine), or when called during a pass
     *                               of this world (by a hook)
     */
    public void update() {
        if (clock == null)
            throw new IllegalStateException("The world " + name + " has no clock (created without engine): setClock");
        if (!clock.advanced())
            return;
        double now = clock.now();
        if (now == updatedAt)
            return;
        updatedAt = now;
        update(clock.delta());
    }

    /**
     * Updates the active entities in the order they were added (each one: the actions of its
     * {@link Entity#scheduler()}, its components then {@link Entity#update}), applies the additions and removals asked meanwhile, then resolves the hits of its combat
     * ({@link #combat()}), delivers the signals queued ({@link #signals()}) and applies the changes they asked. Always runs, whatever the clock: for a world moved by
     * hand (tests, a fixed step of the game), {@link #update()} otherwise.
     *
     * @param seconds the duration of the tick
     * @throws IllegalStateException when called during a pass of this world (by a hook)
     */
    public void update(float seconds) {
        beginPass("update");
        // What a script created while the last changes were applied enters at the end of this pass
        if (!nextUpdateAdds.isEmpty()) {
            for (int i = 0; i < nextUpdateAdds.size(); ++i)
                pendingAdds.add(nextUpdateAdds.get(i));
            nextUpdateAdds.clear();
        }
        try {
            if (followedCamera != null)
                readCameraArea();
            int count = entities.size();
            for (int i = 0; i < count; ++i)
                entities.get(i).keepPreviousPosition();
            drawFraction.updated(clock, seconds);
            for (int i = 0; i < count; ++i) {
                Entity entity = entities.get(i);
                if (entity.place() != Entity.ADDED)
                    continue;
                boolean active = !hasActiveArea || entity.isAlwaysActive()
                        || entity.overlaps(activeX, activeY, activeWidth, activeHeight);
                entity.setActive(active);
                if (active)
                    updateEntity(entity, seconds);
            }
            // The streams of the particles go where their entities are now, asleep with the inactive ones
            for (int i = 0; i < particleComponents.size(); ++i) {
                ParticleComponent component = particleComponents.get(i);
                try {
                    component.follow(seconds);
                } catch (RuntimeException e) {
                    fail(component.entity(), component + ".update", e);
                }
            }
            placeZones();
        } finally {
            passing = false;
        }
        applyChanges();

        passing = true;
        try {
            if (combat != null)
                CombatAccess.combat().resolve(combat, seconds);
            signals.deliver();
            // The signals may have moved entities
            placeZones();
        } finally {
            passing = false;
        }
        applyChanges();

        if (particles != null) {
            if (physics != null && (particles.grid() != physics.grid()
                    || particles.pixelsPerUnit() != physics.pixelsPerUnit()))
                particles.setGrid(physics.grid(), physics.pixelsPerUnit());
            particles.update(seconds);
        }
    }

    // Every carried zone at the final place of its entity: its carrier may be updated after it, or it may be inactive
    private void placeZones() {
        for (int i = 0; i < cutoutComponents.size(); ++i) {
            Cutout2DComponent component = cutoutComponents.get(i);
            try {
                component.place();
            } catch (RuntimeException e) {
                fail(component.entity(), component + ".place", e);
            }
        }
        for (int i = 0; i < zoneComponents.size(); ++i) {
            ArcadeZoneComponent component = zoneComponents.get(i);
            try {
                component.place();
            } catch (RuntimeException e) {
                fail(component.entity(), component + ".place", e);
            }
        }
    }

    private void updateEntity(Entity entity, float worldSeconds) {
        if (entity.totalTimeScale() == 0) {
            entity.followBodies();
            entity.placeCarried();
            return;
        }
        float seconds = worldSeconds * entity.totalTimeScale();
        Scheduler scheduler = entity.existingScheduler();
        if (scheduler != null) {
            try {
                scheduler.update(seconds);
            } catch (RuntimeException e) {
                fail(entity, "scheduler", e);
            }
            if (entity.place() != Entity.ADDED)
                return;
        }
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
        entity.placeCarried();
    }

    /**
     * Draws the entities by layer, then depth, then order of addition (each one: its components then
     * {@link Entity#draw}), then applies the additions and removals asked meanwhile. Inactive entities are drawn too
     * (the renderers cull what is out of the view). Main thread of the engine that draws.
     *
     * @throws IllegalStateException when called during a pass of this world (by a hook)
     */
    public void draw() {
        drawLayers(Integer.MIN_VALUE, Integer.MAX_VALUE);
    }

    /**
     * Draws the entities whose layer is in [fromLayer, toLayer) (see {@link #draw()}): what a game draws between two
     * slices of a map, or over its own renderers.
     *
     * @param fromLayer first layer drawn
     * @param toLayer   layer after the last one drawn ({@link Integer#MAX_VALUE}: every layer from fromLayer on)
     */
    public void drawLayers(int fromLayer, int toLayer) {
        beginPass("draw");
        try {
            sortDrawOrder();
            Particles2D drawn = particles;
            if (drawn != null)
                drawn.drawBegin(fromLayer, toLayer);
            int count = drawOrder.size();
            for (int i = firstDrawn(fromLayer); i < count; ++i) {
                Entity entity = drawOrder.get(i);
                if (toLayer != Integer.MAX_VALUE && entity.layer() >= toLayer)
                    break;
                if (entity.place() != Entity.ADDED)
                    continue;
                // The particles of a lower layer or depth first; at the same ones, after the entities
                if (drawn != null)
                    drawn.drawBefore(entity.layer(), entity.depth());
                drawEntity(entity);
            }
            if (drawn != null)
                drawn.drawEnd();
        } finally {
            passing = false;
        }
        applyChanges();
    }

    /**
     * Draws a map and the entities between its slices: the entities of layer {@code l} are drawn over the slices made
     * of the layers before {@code l} and under the others, so that an entity made from an object of the map (its layer
     * is the index of its object layer in {@code TileMap.layers()}) is drawn where its layer is in the map. Entities of
     * a negative layer are drawn under the map, the ones after its last layer over it.
     */
    public void draw(SlicedTileMapRenderer map) {
        Objects.requireNonNull(map, "map");
        int from = Integer.MIN_VALUE;
        for (int slice = 0; slice < map.sliceCount(); ++slice) {
            TileMapSlice drawn = map.getSlice(slice);
            drawLayers(from, drawn.firstLayerIndex());
            map.display(slice);
            from = drawn.lastLayerIndex() + 1;
        }
        drawLayers(from, Integer.MAX_VALUE);
    }

    // The first entity of the drawing order whose layer is at least this one
    private int firstDrawn(int layer) {
        int low = 0;
        int high = drawOrder.size();
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (drawOrder.get(middle).layer() < layer)
                low = middle + 1;
            else
                high = middle;
        }
        return low;
    }

    // Insertion sort: stable, allocation free, nearly linear on an order that changed a little (a depth by y)
    private void sortDrawOrder() {
        if (!drawOrderDirty)
            return;
        drawOrderDirty = false;
        for (int i = 1; i < drawOrder.size(); ++i) {
            Entity entity = drawOrder.get(i);
            int j = i - 1;
            while (j >= 0 && DrawnAfter(drawOrder.get(j), entity)) {
                drawOrder.set(j + 1, drawOrder.get(j));
                --j;
            }
            drawOrder.set(j + 1, entity);
        }
    }

    private static boolean DrawnAfter(Entity a, Entity b) {
        if (a.layer() != b.layer())
            return a.layer() > b.layer();
        int depth = Float.compare(a.depth(), b.depth());
        if (depth != 0)
            return depth > 0;
        return a.order() > b.order();
    }

    /**
     * The entities in their drawing order (layer, depth, order of addition), read-only; sorted by this call when a
     * layer or a depth changed.
     */
    public List<Entity> drawOrder() {
        sortDrawOrder();
        return drawOrderView;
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
        int handle = entity.spatialHandle();
        if (handle >= 0)
            spatial.move(handle, entity.x(), entity.y(), entity.width(), entity.height());
    }

    void drawOrderChanged() {
        drawOrderDirty = true;
    }

    private void index(Entity entity) {
        drawOrder.add(entity);
        drawOrderDirty = true;
        entity.setSpatialHandle(spatial.add(entity, entity.order(), entity.x(), entity.y(), entity.width(),
                entity.height()));
        if (!entity.name().isEmpty())
            byName.add(entity.name(), entity);
        if (entity.id() != null)
            byId.add(entity.id(), entity);
        for (int i = 0; i < trackedTypes.size(); ++i) {
            if (trackedTypes.get(i).isInstance(entity))
                trackedLists.get(i).add(entity);
        }
    }

    // Takes the entities whose removal is applied (PENDING_REMOVE) out of a list, keeping the order
    private static void dropRemoved(List<Entity> list) {
        int kept = 0;
        for (int i = 0; i < list.size(); ++i) {
            Entity entity = list.get(i);
            if (entity.place() != Entity.PENDING_REMOVE)
                list.set(kept++, entity);
        }
        for (int i = list.size() - 1; i >= kept; --i)
            list.remove(i);
    }

    // The lists that hold the entities by value are purged by dropRemoved, once for the whole batch
    private void unindex(Entity entity) {
        spatial.remove(entity.spatialHandle());
        entity.setSpatialHandle(-1);
        if (!entity.name().isEmpty())
            byName.remove(entity.name(), entity);
        if (entity.id() != null)
            byId.remove(entity.id(), entity);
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

    /**
     * The first entity added with this identifier, {@code null} for none (two groups of the same map share their
     * identifiers: the first one added).
     */
    public Entity find(EntityId id) {
        return id == null ? null : byId.first(id);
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
        List<Entity> list = typeList(type);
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
        List<Entity> list = typeList(type);
        for (int i = 0; i < list.size(); ++i)
            out.add(type.cast(list.get(i)));
        return out;
    }

    /** The number of entities of this type (see {@link #first}). */
    public int count(Class<?> type) {
        return typeList(type).size();
    }

    private List<Entity> typeList(Class<?> type) {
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

    /**
     * Puts the entities whose box overlaps the area in {@code out} (cleared first), in their order of addition (see
     * {@link Entity#overlaps} for the sides). Through the spatial index: the work grows with the entities near the
     * area, not with the world; nothing allocated once the lists have grown.
     *
     * @return out
     */
    public List<Entity> findIn(float x, float y, float width, float height, List<Entity> out) {
        return findIn(Entity.class, x, y, width, height, out);
    }

    /**
     * Same as {@link #findIn(float, float, float, float, List)}, keeping the entities of this type (subtypes and
     * interfaces included).
     *
     * @return out
     */
    public <T> List<T> findIn(Class<T> type, float x, float y, float width, float height, List<T> out) {
        out.clear();
        scratch.clear();
        spatial.query(x, y, x + width, y + height, scratch);
        for (int i = 0; i < scratch.size(); ++i) {
            Entity entity = scratch.get(i);
            if (entity.place() == Entity.ADDED && type.isInstance(entity))
                out.add(type.cast(entity));
        }
        scratch.clear();
        return out;
    }

    /** The side of a cell of the spatial index, units: 64 pixels of the project by default. */
    public float cellSize() {
        return spatial.cellSize();
    }

    /**
     * Changes the side of a cell of the spatial index, units: about the size of the largest common entity (each
     * entity is listed in every cell it overlaps); the entities are listed again.
     */
    public EntityWorld setCellSize(float cellSize) {
        spatial.setCellSize(cellSize);
        return this;
    }

    // Active area

    /**
     * Limits the updates to the entities that overlap this area (units), and the ones always active; stops following
     * a camera.
     */
    public EntityWorld setActiveArea(float x, float y, float width, float height) {
        if (!(width >= 0) || !(height >= 0))
            throw new IllegalArgumentException("The size of an area is at least 0: " + width + " x " + height);
        followedCamera = null;
        hasActiveArea = true;
        activeX = x;
        activeY = y;
        activeWidth = width;
        activeHeight = height;
        return this;
    }

    /**
     * Limits the updates to the entities that overlap the view of the camera (its position and view size, rotation
     * ignored) grown by a margin on each side, read at each update, and the ones always active.
     *
     * @param margin units added on each side of the view, at least 0: room for the entities that come into view
     */
    public EntityWorld followCamera(Camera2D camera, float margin) {
        Objects.requireNonNull(camera, "camera");
        if (!(margin >= 0))
            throw new IllegalArgumentException("The margin is at least 0: " + margin);
        followedCamera = camera;
        cameraMargin = margin;
        hasActiveArea = true;
        readCameraArea();
        return this;
    }

    private void readCameraArea() {
        activeX = followedCamera.getCamPosRef().x - cameraMargin;
        activeY = followedCamera.getCamPosRef().y - cameraMargin;
        activeWidth = followedCamera.getViewWidth() + 2 * cameraMargin;
        activeHeight = followedCamera.getViewHeight() + 2 * cameraMargin;
    }

    /** Every entity is active again (no area, no camera followed). */
    public EntityWorld clearActiveArea() {
        hasActiveArea = false;
        followedCamera = null;
        return this;
    }

    /** True when an area limits the updates. */
    public boolean hasActiveArea() {
        return hasActiveArea;
    }

    /** The camera whose view is the active area, {@code null} for none. */
    public Camera2D followedCamera() {
        return followedCamera;
    }

    /** The left side of the active area at the last update (or when it was set), units. */
    public float activeAreaX() {
        return activeX;
    }

    /** The top side of the active area, units. */
    public float activeAreaY() {
        return activeY;
    }

    /** The width of the active area, units. */
    public float activeAreaWidth() {
        return activeWidth;
    }

    /** The height of the active area, units. */
    public float activeAreaHeight() {
        return activeHeight;
    }

    @Override
    public String toString() {
        return "EntityWorld " + name + " (" + entities.size() + " entities)";
    }
}
