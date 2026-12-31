package io.github.mightycode.mightylib.entities.combat;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.internal.EntitiesAccess;
import org.joml.Vector4f;

import java.util.Arrays;
import java.util.Objects;

/**
 * The box of an attack of its entity: while active, it hits the {@link Hurtbox}es it overlaps whose categories its
 * mask names, each entity <b>once per activation</b> (the list of the entities hit is emptied when the box appears:
 * {@link #activate()} after a {@link #deactivate()}, the box present again after an absence, a clip launched for a box
 * of the frames), or again as soon as it can with {@link #setRepeat} (damage on contact: the invincibility of the
 * target spaces the hits). Active from its addition: a box always there (spikes, damage on contact, a projectile), or
 * activated by the game for each attack.
 * <p>
 * The box is the one of its entity by default, fixed relative to the top left corner of its entity (units), or a named
 * box of the current frame of the first {@code AnimationComponent} of its entity ({@link #setFrameBox}: present while
 * the frame has it, its direction flipped with the frames). A project may extend it ({@link #box} computes the box).
 * Resolved by the {@link EntityCombat} of the world.
 */
public class Hitbox extends EntityComponent {
    // Every category: a hitbox hits any hurtbox by default
    private static final int ALL = ~0;

    private final BoxSource source = new BoxSource();
    private int mask = ALL;
    private float damage = 1;
    private String attack = "";
    private float directionX;
    private float directionY;
    private float knockback;
    private float lift;
    private float knockbackTime;
    private boolean repeat;
    private boolean active = true;
    // Its box was present at the last resolution: one that appears starts a new activation
    private boolean present;

    // The entities hit during this activation, in their order, with their rank in their world then (arrays reused):
    // an entity that left and came back has another rank
    private Entity[] touched = new Entity[4];
    private long[] touchedOrders = new long[4];
    private int touchedCount;
    // The combat it is listed in while its entity is in a world, and its rank there
    private EntityCombat combat;
    private long rank;

    /** A hitbox of the box of its entity. */
    public Hitbox() {}

    /** A hitbox fixed relative to the top left corner of its entity (units, y downward). */
    public Hitbox(float x, float y, float width, float height) {
        source.setFixed(x, y, width, height);
    }

    /**
     * Its box now, in units of the world (x, y of its top left corner, width, height). A subclass may compute another
     * one (a box read from the settings of the game); called by the combat at each pass while the box is active.
     *
     * @return false (out unchanged) when the box is absent now: it hits nothing
     */
    public boolean box(Vector4f out) {
        return source.read(entity(), out);
    }

    /**
     * Fixes the box relative to the top left corner of its entity (units).
     * @return this hitbox
     */
    public final Hitbox setBox(float x, float y, float width, float height) {
        source.setFixed(x, y, width, height);
        return this;
    }

    /**
     * Takes the box of its entity.
     * @return this hitbox
     */
    public final Hitbox setEntityBox() {
        source.setEntity();
        return this;
    }

    /**
     * Takes the box of this name of the current frame of the first {@code AnimationComponent} of its entity (the
     * boxes of a set of animations: {@code hit}); absent while the frame has none. A box that appears, or a clip
     * launched (another one, or the same one again), starts a new activation; a given direction is flipped with the
     * frames.
     * @return this hitbox
     */
    public final Hitbox setFrameBox(String name) {
        source.setFrame(name);
        return this;
    }

    /** The name given to {@link #setFrameBox}, {@code null} for a box of the entity or a fixed one. */
    public final String frameBox() {
        return source.frameBox();
    }

    /** The categories of collision it hits (bits of {@code CollisionCategories}), every one by default. */
    public final int mask() {
        return mask;
    }

    /**
     * See {@link #mask()}: {@code categories.mask("enemy", "lever")}.
     * @return this hitbox
     */
    public final Hitbox setMask(int mask) {
        this.mask = mask;
        return this;
    }

    /** The damage of its hits, 1 by default: a number whose meaning the game gives. */
    public final float damage() {
        return damage;
    }

    /**
     * See {@link #damage()}.
     * @return this hitbox
     */
    public final Hitbox setDamage(float damage) {
        if (!Float.isFinite(damage))
            throw new IllegalArgumentException("A finite damage is expected: " + damage);
        this.damage = damage;
        return this;
    }

    /** The interned name of its attack ({@code light}, {@code heavy}), empty by default. */
    public final String attack() {
        return attack;
    }

    /**
     * See {@link #attack()}.
     * @return this hitbox
     */
    public final Hitbox setAttack(String attack) {
        this.attack = Objects.requireNonNull(attack, "attack").intern();
        return this;
    }

    /** True when a direction is given ({@link #setDirection}); else the hits go away from the attacker. */
    public final boolean hasDirection() {
        return directionX != 0 || directionY != 0;
    }

    /** The direction of its hits, of length 1, or 0, 0 when none is given. */
    public final float directionX() {
        return directionX;
    }

    /** See {@link #directionX()}. */
    public final float directionY() {
        return directionY;
    }

    /**
     * The direction of its hits (y downward), made of length 1; 0, 0: none, the hits go toward the side of the target
     * from the center of the attacker.
     * @return this hitbox
     */
    public final Hitbox setDirection(float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y))
            throw new IllegalArgumentException("A finite direction is expected: " + x + ", " + y);
        float length = (float) Math.sqrt(x * x + y * y);
        if (length == 0) {
            directionX = 0;
            directionY = 0;
        } else {
            directionX = x / length;
            directionY = y / length;
        }
        return this;
    }

    /** The speed of the knockback along the direction of the hit, units per second, 0 by default. */
    public final float knockback() {
        return knockback;
    }

    /** The speed given upward by the knockback, units per second, 0 by default. */
    public final float lift() {
        return lift;
    }

    /** How long the target is under the knockback ({@link Hurtbox#knockbackRemaining}), seconds, 0 by default. */
    public final float knockbackTime() {
        return knockbackTime;
    }

    /**
     * The knockback of its hits, times the scale of the hurtbox hit; set once on the body of the target, which the
     * engine does not drive after.
     *
     * @param speed speed along the direction of the hit, units per second
     * @param lift  speed upward, units per second
     * @param time  how long the target is under the knockback, seconds, at least 0
     * @return this hitbox
     */
    public final Hitbox setKnockback(float speed, float lift, float time) {
        if (!Float.isFinite(speed) || !Float.isFinite(lift) || !(time >= 0) || !Float.isFinite(time))
            throw new IllegalArgumentException("A finite knockback and a time of at least 0 are expected: " + speed
                    + ", " + lift + ", " + time);
        this.knockback = speed;
        this.lift = lift;
        this.knockbackTime = time;
        return this;
    }

    /** True when it hits an entity again as soon as the filter lets it (damage on contact), false by default. */
    public final boolean isRepeat() {
        return repeat;
    }

    /**
     * See {@link #isRepeat()}.
     * @return this hitbox
     */
    public final Hitbox setRepeat(boolean repeat) {
        this.repeat = repeat;
        return this;
    }

    /** True while it hits, from its addition by default. */
    public final boolean isActive() {
        return active;
    }

    /**
     * Activates the box; when it was inactive, a new activation starts: the entities it hit may be hit again.
     * Nothing for a box already active (deactivate it first to strike again).
     * @return this hitbox
     */
    public final Hitbox activate() {
        if (!active) {
            active = true;
            clearTouched();
        }
        return this;
    }

    /**
     * Deactivates the box: it hits nothing until {@link #activate()}.
     * @return this hitbox
     */
    public final Hitbox deactivate() {
        active = false;
        return this;
    }

    /** The number of entities hit during this activation (none with {@link #setRepeat}). */
    public final int touchedCount() {
        return touchedCount;
    }

    /** True when the entity was hit during this activation. */
    public final boolean hasTouched(Entity entity) {
        for (int i = 0; i < touchedCount; ++i) {
            if (touched[i] == entity)
                return true;
        }
        return false;
    }

    /** Listed in the combat of the world of its entity; overriding it, call it. */
    @Override
    protected void onAdded(Entity entity) {
        clearTouched();
        present = false;
        entity.world().combat().add(this);
    }

    /** Taken out of the combat of its world; overriding it, call it. */
    @Override
    protected void onRemoved() {
        if (combat != null)
            combat.remove(this);
        clearTouched();
    }

    @Override
    public String toString() {
        return super.toString() + "(" + source.describe() + (active ? "" : ", inactive") + ")";
    }

    // Package access for EntityCombat

    final EntityCombat combat() {
        return combat;
    }

    final void setCombat(EntityCombat combat, long rank) {
        this.combat = combat;
        this.rank = rank;
    }

    final long rank() {
        return rank;
    }

    final void copyBox(Hitbox previous) {
        source.copyBox(previous.source);
    }

    final void setFrames(BoxSource.IFrames frames) {
        source.setFrames(frames);
    }

    // Its box for the resolution: a box that appears, or a clip launched, empties the list of the entities hit
    final boolean resolutionBox(Vector4f out) {
        boolean launched = source.clipLaunched(entity());
        boolean read = box(out);
        if (read && (!present || launched))
            clearTouched();
        present = read;
        return read;
    }

    // Not read at the last resolution (inactive, or its entity out of its world); the entities hit that are gone are
    // forgotten, not kept until the next activation
    final void absent() {
        present = false;
        if (touchedCount > 0)
            dropGone();
    }

    // Its direction now: flipped with the frames for a box of the frames
    final float resolutionDirectionX() {
        return source.flipX(entity()) ? -directionX : directionX;
    }

    final void touch(Entity entity, long order) {
        if (touchedCount == touched.length) {
            touched = Arrays.copyOf(touched, touchedCount * 2);
            touchedOrders = Arrays.copyOf(touchedOrders, touchedCount * 2);
        }
        touchedOrders[touchedCount] = order;
        touched[touchedCount++] = entity;
    }

    // Forgets the entities that left their world, even those back since (another rank): they come back as new ones
    final void dropGone() {
        int kept = 0;
        for (int i = 0; i < touchedCount; ++i) {
            Entity entity = touched[i];
            if (entity.world() != null && EntitiesAccess.worldHits().order(entity) == touchedOrders[i]) {
                touchedOrders[kept] = touchedOrders[i];
                touched[kept++] = entity;
            }
        }
        Arrays.fill(touched, kept, touchedCount, null);
        touchedCount = kept;
    }

    final void clearTouched() {
        Arrays.fill(touched, 0, touchedCount, null);
        touchedCount = 0;
    }
}
