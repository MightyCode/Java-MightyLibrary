package io.github.mightycode.mightylib.entities.combat;

import io.github.mightycode.mightylib.entities.Entity;

/**
 * The filters of hits of the engine, to compose with {@link IHitFilter#and}: a game that adds its own rule (no hit
 * through walls, teams) keeps {@link #DEFAULT} before it.
 */
public final class HitFilters {
    /** The mask of the hitbox shares a bit with the categories of the hurtbox (the names of the physics). */
    public static final IHitFilter CATEGORIES = (hitbox, hurtbox) -> (hitbox.mask() & hurtbox.categories()) != 0;

    /** Neither the attacker itself, nor an entity that carries it, nor one it carries ({@code Entity.attachTo}). */
    public static final IHitFilter NOT_ATTACHED = (hitbox, hurtbox) -> !Attached(hitbox.entity(), hurtbox.entity());

    /** The hurtbox is not invincible. */
    public static final IHitFilter NOT_INVINCIBLE = (hitbox, hurtbox) -> !hurtbox.isInvincible();

    /** The filter of a combat by default: {@link #CATEGORIES}, {@link #NOT_ATTACHED} and {@link #NOT_INVINCIBLE}. */
    public static final IHitFilter DEFAULT = CATEGORIES.and(NOT_ATTACHED).and(NOT_INVINCIBLE);

    private HitFilters() {}

    /** True when the two entities are the same, or one carries the other (directly or through carried entities). */
    public static boolean Attached(Entity a, Entity b) {
        if (a == b)
            return true;
        for (Entity carrier = a.carrier(); carrier != null; carrier = carrier.carrier()) {
            if (carrier == b)
                return true;
        }
        for (Entity carrier = b.carrier(); carrier != null; carrier = carrier.carrier()) {
            if (carrier == a)
                return true;
        }
        return false;
    }
}
