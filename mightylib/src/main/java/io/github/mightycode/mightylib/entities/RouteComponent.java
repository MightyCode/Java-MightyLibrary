package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeRouteMover;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.physics.route.ERouteMode;
import io.github.mightycode.mightylib.physics.route.Route;
import io.github.mightycode.mightylib.physics.route.RouteFollower;

import java.util.Locale;
import java.util.Objects;

/**
 * Moves its entity along a {@link Route}, in units of the world. An entity with a kinematic body
 * ({@link ArcadeBodyComponent} of role {@link EArcadeRole#KINEMATIC}) moves by its body before each step of the
 * physics ({@link ArcadeRouteMover}: what stands on it follows, it stops with the clock of the physics); any other
 * entity (a saw, a decor) moves in its {@link #update}, at the time of the world of entities. The body is chosen when
 * the entity awakes; with a solid body of another role the entity follows that body and its route waits (WARNING).
 * <p>
 * Its anchor, a fraction of the box of the entity (its center by default), is the point put on the route. When the
 * entity enters its world it is put on the position of the route (its start point, or the state restored) and starts
 * unless {@link #setAutoStart} said no. The points reached are told to its listener during the update of the entity,
 * never during the step of the physics. A carried entity ({@link Entity#attachTo}) follows its carrier: its route
 * waits.
 */
public final class RouteComponent extends EntityComponent {
    private final RouteFollower follower;
    private float anchorX = 0.5f;
    private float anchorY = 0.5f;
    private boolean autoStart = true;
    // A state given before the entity entered its world: the start does not override it
    private boolean restored;
    private IRouteListener listener;

    // While the entity is in its world with a kinematic body: the mover of the body
    private ArcadeRouteMover mover;
    // While the entity is in its world with a solid body of another role: it follows that body, not the route
    private boolean heldByBody;

    /** A component on a new follower of the route, on its first point, at 1 unit per second. */
    public RouteComponent(Route route) {
        follower = new RouteFollower(Objects.requireNonNull(route, "route"));
    }

    /** The route followed. */
    public Route route() {
        return follower.route();
    }

    /** The follower: its settings and its state, read and set there as well as here. */
    public RouteFollower follower() {
        return follower;
    }

    /**
     * The point of the entity put on the route, as a fraction of its box from its top left corner: (0.5, 0.5) its
     * center (default), (0.5, 0) the middle of its top (a platform). Set it before the entity enters its world.
     */
    public RouteComponent setAnchor(float fractionX, float fractionY) {
        if (!Float.isFinite(fractionX) || !Float.isFinite(fractionY))
            throw new IllegalArgumentException("Anchor not finite: " + fractionX + ", " + fractionY);
        anchorX = fractionX;
        anchorY = fractionY;
        ArcadeBodyComponent bodyComponent = mover == null ? null : entity().component(ArcadeBodyComponent.class);
        if (bodyComponent != null)
            anchorBody(bodyComponent);
        return this;
    }

    // The anchor is a point of the entity, the mover wants it as a fraction of its body, which may be a box of its own
    // (ArcadeBodyComponent.setOffset): outside of 0..1 then when the point is out of the body
    private void anchorBody(ArcadeBodyComponent component) {
        ArcadeBody body = component.body();
        mover.setAnchor((anchorX * entity().width() - component.offsetX()) / body.width(),
                (anchorY * entity().height() - component.offsetY()) / body.height());
    }

    /** X of the anchor, as a fraction of the width of the entity. */
    public float anchorX() {
        return anchorX;
    }

    /** Y of the anchor, as a fraction of the height of the entity. */
    public float anchorY() {
        return anchorY;
    }

    /** Speed in units per second; see {@link RouteFollower#setSpeed}. */
    public RouteComponent setSpeed(float unitsPerSecond) {
        follower.setSpeed(unitsPerSecond);
        return this;
    }

    /** Duration of a whole way in seconds, which gives the speed; see {@link RouteFollower#setDuration}. */
    public RouteComponent setDuration(float seconds) {
        follower.setDuration(seconds);
        return this;
    }

    /** Pause at each point, in seconds; see {@link RouteFollower#setWait}. */
    public RouteComponent setWait(float seconds) {
        follower.setWait(seconds);
        return this;
    }

    /** Acceleration and braking at the stops, units per second squared; see {@link RouteFollower#setAcceleration}. */
    public RouteComponent setAcceleration(float unitsPerSecondSquared) {
        follower.setAcceleration(unitsPerSecondSquared);
        return this;
    }

    /** What it does at the end, {@code null} for the default of the route; see {@link RouteFollower#setMode}. */
    public RouteComponent setMode(ERouteMode mode) {
        follower.setMode(mode);
        return this;
    }

    /** The point it starts from (from 0), where the entity is put when it enters its world. */
    public RouteComponent setStartPoint(int index) {
        follower.setStartPoint(index);
        restored = false;
        place();
        return this;
    }

    /** Whether it starts when its entity enters its world (true by default). */
    public RouteComponent setAutoStart(boolean value) {
        autoStart = value;
        return this;
    }

    /** Whether it starts when its entity enters its world. */
    public boolean isAutoStart() {
        return autoStart;
    }

    /** Called with each point reached, during the update of the entity; {@code null} for none. */
    public RouteComponent setListener(IRouteListener value) {
        listener = value;
        return this;
    }

    /** Starts or goes on moving; see {@link RouteFollower#start()}. */
    public void start() {
        follower.start();
    }

    /** Stops, after braking with an acceleration; see {@link RouteFollower#stop()}. */
    public void stop() {
        follower.stop();
    }

    /** Whether the entity moves or pauses at a point. */
    public boolean isRunning() {
        return follower.isRunning();
    }

    /** Way along the route: +1 forward, -1 backward (to turn the image of the entity). */
    public int direction() {
        return follower.direction();
    }

    /**
     * Distance from the first point along the route, in units: with {@link #isRunning()}, {@link #direction()} and
     * {@link #waitLeft()}, the state to save.
     */
    public float progress() {
        return follower.progress();
    }

    /** The time left of the pause going on at a point, in seconds; 0 without pause. */
    public float waitLeft() {
        return follower.waitLeft();
    }

    /** The last point reached or passed, from 0. */
    public int lastPoint() {
        return follower.lastPoint();
    }

    /**
     * Restores a saved state and puts the entity there (a teleport); before the entity enters its world, the start of
     * {@link #setAutoStart} does not override it. Without a pause going on.
     */
    public void restore(boolean running, int direction, float progress) {
        restore(running, direction, progress, 0);
    }

    /**
     * As {@link #restore(boolean, int, float)}, with the pause going on ({@link #waitLeft()}, seconds): the entity
     * leaves its point after the time it had left.
     */
    public void restore(boolean running, int direction, float progress, float waitLeft) {
        follower.restore(running, direction, progress, waitLeft);
        restored = true;
        place();
    }

    /** Whether the entity moves by a kinematic body (while it is in its world). */
    public boolean movesByBody() {
        return mover != null;
    }

    @Override
    protected void onAwake() {
        ArcadeBodyComponent bodyComponent = entity().component(ArcadeBodyComponent.class);
        ArcadeBody body = bodyComponent == null ? null : bodyComponent.body();
        if (body != null && body.role() == EArcadeRole.KINEMATIC && bodyComponent.isSolid()) {
            mover = new ArcadeRouteMover(body, follower);
            anchorBody(bodyComponent);
            mover.attach();
        } else if (body != null && bodyComponent.isSolid()) {
            // The entity follows its body: the route would draw it away from it
            heldByBody = true;
            Logger.Warn(Logger.CATEGORY_ENTITIES, "Entity \"" + entity().name() + "\": a route moves a kinematic body,"
                    + " not a body " + body.role() + "; its route waits");
            return;
        }
        place();
        if (autoStart && !restored)
            follower.start();
        restored = false;
    }

    @Override
    protected void update(float seconds) {
        if (mover != null) {
            for (int i = 0; i < mover.reachedCount(); ++i)
                tell(mover.reached(i));
            mover.clearReached();
            return;
        }
        Entity entity = entity();
        if (heldByBody || entity.carrier() != null)
            return;
        follower.advance(seconds);
        entity.setPosition(follower.x() - anchorX * entity.width(), follower.y() - anchorY * entity.height());
        // Told after the move: the listener reads the entity at the point
        for (int i = 0; i < follower.reachedCount(); ++i)
            tell(follower.reached(i));
    }

    @Override
    protected void onRemoved() {
        heldByBody = false;
        if (mover != null) {
            mover.detach();
            mover = null;
        }
    }

    // The entity on the position of the follower at once
    private void place() {
        Entity entity = entity();
        if (entity == null || entity.world() == null || heldByBody)
            return;
        if (mover != null) {
            mover.place();
            ArcadeBodyComponent bodyComponent = entity.component(ArcadeBodyComponent.class);
            if (bodyComponent != null)
                bodyComponent.follow();
        } else if (entity.carrier() == null) {
            entity.setPosition(follower.x() - anchorX * entity.width(), follower.y() - anchorY * entity.height());
        }
        entity.resetInterpolation();
    }

    private void tell(int point) {
        if (listener != null)
            listener.onRoutePoint(entity(), point);
    }

    /** The state of the route, for the command {@code entities info}. */
    @Override
    public String toString() {
        return String.format(Locale.ROOT, "%s(%s, direction %d, progress %.2f / %.2f, point %d%s)",
                super.toString(), follower.isRunning() ? "running" : "stopped", follower.direction(),
                follower.progress(), follower.route().length(), follower.lastPoint(),
                mover != null ? ", by its body" : "");
    }
}
