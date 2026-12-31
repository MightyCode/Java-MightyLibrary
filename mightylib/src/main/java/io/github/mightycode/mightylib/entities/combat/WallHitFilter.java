package io.github.mightycode.mightylib.entities.combat;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import org.joml.Vector4f;

import java.util.Objects;

// HitFilters.NotThroughSolids: no solid between the center of the attacker and the point of contact. The contact and
// not the center of the target: a large target half behind a wall is hit where it comes out of it
final class WallHitFilter implements IHitFilter {
    private final ArcadeWorld2D physics;
    // Reused: a filter is asked on the thread of its world
    private final Vector4f hitBox = new Vector4f();
    private final Vector4f hurtBox = new Vector4f();

    WallHitFilter(ArcadeWorld2D physics) {
        this.physics = Objects.requireNonNull(physics, "physics");
    }

    @Override
    public boolean canHit(Hitbox hitbox, Hurtbox hurtbox) {
        // Asked again at the delivery, where an earlier hit may have moved a box away: judged when it was collected
        if (!hitbox.box(hitBox) || !hurtbox.box(hurtBox))
            return true;
        float left = Math.max(hitBox.x, hurtBox.x);
        float right = Math.min(hitBox.x + hitBox.z, hurtBox.x + hurtBox.z);
        float top = Math.max(hitBox.y, hurtBox.y);
        float bottom = Math.min(hitBox.y + hitBox.w, hurtBox.y + hurtBox.w);
        if (left > right || top > bottom)
            return true;

        Entity attacker = hitbox.entity();
        return !physics.crossesSolid(attacker.centerX(), attacker.centerY(), (left + right) * 0.5f,
                (top + bottom) * 0.5f, CollisionCategories.ALL_BITS);
    }
}
