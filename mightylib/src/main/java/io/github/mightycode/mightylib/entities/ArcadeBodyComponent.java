package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;

import java.util.Objects;

/**
 * Gives its entity a body of the arcade physics: created at the box of the entity when the entity enters its world
 * (or a body given, added back to its physics world), taken out of the physics world when the entity leaves. At each
 * update, before the hooks of the entity, the box of the body is copied into the entity: the game steps the physics
 * world ({@link ArcadeWorld2D#step()}) before {@link EntityWorld#update}, so the entity sees the result of the step.
 * The user data of the body is the entity.
 * <p>
 * While the body is out of the physics world (an object picked up: {@link ArcadeWorld2D#remove}), nothing is copied:
 * the entity can be carried ({@link Entity#attachTo}).
 */
public final class ArcadeBodyComponent extends EntityComponent {
    private final ArcadeWorld2D physics;
    private final EArcadeRole role;
    private ArcadeBody body;
    // In the physics world while the entity is in its world
    private boolean solid = true;

    /**
     * A body of this role, created at the box of the entity when it enters its world (each side at least one pixel of
     * the physics).
     */
    public ArcadeBodyComponent(ArcadeWorld2D physics, EArcadeRole role) {
        this.physics = Objects.requireNonNull(physics, "physics");
        this.role = Objects.requireNonNull(role, "role");
    }

    /** A body made by the game (its settings chosen), added to its physics world if it is not there. */
    public ArcadeBodyComponent(ArcadeBody body) {
        this.body = Objects.requireNonNull(body, "body");
        this.physics = body.world();
        this.role = body.role();
    }

    /** The body, {@code null} until the entity enters a world when it is created by the component. */
    public ArcadeBody body() {
        return body;
    }

    /** The physics world of the body. */
    public ArcadeWorld2D physics() {
        return physics;
    }

    @Override
    protected void onAdded(Entity entity) {
        if (body == null) {
            body = role == EArcadeRole.ACTOR
                    ? physics.createActor(entity.x(), entity.y(), entity.width(), entity.height())
                    : physics.createKinematic(entity.x(), entity.y(), entity.width(), entity.height());
        } else if (!body.isInWorld() && solid) {
            physics.add(body);
        }
        if (!solid && body.isInWorld())
            physics.remove(body);
        body.setUserData(entity);
        copyBox();
    }

    @Override
    protected void update(float seconds) {
        if (body.isInWorld())
            copyBox();
    }

    /**
     * Takes the body out of the physics world (an open door that nothing hits any more, an object picked up) or puts
     * it back at the top left corner of the entity, which then follows the body again. Kept while the entity leaves
     * its world and comes back.
     */
    public ArcadeBodyComponent setSolid(boolean solid) {
        this.solid = solid;
        if (body == null || entity() == null || entity().world() == null)
            return this;
        if (solid && !body.isInWorld()) {
            body.setPosition(entity().x(), entity().y());
            physics.add(body);
        } else if (!solid && body.isInWorld()) {
            physics.remove(body);
        }
        return this;
    }

    /** True unless {@link #setSolid} took the body out of the physics world. */
    public boolean isSolid() {
        return solid;
    }

    private void copyBox() {
        entity().setBox(body.x(), body.y(), body.width(), body.height());
    }

    @Override
    protected void onRemoved() {
        physics.remove(body);
    }
}
