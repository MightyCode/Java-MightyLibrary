package io.github.mightycode.mightylib.entities.combat;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.combat.internal.CombatAccess;
import io.github.mightycode.mightylib.entities.internal.EntitiesAccess;
import io.github.mightycode.mightylib.entities.internal.EntitySpatialHash;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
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
    private final EntityWorld world;
    private final ArrayList<Hitbox> hitboxes = new ArrayList<>();
    private final List<Hitbox> hitboxesView = Collections.unmodifiableList(hitboxes);
    private final ArrayList<Hurtbox> hurtboxes = new ArrayList<>();
    private final List<Hurtbox> hurtboxesView = Collections.unmodifiableList(hurtboxes);
    // The hurtboxes whose box is present, by their rank
    private final EntitySpatialHash<Hurtbox> spatial;
    private IHitFilter filter = HitFilters.DEFAULT;
    private long nextRank;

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
        });
    }

    private EntityCombat(EntityWorld world) {
        this.world = world;
        spatial = new EntitySpatialHash<>(world.cellSize());
    }

    /** The world of the combat. */
    public EntityWorld world() {
        return world;
    }

    /** The hitboxes of the entities of the world, in the order of the world, read-only. */
    public List<Hitbox> hitboxes() {
        return hitboxesView;
    }

    /** The hurtboxes of the entities of the world, in the order of the world, read-only. */
    public List<Hurtbox> hurtboxes() {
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

    @Override
    public String toString() {
        return "EntityCombat of " + world.name() + ": " + hitboxes.size() + " hitboxes, " + hurtboxes.size()
                + " hurtboxes";
    }

    // Boxes entering and leaving (their onAdded and onRemoved)

    void add(Hitbox hitbox) {
        hitbox.setCombat(this, nextRank++);
        InsertInOrder(hitboxes, hitbox, hitbox.rank());
    }

    void remove(Hitbox hitbox) {
        hitboxes.remove(hitbox);
        hitbox.setCombat(null, 0);
    }

    void add(Hurtbox hurtbox) {
        hurtbox.setCombat(this, nextRank++);
        InsertInOrder(hurtboxes, hurtbox, hurtbox.rank());
    }

    void remove(Hurtbox hurtbox) {
        hurtboxes.remove(hurtbox);
        if (hurtbox.spatialHandle() >= 0) {
            spatial.remove(hurtbox.spatialHandle());
            hurtbox.setSpatialHandle(-1);
        }
        hurtbox.setCombat(null, 0);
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
        if (hitboxes.isEmpty() && hurtboxes.isEmpty())
            return;
        if (resolving)
            throw new IllegalStateException("The combat of " + world.name() + " is already resolving");
        resolving = true;
        try {
            placeHurtboxes(seconds);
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
            if (hurtbox.entity().isActive())
                hurtbox.countDown(seconds);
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
            Entity attacker = hitbox.entity();
            if (!hitbox.isActive() || !attacker.isInWorld() || !attacker.isActive()) {
                hitbox.absent();
                continue;
            }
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
                hitbox.touch(target);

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
