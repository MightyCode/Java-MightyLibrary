package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.entities.internal.ZoneCallbacks;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArcadeZone;
import io.github.mightycode.mightylib.physics.arcade.internal.PhysicsAccess;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Gives its entity a zone of the arcade physics, that notices the entities in it and blocks nothing (a trap, the exit
 * of a room, a pressure plate, the sight of an enemy): in the physics world of its world
 * ({@link EntityWorld#setPhysics}) while the entity is in it. It notices the entities by their bodies
 * ({@link ArcadeBodyComponent}), the actors by default ({@link #setDetects}), never its own entity nor the solid the
 * body of its entity is attached to ({@link ArcadeBody#attachTo}).
 * <p>
 * The zone is the box of the entity, or a box of its own ({@link #setBox}). It follows the body of the entity to the
 * end of each step, or else the body of the entity that carries it ({@link Entity#attachTo}), a carrier noticed like
 * any other entity; without any of these bodies in the physics world, it is where the entity was at the end of the last
 * {@link EntityWorld#update}. An entity attached or detached between two updates counts from the end of the next one.
 * Step the physics before {@link EntityWorld#update}.
 * <p>
 * At each update of its entity, the entities in the zone are compared with those already told, and the listener
 * ({@link #setListener}), then the script of the entity ({@code onZoneEnter}, {@code onZoneExit}), are told the exits,
 * then the entries: exactly one exit for each entry, also for an entity that disappeared. What came and went between
 * two updates is not told. Nothing is told while the entity is out of the active area of its world; back in it, it is
 * told the difference. An entity of several boxes counts once. Nothing is told of the entities still inside when the
 * entity of the zone leaves its world.
 */
public final class ArcadeZoneComponent extends EntityComponent {
    // The box asked, from the top left corner of the entity (units), or the box of the entity
    private boolean ownBox;
    private float boxX;
    private float boxY;
    private float boxWidth;
    private float boxHeight;
    private int detects = CollisionCategories.ACTOR_BIT;
    private boolean enabled = true;
    private IZoneListener listener;

    // The world it joined (onAdded), to leave it at onRemoved, and its zone in the physics of that world
    private EntityWorld world;
    private ArcadeZone zone;
    // The steps of the physics when the zone was put there or enabled: it holds nothing until the next one
    private long emptyAt;
    // Counts the stays in a world: what is being told stops when its stay ends
    private int stay;

    // The entities told in and not out, and the lists of the update
    private final List<Entity> told = new ArrayList<>();
    private final List<Entity> toldView = Collections.unmodifiableList(told);
    private final List<Entity> present = new ArrayList<>();
    private final List<Entity> changed = new ArrayList<>();

    /** A zone that is the box of its entity. */
    public ArcadeZoneComponent() {}

    /**
     * Makes the zone a box of its own, in units, instead of the box of the entity.
     * @param dx     from the left side of the entity to the one of the zone
     * @param dy     from the top side of the entity to the one of the zone
     * @param width  width (at least one pixel of the physics)
     * @param height height (at least one pixel of the physics)
     * @throws IllegalArgumentException for a value not finite, or a side not more than 0
     */
    public ArcadeZoneComponent setBox(float dx, float dy, float width, float height) {
        if (!Float.isFinite(dx) || !Float.isFinite(dy))
            throw new IllegalArgumentException("The place of a zone is not finite: " + dx + ", " + dy);
        if (!(width > 0) || !(height > 0) || Float.isInfinite(width) || Float.isInfinite(height))
            throw new IllegalArgumentException("The size of a zone is more than 0, got " + width + " x " + height);
        if (zone != null)
            zone.setSize(width, height);
        ownBox = true;
        boxX = dx;
        boxY = dy;
        boxWidth = width;
        boxHeight = height;
        place();
        return this;
    }

    /**
     * Sets the bits of the categories of the bodies noticed ({@link CollisionCategories#mask}): {@code actor} by
     * default. Counts from the next step of the physics.
     */
    public ArcadeZoneComponent setDetects(int mask) {
        detects = mask;
        if (zone != null)
            zone.setMask(mask);
        return this;
    }

    /** The bits of the categories of the bodies noticed. */
    public int detects() {
        return detects;
    }

    /**
     * Sets whether the zone notices the entities (true by default). Disabled, the exits of those inside are told at the
     * next update; enabled again, it notices from the next step of the physics.
     */
    public ArcadeZoneComponent setEnabled(boolean enabled) {
        if (enabled == this.enabled)
            return this;
        this.enabled = enabled;
        if (zone != null) {
            zone.setEnabled(enabled);
            emptyAt = zone.world().stepCount();
        }
        return this;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** Sets who is told the entries and the exits, {@code null} for none; then told only what changes from now on. */
    public ArcadeZoneComponent setListener(IZoneListener listener) {
        this.listener = listener;
        return this;
    }

    /** Who is told the entries and the exits, {@code null} for none. */
    public IZoneListener listener() {
        return listener;
    }

    /**
     * The entities whose entry was told and not the exit, with or without listener, in the order they entered
     * (read-only view, that changes at the updates of the entity). One that has just left its world stays there until
     * its exit is told ({@link Entity#isInWorld()}).
     */
    public List<Entity> entities() {
        return toldView;
    }

    /** Whether this entity is among {@link #entities()}. */
    public boolean contains(Entity other) {
        return told.contains(other);
    }

    /**
     * The zone in the physics world, {@code null} while the entity is in no world. Its place, its mask and its excluded
     * body are set by the component.
     */
    public ArcadeZone zone() {
        return zone;
    }

    @Override
    protected void onAdded(Entity entity) {
        ArcadeWorld2D physics = entity.world().physics();
        if (physics == null)
            throw new IllegalStateException("A zone needs the physics world of the scene: EntityWorld.setPhysics");
        zone = physics.createZone(entity.x(), entity.y(), ownBox ? boxWidth : entity.width(),
                        ownBox ? boxHeight : entity.height())
                .setMask(detects).setEnabled(enabled).setUserData(entity);
        emptyAt = physics.stepCount();
        world = entity.world();
        world.addZone(this);
        place();
    }

    // The body of the entity may have been added after the zone
    @Override
    protected void onAwake() {
        place();
    }

    @Override
    protected void onRemoved() {
        if (zone == null)
            return;
        ++stay;
        world.removeZone(this);
        zone.world().remove(zone);
        world = null;
        zone = null;
        told.clear();
    }

    // Takes the place of a zone the entity had (its script reloaded): those told by it do not enter again
    void resume(List<Entity> alreadyTold) {
        told.addAll(alreadyTold);
        // The body may have been declared after the zone
        place();
    }

    // The box of another zone, when it has one of its own
    void copyBox(ArcadeZoneComponent previous) {
        if (previous.ownBox)
            setBox(previous.boxX, previous.boxY, previous.boxWidth, previous.boxHeight);
    }

    // On the body of its entity, else on the one of the nearest carrier that has one, else where the entity is: at the
    // end of each pass of its world, once every entity moved. Nothing out of a world
    void place() {
        if (zone == null)
            return;
        Entity entity = entity();
        if (!ownBox)
            zone.setSize(entity.width(), entity.height());
        float dx = boxX;
        float dy = boxY;
        for (Entity holder = entity; holder != null; holder = holder.carrier()) {
            ArcadeBodyComponent component = holder.component(ArcadeBodyComponent.class);
            ArcadeBody body = component == null ? null : component.body();
            if (body != null && body.isInWorld() && body.world() == zone.world()) {
                zone.attachTo(body, dx - component.offsetX(), dy - component.offsetY())
                        .setExcluded(holder == entity ? body : null);
                return;
            }
            dx += holder.carryOffsetX();
            dy += holder.carryOffsetY();
        }
        zone.setPosition(entity.x() + boxX, entity.y() + boxY).setExcluded(null);
    }

    @Override
    protected void update(float seconds) {
        // Not read by a step yet since it is there: those told are not known to be out
        if (enabled && zone.world().stepCount() == emptyAt)
            return;
        int current = stay;
        try {
            findPresent();
            findExits();
            for (int i = 0; i < changed.size() && isStaying(current); ++i) {
                // One at a time: those whose exit is not told yet are still in entities()
                told.remove(changed.get(i));
                tellExit(changed.get(i), current);
            }
            if (!isStaying(current))
                return;

            // Read again: an exit may have changed anything
            findPresent();
            findEntries();
            for (int i = 0; i < changed.size() && isStaying(current); ++i) {
                Entity other = changed.get(i);
                if (i == 0 || isPresent(other)) {
                    told.add(other);
                    tellEntry(other, current);
                }
            }
        } finally {
            present.clear();
            changed.clear();
        }
    }

    // False once a callback removed the entity or the component
    private boolean isStaying(int current) {
        return stay == current && entity().isInWorld();
    }

    private void tellEntry(Entity other, int current) {
        if (listener != null)
            listener.onZoneEnter(other);
        if (isStaying(current))
            ZoneCallbacks.enter(entity(), other);
    }

    private void tellExit(Entity other, int current) {
        if (listener != null)
            listener.onZoneExit(other);
        if (isStaying(current))
            ZoneCallbacks.exit(entity(), other);
    }

    // The entities of the bodies in the zone, each once, in the order of the physics world
    private void findPresent() {
        present.clear();
        List<ArcadeBody> bodies = zone.bodies();
        for (int i = 0; i < bodies.size(); ++i) {
            Object owner = bodies.get(i).userData();
            if (isNoticed(owner) && ((Entity) owner).zoneMark() != this) {
                ((Entity) owner).setZoneMark(this);
                present.add((Entity) owner);
            }
        }
        unmark(present);
    }

    private boolean isPresent(Entity other) {
        if (!isNoticed(other))
            return false;
        List<ArcadeBody> bodies = zone.bodies();
        for (int i = 0; i < bodies.size(); ++i) {
            if (bodies.get(i).userData() == other)
                return true;
        }
        return false;
    }

    // An entity whose removal is asked is already gone
    private boolean isNoticed(Object owner) {
        return owner instanceof Entity && owner != entity() && ((Entity) owner).isInWorld();
    }

    private void findExits() {
        changed.clear();
        mark(present);
        for (int i = 0; i < told.size(); ++i) {
            Entity other = told.get(i);
            if (other.zoneMark() != this && !(enabled && isBodyUnread(other)))
                changed.add(other);
        }
        unmark(present);
    }

    // Its body was made again or put back since the last step (its script reloaded, an object put down): not known to
    // be out
    private boolean isBodyUnread(Entity other) {
        ArcadeBodyComponent component = other.isInWorld() ? other.component(ArcadeBodyComponent.class) : null;
        ArcadeBody body = component == null ? null : component.body();
        return body != null && body.world() == zone.world() && PhysicsAccess.arcadeWorld().isUnreadByZones(body);
    }

    private void findEntries() {
        changed.clear();
        mark(told);
        for (int i = 0; i < present.size(); ++i) {
            if (present.get(i).zoneMark() != this)
                changed.add(present.get(i));
        }
        unmark(told);
    }

    private void mark(List<Entity> entities) {
        for (int i = 0; i < entities.size(); ++i)
            entities.get(i).setZoneMark(this);
    }

    private static void unmark(List<Entity> entities) {
        for (int i = 0; i < entities.size(); ++i)
            entities.get(i).setZoneMark(null);
    }
}
