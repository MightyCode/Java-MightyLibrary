package io.github.mightycode.mightylib.entities.combat;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.combat.internal.CombatAccess;
import io.github.mightycode.mightylib.entities.internal.EntitiesAccess;
import io.github.mightycode.mightylib.entities.internal.EntitySpatialHash;
import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.graphics.debug.DebugLifetimes;
import io.github.mightycode.mightylib.graphics.debug.EDebugSpace;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.registry.Registrations;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * The combat of an {@link EntityWorld} ({@link EntityWorld#combat()}): the {@link Hitbox}es and {@link Hurtbox}es of
 * its entities, whose hits it resolves at each update of the world, after the update of the entities and before the
 * signals, in two steps:
 * <ol>
 * <li>collection: the active hitboxes of the active entities, in the order of the world, each one with the entities
 * its box overlaps (in their order), through the first of their hurtboxes the filter lets through, each entity once
 * per activation of the hitbox;</li>
 * <li>delivery, in the order of collection, each hit checked again (target still in the world, hurtbox enabled,
 * hitbox active, filter: two attackers in one pass make one hit when the first makes the target invincible), then:
 * the knockback set on the body of the target, its invincibility started, {@code onHit} of the target (its components
 * first), {@code onHitLanded} of the attacker.</li>
 * </ol>
 * The hooks may emit signals, add or remove entities (applied after the pass), deactivate boxes (seen by the checks of
 * the next hits). The target may be out of the active area, the attacker not. Nothing allocated per pass once its
 * arrays grew.
 */
public final class EntityCombat {
    private static final Color4f HITBOX_COLOR = new Color4f(1f, 0.25f, 0.2f, 1f);
    private static final Color4f HURTBOX_COLOR = new Color4f(1f, 0.95f, 0.3f, 1f);
    private static final Color4f HURTBOX_DIM_COLOR = new Color4f(1f, 0.95f, 0.3f, 0.3f);
    private static final Color4f KNOCKBACK_COLOR = new Color4f(1f, 0.55f, 0.1f, 1f);
    // Width of the outline of an active hitbox, pixels of the screen (an inactive one: 1)
    private static final float ACTIVE_WIDTH = 3f;

    private final EntityWorld world;
    // The categories of the engine of its creation, the reserved ones without engine
    private final CollisionCategories engineCategories;
    private final ArrayList<Hitbox> hitboxes = new ArrayList<>();
    private final List<Hitbox> hitboxesView = Collections.unmodifiableList(hitboxes);
    private final ArrayList<Hurtbox> hurtboxes = new ArrayList<>();
    private final List<Hurtbox> hurtboxesView = Collections.unmodifiableList(hurtboxes);
    // The hurtboxes whose box is present, by their rank
    private final EntitySpatialHash<Hurtbox> spatial;
    private IHitFilter filter = HitFilters.DEFAULT;
    private long nextRank;
    // The boxes taken out still in the lists (compact)
    private int removedHitboxes;
    private int removedHurtboxes;

    // Collection: the hurtboxes a hitbox overlaps, then the hits kept, in parallel arrays reused
    private final ArrayList<Hurtbox> candidates = new ArrayList<>();
    private Hitbox[] collectedHitboxes = new Hitbox[8];
    private Hurtbox[] collectedHurtboxes = new Hurtbox[8];
    private float[] collectedContacts = new float[16];
    private int collected;
    private final Vector4f hitBox = new Vector4f();
    private final Vector4f hurtBox = new Vector4f();
    private final Hit hit = new Hit();
    private boolean resolving;
    // Hits without attacker queued by simulateHit, delivered at the next resolution
    private final ArrayList<Entity> simulatedTargets = new ArrayList<>();
    // Per hit: damage, direction x and y, knockback speed, lift and time
    private static final int SIMULATED_STRIDE = 6;
    private float[] simulatedValues = new float[SIMULATED_STRIDE * 2];
    private final Vector4f debugBox = new Vector4f();
    // Where the entity of a box is drawn now (the boxes of debug follow the sprites)
    private final Vector2f debugDrawn = new Vector2f();

    static {
        CombatAccess.setCombat(new CombatAccess.ICombat() {
            @Override
            public EntityCombat create(EntityWorld world) {
                return new EntityCombat(world);
            }

            @Override
            public void resolve(EntityCombat combat, float seconds) {
                combat.resolve(seconds);
            }

            @Override
            public void copyBox(Hitbox hitbox, Hitbox previous) {
                hitbox.copyBox(previous);
            }

            @Override
            public void copyLastHit(Hurtbox hurtbox, Hurtbox previous) {
                hurtbox.copyLastHit(previous);
            }
        });
    }

    private EntityCombat(EntityWorld world) {
        this.world = world;
        spatial = new EntitySpatialHash<>(world.cellSize());
        Engine engine = Engine.currentOrNull();
        Registrations registrations = engine != null ? engine.registrations() : null;
        engineCategories = registrations != null ? registrations.collisionCategories() : CollisionCategories.DEFAULT;
    }

    /** The world of the combat. */
    public EntityWorld world() {
        return world;
    }

    /**
     * The categories of collision whose names the scripts and the commands give to the boxes: those of the physics of
     * the world ({@link EntityWorld#physics()}), else those of the engine of its creation, else the reserved ones.
     */
    public CollisionCategories categories() {
        ArcadeWorld2D physics = world.physics();
        return physics != null ? physics.collisionCategories() : engineCategories;
    }

    /**
     * The hitboxes of the entities of the world, in the order of the world, read-only; call it again after a change
     * of the world (a box taken out leaves the list at the next call).
     */
    public List<Hitbox> hitboxes() {
        compact();
        return hitboxesView;
    }

    /**
     * The hurtboxes of the entities of the world, in the order of the world, read-only; call it again after a change
     * of the world (a box taken out leaves the list at the next call).
     */
    public List<Hurtbox> hurtboxes() {
        compact();
        return hurtboxesView;
    }

    /** The filter of the hits, {@link HitFilters#DEFAULT} by default. */
    public IHitFilter filter() {
        return filter;
    }

    /**
     * Replaces the filter of the hits (teams, no hit through walls): compose it with {@link HitFilters#DEFAULT} to keep
     * the categories, the attached entities and the invincibility.
     * @return this combat
     */
    public EntityCombat setFilter(IHitFilter filter) {
        this.filter = Objects.requireNonNull(filter, "filter");
        return this;
    }

    /**
     * Queues a hit without attacker on the first enabled hurtbox of the entity, delivered at the next resolution (the
     * next update of the world that runs), whatever the filter and the invincibility: {@code onHit} of the target
     * with a {@link Hit} whose attacker and hitbox are {@code null}, no knockback, its invincibility started. For the
     * commands and the tests; nothing when the entity has no enabled hurtbox then. A hit queued by a callback of
     * this resolution waits for the next one. On the thread that updates the world.
     *
     * @param damage     the damage of the hit
     * @param directionX the direction of the hit (made of length 1; 0, 0: none)
     * @param directionY see directionX
     * @throws IllegalArgumentException for an entity of another world, or values that are not finite
     */
    public void simulateHit(Entity target, float damage, float directionX, float directionY) {
        simulateHit(target, damage, directionX, directionY, 0, 0, 0);
    }

    /**
     * Queues a hit without attacker as {@link #simulateHit(Entity, float, float, float)} does, with a knockback
     * applied as the one of a hitbox ({@link Hitbox#setKnockback}): times the scale of the hurtbox, set once on the
     * body of the target, its time given to the hurtbox.
     *
     * @param damage     the damage of the hit
     * @param directionX the direction of the hit (made of length 1; 0, 0: none)
     * @param directionY see directionX
     * @param speed      speed of the knockback along the direction, units per second
     * @param lift       speed of the knockback upward, units per second
     * @param time       how long the target is under the knockback, seconds, at least 0
     * @throws IllegalArgumentException for an entity of another world, values that are not finite or a negative time
     */
    public void simulateHit(Entity target, float damage, float directionX, float directionY, float speed, float lift,
                            float time) {
        Objects.requireNonNull(target, "target");
        if (target.world() != world)
            throw new IllegalArgumentException(target + " is not in the world " + world.name());
        if (!Float.isFinite(damage) || !Float.isFinite(directionX) || !Float.isFinite(directionY)
                || !Float.isFinite(speed) || !Float.isFinite(lift) || !Float.isFinite(time) || time < 0)
            throw new IllegalArgumentException("Finite values and a time of at least 0 are expected: " + damage + ", "
                    + directionX + ", " + directionY + ", " + speed + ", " + lift + ", " + time);
        float length = (float) Math.sqrt(directionX * directionX + directionY * directionY);
        int index = simulatedTargets.size();
        if (simulatedValues.length < (index + 1) * SIMULATED_STRIDE)
            simulatedValues = Arrays.copyOf(simulatedValues, Math.max(simulatedValues.length * 2,
                    (index + 1) * SIMULATED_STRIDE));
        simulatedTargets.add(target);
        int at = index * SIMULATED_STRIDE;
        simulatedValues[at] = damage;
        simulatedValues[at + 1] = length == 0 ? 0 : directionX / length;
        simulatedValues[at + 2] = length == 0 ? 0 : directionY / length;
        simulatedValues[at + 3] = speed;
        simulatedValues[at + 4] = lift;
        simulatedValues[at + 5] = time;
    }

    /**
     * The first enabled hurtbox of the entity listed in this combat, in the order of its components (a hurtbox taken
     * out is skipped): the one a simulated hit reaches; {@code null} for none.
     */
    public Hurtbox hurtboxOf(Entity entity) {
        List<EntityComponent> components = entity.components();
        for (int i = 0; i < components.size(); ++i) {
            if (components.get(i) instanceof Hurtbox) {
                Hurtbox hurtbox = (Hurtbox) components.get(i);
                if (hurtbox.combat() == this && hurtbox.isEnabled())
                    return hurtbox;
            }
        }
        return null;
    }

    /** The number of hits queued by {@link #simulateHit} not delivered yet. */
    public int simulatedHits() {
        return simulatedTargets.size();
    }

    /**
     * Draws the boxes for debug ({@link EntityWorld#debugDraw} calls it when its drawing is on): the hitboxes in red
     * (a thick outline while active), the hurtboxes in yellow (dim while invincible or disabled), an arrow along the
     * last hit while the knockback lasts. Asked during a frame, at the place of their entity drawn
     * ({@code Entity.drawPosition}), on its sprite. One frame; nothing when the drawings are off. Main thread.
     */
    public void debugDraw(DebugDraw2D draw) {
        if (draw == null || !draw.isEnabled())
            return;
        compact();
        for (int i = 0; i < hurtboxes.size(); ++i) {
            Hurtbox hurtbox = hurtboxes.get(i);
            if (!hurtbox.box(debugBox))
                continue;
            toDrawnPlace(hurtbox.entity());
            boolean dim = hurtbox.isInvincible() || !hurtbox.isEnabled();
            draw.rect(debugBox.x, debugBox.y, debugBox.z, debugBox.w, dim ? HURTBOX_DIM_COLOR : HURTBOX_COLOR);
            if (hurtbox.knockbackRemaining() > 0) {
                float centerX = debugBox.x + debugBox.z * 0.5f;
                float centerY = debugBox.y + debugBox.w * 0.5f;
                float length = Math.max(debugBox.z, debugBox.w);
                draw.arrow(centerX, centerY, centerX + hurtbox.lastHitDirectionX() * length,
                        centerY + hurtbox.lastHitDirectionY() * length, KNOCKBACK_COLOR);
            }
        }
        for (int i = 0; i < hitboxes.size(); ++i) {
            Hitbox hitbox = hitboxes.get(i);
            if (!hitbox.box(debugBox))
                continue;
            toDrawnPlace(hitbox.entity());
            draw.rect(EDebugSpace.WORLD, debugBox.x, debugBox.y, debugBox.z, debugBox.w, HITBOX_COLOR,
                    hitbox.isActive() ? ACTIVE_WIDTH : DebugDraw2D.DEFAULT_WIDTH, DebugLifetimes.oneFrame());
        }
    }

    // The box of the tick moved as its entity is drawn
    private void toDrawnPlace(Entity entity) {
        entity.drawPosition(debugDrawn);
        debugBox.x += debugDrawn.x - entity.x();
        debugBox.y += debugDrawn.y - entity.y();
    }

    @Override
    public String toString() {
        compact();
        return "EntityCombat of " + world.name() + ": " + hitboxes.size() + " hitboxes, " + hurtboxes.size()
                + " hurtboxes";
    }

    // Boxes entering and leaving (their onAdded and onRemoved)

    void add(Hitbox hitbox) {
        removeTakenOut();
        hitbox.setCombat(this, nextRank++);
        InsertInOrder(hitboxes, hitbox, hitbox.rank());
    }

    // Unlisted at once (combat null), out of the list at the next compaction: one pass for a whole room emptied
    void remove(Hitbox hitbox) {
        hitbox.setCombat(null, 0);
        ++removedHitboxes;
    }

    void add(Hurtbox hurtbox) {
        removeTakenOut();
        hurtbox.setCombat(this, nextRank++);
        InsertInOrder(hurtboxes, hurtbox, hurtbox.rank());
    }

    void remove(Hurtbox hurtbox) {
        if (hurtbox.spatialHandle() >= 0) {
            spatial.remove(hurtbox.spatialHandle());
            hurtbox.setSpatialHandle(-1);
        }
        hurtbox.setCombat(null, 0);
        ++removedHurtboxes;
    }

    // The boxes taken out leave their lists; not during a resolution, whose loops skip them
    private void compact() {
        if (!resolving)
            removeTakenOut();
    }

    // In one pass each; always before an addition, so that a box taken out then added again is listed once
    private void removeTakenOut() {
        if (removedHitboxes > 0) {
            int kept = 0;
            for (int i = 0; i < hitboxes.size(); ++i) {
                Hitbox hitbox = hitboxes.get(i);
                if (hitbox.combat() == this)
                    hitboxes.set(kept++, hitbox);
            }
            for (int i = hitboxes.size() - 1; i >= kept; --i)
                hitboxes.remove(i);
            removedHitboxes = 0;
        }
        if (removedHurtboxes > 0) {
            int kept = 0;
            for (int i = 0; i < hurtboxes.size(); ++i) {
                Hurtbox hurtbox = hurtboxes.get(i);
                if (hurtbox.combat() == this)
                    hurtboxes.set(kept++, hurtbox);
            }
            for (int i = hurtboxes.size() - 1; i >= kept; --i)
                hurtboxes.remove(i);
            removedHurtboxes = 0;
        }
    }

    // After the boxes of the entities before it in the world (rare: an entity entering, a component added)
    private static <T extends EntityComponent> void InsertInOrder(ArrayList<T> list, T box, long rank) {
        long order = Order(box.entity());
        int index = list.size();
        while (index > 0) {
            T previous = list.get(index - 1);
            long previousOrder = Order(previous.entity());
            if (previousOrder < order || (previousOrder == order && RankOf(previous) < rank))
                break;
            --index;
        }
        list.add(index, box);
    }

    private static long RankOf(Object box) {
        return box instanceof Hitbox ? ((Hitbox) box).rank() : ((Hurtbox) box).rank();
    }

    private static long Order(Entity entity) {
        return EntitiesAccess.worldHits().order(entity);
    }

    // Resolution

    private void resolve(float seconds) {
        compact();
        if (hitboxes.isEmpty() && hurtboxes.isEmpty()) {
            simulatedTargets.clear();
            return;
        }
        if (resolving)
            throw new IllegalStateException("The combat of " + world.name() + " is already resolving");
        resolving = true;
        try {
            placeHurtboxes(seconds);
            deliverSimulated();
            if (!hitboxes.isEmpty()) {
                collect();
                deliver();
            }
        } finally {
            resolving = false;
            Arrays.fill(collectedHitboxes, 0, collected, null);
            Arrays.fill(collectedHurtboxes, 0, collected, null);
            collected = 0;
            candidates.clear();
        }
    }

    // The times of the hurtboxes of the active entities count down; the present boxes are listed at their place
    private void placeHurtboxes(float seconds) {
        if (spatial.cellSize() != world.cellSize())
            spatial.setCellSize(world.cellSize());
        for (int i = 0; i < hurtboxes.size(); ++i) {
            Hurtbox hurtbox = hurtboxes.get(i);
            if (hurtbox.combat() != this)
                continue;
            if (hurtbox.entity().isActive())
                hurtbox.countDown(seconds * hurtbox.entity().totalTimeScale());
            int handle = hurtbox.spatialHandle();
            if (hurtbox.box(hurtBox)) {
                if (handle < 0)
                    hurtbox.setSpatialHandle(spatial.add(hurtbox, hurtbox.rank(), hurtBox.x, hurtBox.y, hurtBox.z,
                            hurtBox.w));
                else
                    spatial.move(handle, hurtBox.x, hurtBox.y, hurtBox.z, hurtBox.w);
            } else if (handle >= 0) {
                spatial.remove(handle);
                hurtbox.setSpatialHandle(-1);
            }
        }
    }

    private void collect() {
        for (int i = 0; i < hitboxes.size(); ++i) {
            Hitbox hitbox = hitboxes.get(i);
            if (hitbox.combat() != this)
                continue;
            Entity attacker = hitbox.entity();
            if (!hitbox.isActive() || !attacker.isInWorld()) {
                hitbox.absent();
                continue;
            }
            // Out of the active area, the attacker keeps its activation: back, it doesn't hit again what it hit
            if (!attacker.isActive())
                continue;
            if (!hitbox.resolutionBox(hitBox))
                continue;
            hitbox.dropGone();
            candidates.clear();
            spatial.query(hitBox.x, hitBox.y, hitBox.x + hitBox.z, hitBox.y + hitBox.w, candidates);
            SortByWorldOrder(candidates);
            Entity lastTarget = null;
            for (int c = 0; c < candidates.size(); ++c) {
                Hurtbox hurtbox = candidates.get(c);
                Entity target = hurtbox.entity();
                // One hit per entity, through its first hurtbox that takes it
                if (target == lastTarget || !hurtbox.isEnabled() || !target.isInWorld())
                    continue;
                if (!hitbox.isRepeat() && hitbox.hasTouched(target))
                    continue;
                if (!filter.canHit(hitbox, hurtbox))
                    continue;
                lastTarget = target;
                hurtbox.box(hurtBox);
                keep(hitbox, hurtbox);
            }
        }
    }

    // Insertion sort by the order of the entities in the world, then by rank (few candidates, no allocation)
    private static void SortByWorldOrder(ArrayList<Hurtbox> list) {
        for (int i = 1; i < list.size(); ++i) {
            Hurtbox hurtbox = list.get(i);
            long order = Order(hurtbox.entity());
            int j = i;
            while (j > 0) {
                Hurtbox previous = list.get(j - 1);
                long previousOrder = Order(previous.entity());
                if (previousOrder < order || (previousOrder == order && previous.rank() < hurtbox.rank()))
                    break;
                list.set(j, previous);
                --j;
            }
            list.set(j, hurtbox);
        }
    }

    // A hit kept, with the center of the overlap of hitBox and hurtBox
    private void keep(Hitbox hitbox, Hurtbox hurtbox) {
        if (collected == collectedHitboxes.length) {
            int length = collected * 2;
            collectedHitboxes = Arrays.copyOf(collectedHitboxes, length);
            collectedHurtboxes = Arrays.copyOf(collectedHurtboxes, length);
            collectedContacts = Arrays.copyOf(collectedContacts, length * 2);
        }
        float left = Math.max(hitBox.x, hurtBox.x);
        float right = Math.min(hitBox.x + hitBox.z, hurtBox.x + hurtBox.z);
        float top = Math.max(hitBox.y, hurtBox.y);
        float bottom = Math.min(hitBox.y + hitBox.w, hurtBox.y + hurtBox.w);
        collectedHitboxes[collected] = hitbox;
        collectedHurtboxes[collected] = hurtbox;
        collectedContacts[collected * 2] = (left + right) * 0.5f;
        collectedContacts[collected * 2 + 1] = (top + bottom) * 0.5f;
        ++collected;
    }

    // The hits queued by simulateHit before this resolution, in their order, each on the first enabled hurtbox of its
    // target; those its callbacks queue wait for the next one
    private void deliverSimulated() {
        int count = simulatedTargets.size();
        if (count == 0)
            return;
        EntitiesAccess.IWorldHits hooks = EntitiesAccess.worldHits();
        try {
            for (int i = 0; i < count; ++i) {
                Entity target = simulatedTargets.get(i);
                Hurtbox hurtbox = hurtboxOf(target);
                if (hurtbox == null || !target.isInWorld())
                    continue;
                int at = i * SIMULATED_STRIDE;
                float directionX = simulatedValues[at + 1];
                float directionY = simulatedValues[at + 2];
                hit.set(null, target, null, hurtbox, simulatedValues[at], "", directionX, directionY);
                if (hurtbox.box(hurtBox))
                    hit.setContact(hurtBox.x + hurtBox.z * 0.5f, hurtBox.y + hurtBox.w * 0.5f);
                else
                    hit.setContact(target.centerX(), target.centerY());
                knockBack(simulatedValues[at + 3], simulatedValues[at + 4], simulatedValues[at + 5], hurtbox, target,
                        directionX, directionY);
                try {
                    hooks.deliverHit(target, hit, false);
                } finally {
                    hit.clear();
                }
            }
        } finally {
            int left = simulatedTargets.size() - count;
            if (left > 0)
                System.arraycopy(simulatedValues, count * SIMULATED_STRIDE, simulatedValues, 0,
                        left * SIMULATED_STRIDE);
            simulatedTargets.subList(0, count).clear();
        }
    }

    private void deliver() {
        EntitiesAccess.IWorldHits hooks = EntitiesAccess.worldHits();
        for (int i = 0; i < collected; ++i) {
            Hitbox hitbox = collectedHitboxes[i];
            Hurtbox hurtbox = collectedHurtboxes[i];
            Entity attacker = hitbox.entity();
            Entity target = hurtbox.entity();
            // Checked again: an earlier hit of this pass may have changed the world
            if (hitbox.combat() != this || hurtbox.combat() != this || !hitbox.isActive() || !hurtbox.isEnabled()
                    || !attacker.isInWorld() || !target.isInWorld())
                continue;
            if (!hitbox.isRepeat() && hitbox.hasTouched(target))
                continue;
            if (!filter.canHit(hitbox, hurtbox))
                continue;
            if (!hitbox.isRepeat())
                hitbox.touch(target, Order(target));

            float directionX;
            float directionY;
            if (hitbox.hasDirection()) {
                directionX = hitbox.resolutionDirectionX();
                directionY = hitbox.directionY();
            } else {
                directionX = target.centerX() >= attacker.centerX() ? 1 : -1;
                directionY = 0;
            }
            hit.set(attacker, target, hitbox, hurtbox, hitbox.damage(), hitbox.attack(), directionX, directionY);
            hit.setContact(collectedContacts[i * 2], collectedContacts[i * 2 + 1]);
            knockBack(hitbox.knockback(), hitbox.lift(), hitbox.knockbackTime(), hurtbox, target, directionX,
                    directionY);
            try {
                hooks.deliverHit(target, hit, false);
                if (attacker.isInWorld())
                    hooks.deliverHit(attacker, hit, true);
            } finally {
                hit.clear();
            }
        }
    }

    // The knockback of a hit, scaled by the hurtbox: set once on the body of the target, kept in the hit
    private void knockBack(float speed, float lift, float time, Hurtbox hurtbox, Entity target, float directionX,
                           float directionY) {
        float scale = hurtbox.knockbackScale();
        float knockbackX = 0;
        float knockbackY = 0;
        float knockbackTime = 0;
        if (scale > 0) {
            knockbackX = directionX * speed * scale;
            knockbackY = (directionY * speed - lift) * scale;
            knockbackTime = time * scale;
            if (speed != 0 || lift != 0) {
                ArcadeBodyComponent component = target.component(ArcadeBodyComponent.class);
                ArcadeBody body = component != null ? component.body() : null;
                if (body != null)
                    body.setVelocity(knockbackX, knockbackY);
            }
        }
        hit.setKnockback(knockbackX, knockbackY);
        hurtbox.received(directionX, directionY, knockbackTime);
    }
}
