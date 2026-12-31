package io.github.mightycode.mightylib.entities.combat;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import io.github.mightycode.mightylib.utils.internal.Durations;
import org.joml.Vector4f;

/**
 * The box where its entity can be hit by a {@link Hitbox}: its categories (bits of {@code CollisionCategories}, the
 * names of the physics) say which hitboxes reach it. After each hit it receives it becomes invincible for
 * {@link #invincibleTime()} and keeps the time left of the knockback ({@link #knockbackRemaining()}); both count down
 * in the time of its world, only while its entity is active (stopped in a pause, a freeze, out of the active area).
 * <p>
 * The box is the one of its entity by default, fixed relative to its top left corner (units), or a named box of the
 * current frame of the first {@code AnimationComponent} of its entity ({@link #setFrameBox}). An entity may have
 * several: a hitbox hits it once, through the first one (in their order) that overlaps. A project may extend it
 * ({@link #box} computes the box). Resolved by the {@link EntityCombat} of the world.
 */
public class Hurtbox extends EntityComponent {
    private final BoxSource source = new BoxSource();
    private int categories = CollisionCategories.ACTOR_BIT;
    private float knockbackScale = 1;
    private float invincibleTime;
    private float invincibleRemaining;
    private float knockbackRemaining;
    private float lastDirectionX;
    private float lastDirectionY;
    private boolean enabled = true;

    // The combat it is listed in while its entity is in a world, its rank there and its handle in its index
    private EntityCombat combat;
    private long rank;
    private int spatialHandle = -1;

    /** A hurtbox of the box of its entity. */
    public Hurtbox() {}

    /** A hurtbox fixed relative to the top left corner of its entity (units, y downward). */
    public Hurtbox(float x, float y, float width, float height) {
        source.setFixed(x, y, width, height);
    }

    /**
     * Its box now, in units of the world (x, y of its top left corner, width, height). A subclass may compute another
     * one; called by the combat at each pass.
     *
     * @return false (out unchanged) when the box is absent now: nothing hits it
     */
    public boolean box(Vector4f out) {
        return source.read(entity(), out);
    }

    /**
     * Fixes the box relative to the top left corner of its entity (units).
     * @return this hurtbox
     */
    public final Hurtbox setBox(float x, float y, float width, float height) {
        source.setFixed(x, y, width, height);
        return this;
    }

    /**
     * Takes the box of its entity.
     * @return this hurtbox
     */
    public final Hurtbox setEntityBox() {
        source.setEntity();
        return this;
    }

    /**
     * Takes the box of this name of the current frame of the first {@code AnimationComponent} of its entity (the
     * boxes of a set of animations: {@code hurt}); absent, so never hit, while the frame has none.
     * @return this hurtbox
     */
    public final Hurtbox setFrameBox(String name) {
        source.setFrame(name);
        return this;
    }

    /** The name given to {@link #setFrameBox}, {@code null} for a box of the entity or a fixed one. */
    public final String frameBox() {
        return source.frameBox();
    }

    /** Its categories of collision (bits of {@code CollisionCategories}), {@code actor} by default. */
    public final int categories() {
        return categories;
    }

    /**
     * See {@link #categories()}: {@code categories.mask("enemy")}.
     * @return this hurtbox
     */
    public final Hurtbox setCategories(int categories) {
        this.categories = categories;
        return this;
    }

    /** The factor of the knockbacks it receives, 1 by default; 0: never moved. */
    public final float knockbackScale() {
        return knockbackScale;
    }

    /**
     * See {@link #knockbackScale()}.
     * @param scale at least 0
     * @return this hurtbox
     */
    public final Hurtbox setKnockbackScale(float scale) {
        if (!(scale >= 0) || !Float.isFinite(scale))
            throw new IllegalArgumentException("A finite knockback scale of at least 0 is expected: " + scale);
        knockbackScale = scale;
        return this;
    }

    /** The invincibility started by each hit received, seconds, 0 by default. */
    public final float invincibleTime() {
        return invincibleTime;
    }

    /**
     * See {@link #invincibleTime()}.
     * @param seconds at least 0
     * @return this hurtbox
     */
    public final Hurtbox setInvincibleTime(float seconds) {
        invincibleTime = CheckTime(seconds);
        return this;
    }

    /**
     * Makes it invincible for this time from now (a dash, a respawn), in place of the time left; 0 ends it.
     * @param seconds at least 0
     * @return this hurtbox
     */
    public final Hurtbox setInvincible(float seconds) {
        invincibleRemaining = CheckTime(seconds);
        return this;
    }

    /** True while it is invincible: {@link HitFilters#NOT_INVINCIBLE} lets no hit through. */
    public final boolean isInvincible() {
        return invincibleRemaining > 0;
    }

    /** The time left of its invincibility, seconds, 0 when it is not. */
    public final float invincibleRemaining() {
        return invincibleRemaining;
    }

    /**
     * The time left of the knockback received last, seconds (the time of the hitbox times the scale), 0 when none:
     * a controller that sets the velocity of the body waits for 0, the engine never drives the body after the hit.
     */
    public final float knockbackRemaining() {
        return knockbackRemaining;
    }

    /** The direction of the last hit received (length 1, or 0, 0 before any). */
    public final float lastHitDirectionX() {
        return lastDirectionX;
    }

    /** See {@link #lastHitDirectionX()}. */
    public final float lastHitDirectionY() {
        return lastDirectionY;
    }

    /** True while it can be hit, true by default. */
    public final boolean isEnabled() {
        return enabled;
    }

    /**
     * See {@link #isEnabled()}: a box out of the game for a moment (a dodge, a dead enemy) without its invincibility.
     * @return this hurtbox
     */
    public final Hurtbox setEnabled(boolean enabled) {
        this.enabled = enabled;
        return this;
    }

    /** Listed in the combat of the world of its entity; overriding it, call it. */
    @Override
    protected void onAdded(Entity entity) {
        entity.world().combat().add(this);
    }

    /** Taken out of the combat of its world; overriding it, call it. */
    @Override
    protected void onRemoved() {
        if (combat != null)
            combat.remove(this);
    }

    @Override
    public String toString() {
        return super.toString() + "(" + source.describe() + (enabled ? "" : ", disabled") + ")";
    }

    private static float CheckTime(float seconds) {
        if (!(seconds >= 0) || !Float.isFinite(seconds))
            throw new IllegalArgumentException("A finite time of at least 0 is expected: " + seconds);
        return seconds;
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

    final void copyLastHit(Hurtbox previous) {
        invincibleRemaining = previous.invincibleRemaining;
        knockbackRemaining = previous.knockbackRemaining;
        lastDirectionX = previous.lastDirectionX;
        lastDirectionY = previous.lastDirectionY;
    }

    final void setFrames(BoxSource.IFrames frames) {
        source.setFrames(frames);
    }

    final int spatialHandle() {
        return spatialHandle;
    }

    final void setSpatialHandle(int handle) {
        spatialHandle = handle;
    }

    // The times count down while its entity is active
    final void countDown(float seconds) {
        if (invincibleRemaining > 0)
            invincibleRemaining = Left(invincibleRemaining - seconds);
        if (knockbackRemaining > 0)
            knockbackRemaining = Left(knockbackRemaining - seconds);
    }

    private static float Left(float seconds) {
        return Durations.IsOver(seconds) ? 0 : seconds;
    }

    // A hit received: its knockback (time already scaled) and its invincibility, never shortened
    final void received(float directionX, float directionY, float knockbackTime) {
        lastDirectionX = directionX;
        lastDirectionY = directionY;
        if (knockbackTime > 0)
            knockbackRemaining = knockbackTime;
        if (invincibleTime > invincibleRemaining)
            invincibleRemaining = invincibleTime;
    }
}
