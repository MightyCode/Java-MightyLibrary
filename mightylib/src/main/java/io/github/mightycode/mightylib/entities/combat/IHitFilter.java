package io.github.mightycode.mightylib.entities.combat;

import java.util.Objects;

/**
 * Says whether a hitbox may hit a hurtbox, for {@link EntityCombat#setFilter}: asked when a hit is collected and
 * again right before it is delivered (an earlier hit of the same pass may have made the target invincible). Called on
 * the thread of the world; must not change the world.
 */
@FunctionalInterface
public interface IHitFilter {
    /**
     * @param hitbox  the hitbox of the attacker, in an active entity
     * @param hurtbox the hurtbox of the target, enabled, overlapping the hitbox
     * @return true when the hit happens
     */
    boolean canHit(Hitbox hitbox, Hurtbox hurtbox);

    /** A filter that lets a hit through when this one and the other both do (this one asked first). */
    default IHitFilter and(IHitFilter other) {
        Objects.requireNonNull(other, "other");
        return (hitbox, hurtbox) -> canHit(hitbox, hurtbox) && other.canHit(hitbox, hurtbox);
    }
}
