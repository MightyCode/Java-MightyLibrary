package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Gives its entity a body of the arcade physics: created at the box of the entity when the entity enters its world
 * (or a body given, added back to its physics world), taken out of the physics world when the entity leaves. At each
 * update, before the hooks of the entity, the box of the body is copied into the entity: the game steps the physics
 * world ({@link ArcadeWorld2D#step()}) before {@link EntityWorld#update}, so the entity sees the result of the step.
 * The user data of the body is the entity.
 * <p>
 * While the body is out of the physics world (an object picked up: {@link ArcadeWorld2D#remove}), nothing is copied:
 * the entity can be carried ({@link Entity#attachTo}). An entity that leaves its world then comes back where it is.
 * <p>
 * By default the body is the box of the entity: its position and its size are copied. With an offset
 * ({@link #setOffset}), the body is a box of its own at that offset from the top left corner of the entity, which keeps
 * its size and follows the body minus the offset.
 * <p>
 * A kinematic body may have more boxes ({@link #addPart}: a door open in its middle, an arch): they move with it, and
 * enter and leave the physics world with it.
 */
public final class ArcadeBodyComponent extends EntityComponent {
    private final ArcadeWorld2D physics;
    private final EArcadeRole role;
    private ArcadeBody body;
    // In the physics world while the entity is in its world
    private boolean solid = true;
    // Entering its world, the entity takes the place of the body; not if it came out without it: it may have moved since
    private boolean bodyPlaces = true;
    // The body is a box of its own at this offset from the entity (units), or the box of the entity
    private boolean offset;
    private float offsetX;
    private float offsetY;
    // The more boxes of a kinematic body, attached to it
    private final List<ArcadeBody> parts = new ArrayList<>(0);
    private final List<ArcadeBody> partsView = Collections.unmodifiableList(parts);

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

    /**
     * Makes the body a box of its own at this offset from the top left corner of the entity (units): the entity
     * keeps its size and follows the body minus the offset. Set it before the entity enters its world.
     */
    public ArcadeBodyComponent setOffset(float offsetX, float offsetY) {
        offset = true;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        return this;
    }

    /**
     * Adds a box to a kinematic body: a kinematic body of the same physics world, which becomes a part of it where it
     * is now ({@link ArcadeBody#attachTo}; not to be detached) and is in the physics world when the body is. Its
     * settings (categories, one way) are its own; its user data is the entity. A part already added is kept as it is.
     * @throws IllegalStateException when the body is not made yet (created by the component when the entity enters
     *                               its world): give the component its body
     * @throws IllegalArgumentException when one of the two bodies is an actor, they are of two physics worlds, or the
     *                                  part is attached to another body
     */
    public ArcadeBodyComponent addPart(ArcadeBody part) {
        Objects.requireNonNull(part, "part");
        if (body == null)
            throw new IllegalStateException("A part is added to a body: give it to the ArcadeBodyComponent");
        if (part.role() != EArcadeRole.KINEMATIC || role != EArcadeRole.KINEMATIC)
            throw new IllegalArgumentException("Only a kinematic body has parts, kinematic too: " + part + " to "
                    + body);
        if (parts.contains(part))
            return this;
        if (part.attachedTo() != null && part.attachedTo() != body)
            throw new IllegalArgumentException(part + " is a part of " + part.attachedTo());
        part.attachTo(body);
        parts.add(part);
        if (entity() != null && entity().world() != null)
            joinPart(part, entity());
        return this;
    }

    /** The boxes added to the body ({@link #addPart}), without the body; a view, not modifiable. */
    public List<ArcadeBody> parts() {
        return partsView;
    }

    // In the physics world when the body is, for its entity
    private void joinPart(ArcadeBody part, Entity entity) {
        part.setUserData(entity);
        if (solid && !part.isInWorld())
            physics.add(part);
        else if (!solid)
            physics.remove(part);
    }

    /** The offset of the body from the entity, units; 0 for a body that is the box of the entity. */
    public float offsetX() {
        return offsetX;
    }

    /** The vertical offset of the body from the entity, units; see {@link #offsetX()}. */
    public float offsetY() {
        return offsetY;
    }

    /** The physics world of the body. */
    public ArcadeWorld2D physics() {
        return physics;
    }

    @Override
    protected void onAdded(Entity entity) {
        if (body == null) {
            float x = entity.x() + offsetX;
            float y = entity.y() + offsetY;
            body = role == EArcadeRole.ACTOR
                    ? physics.createActor(x, y, entity.width(), entity.height())
                    : physics.createKinematic(x, y, entity.width(), entity.height());
        } else if (!body.isInWorld() && solid) {
            if (!bodyPlaces)
                placeBody(entity);
            physics.add(body);
        }
        if (!solid && body.isInWorld())
            physics.remove(body);
        body.setUserData(entity);
        // A scale the game gave to the body alone is kept
        if (entity.totalTimeScale() != 1)
            scaleTime(entity.totalTimeScale());
        for (ArcadeBody part : parts)
            joinPart(part, entity);
        if (solid || bodyPlaces)
            copyBox();
    }

    @Override
    protected void update(float seconds) {
        if (body.isInWorld())
            copyBox();
    }

    /**
     * Takes the body out of the physics world (an open door that nothing hits any more, an object picked up) or puts
     * it back at the top left corner of the entity, which then follows the body again. Taken out, it leaves the entity
     * at its last place, unless the entity is carried ({@link Entity#attachTo}). Kept while the entity leaves its world
     * and comes back.
     */
    public ArcadeBodyComponent setSolid(boolean solid) {
        this.solid = solid;
        if (body == null || entity() == null || entity().world() == null)
            return this;
        if (solid && !body.isInWorld()) {
            placeBody(entity());
            physics.add(body);
        } else if (!solid && body.isInWorld()) {
            // The body may have moved since the last update of the entity, which follows it no more
            if (entity().carrier() == null)
                copyBox();
            physics.remove(body);
        }
        for (ArcadeBody part : parts)
            joinPart(part, entity());
        return this;
    }

    /** True unless {@link #setSolid} took the body out of the physics world. */
    public boolean isSolid() {
        return solid;
    }

    /** Copies the place of the body into the entity now (after a move of the body between two updates). */
    public void follow() {
        if (body != null && body.isInWorld() && entity() != null)
            copyBox();
    }

    // The time of the entity; its parts move with the body
    void scaleTime(float scale) {
        if (body != null)
            body.setTimeScale(scale);
    }

    // The drawn position of the entity by its body in the physics world; false without it (out unchanged)
    boolean drawPosition(Vector2f out) {
        if (body == null || !body.isInWorld())
            return false;
        body.drawPosition(out);
        if (offset)
            out.sub(offsetX, offsetY);
        return true;
    }

    // The same for its steady position
    boolean steadyPosition(Vector2f out) {
        if (body == null || !body.isInWorld())
            return false;
        body.steadyPosition(out);
        if (offset)
            out.sub(offsetX, offsetY);
        return true;
    }

    void resetInterpolation() {
        if (body != null)
            body.resetInterpolation();
    }

    private void placeBody(Entity entity) {
        body.setPosition(entity.x() + offsetX, entity.y() + offsetY);
    }

    private void copyBox() {
        if (offset)
            entity().setPosition(body.x() - offsetX, body.y() - offsetY);
        else
            entity().setBox(body.x(), body.y(), body.width(), body.height());
    }

    @Override
    protected void onRemoved() {
        bodyPlaces = body.isInWorld();
        physics.remove(body);
        for (ArcadeBody part : parts)
            physics.remove(part);
    }
}
