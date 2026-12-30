package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.physics.route.Route;
import io.github.mightycode.mightylib.physics.route.RouteFollower;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.Arrays;

/**
 * Moves a kinematic solid of an {@link ArcadeWorld2D} along a {@link Route}: before each step of the world it advances
 * its {@link RouteFollower} by the step and asks the body to go there ({@link ArcadeBody#moveTo}), so the actors it
 * carries follow it, and it stops with the clock of the physics. The point of the body put on the route is its anchor,
 * a fraction of its box (its center by default). On the thread of the steps of its world.
 */
public final class ArcadeRouteMover implements IArcadeStepListener {
    // Points reached kept until read: the oldest are kept past it
    private static final int MAX_REACHED = 256;

    private final ArcadeBody body;
    private final RouteFollower follower;
    private float anchorX = 0.5f;
    private float anchorY = 0.5f;
    private boolean attached;

    private int[] reached = new int[8];
    private int reachedCount;

    /** A mover of the body along a new follower of the route (stopped on its first point). */
    public ArcadeRouteMover(ArcadeBody body, Route route) {
        this(body, new RouteFollower(route));
    }

    /** A mover of the body by the follower, which it advances from now on (the game reads and sets it there). */
    public ArcadeRouteMover(ArcadeBody body, RouteFollower follower) {
        if (body == null || follower == null)
            throw new IllegalArgumentException("A route mover needs a body and a follower");
        this.body = body;
        this.follower = follower;
    }

    /** The body moved. */
    public ArcadeBody body() {
        return body;
    }

    /** The follower of the route: its speed, its mode, start and stop, its state. */
    public RouteFollower follower() {
        return follower;
    }

    /**
     * The point of the body put on the route, as a fraction of its box from its top left corner: (0.5, 0.5) its center
     * (default), (0.5, 0) the middle of its top (a platform whose top follows the route).
     */
    public ArcadeRouteMover setAnchor(float fractionX, float fractionY) {
        if (!Float.isFinite(fractionX) || !Float.isFinite(fractionY))
            throw new IllegalArgumentException("Anchor not finite: " + fractionX + ", " + fractionY);
        anchorX = fractionX;
        anchorY = fractionY;
        return this;
    }

    /** X of the anchor, as a fraction of the width of the body. */
    public float anchorX() {
        return anchorX;
    }

    /** Y of the anchor, as a fraction of the height of the body. */
    public float anchorY() {
        return anchorY;
    }

    /**
     * Puts the body on the position of the follower (a teleport, the start of the route) and moves it before each step
     * of its world from now on.
     *
     * @return false, with an error logged, for a body that is not a kinematic solid (an actor is moved by the
     * physics); true otherwise, also when it was already attached
     */
    public boolean attach() {
        if (body.role() != EArcadeRole.KINEMATIC) {
            Logger.Error(Logger.CATEGORY_ENGINE, "A route moves a kinematic solid, not " + body);
            return false;
        }
        place();
        body.world().addStepListener(this);
        attached = true;
        return true;
    }

    /** No longer moves the body; it stays where it is. */
    public void detach() {
        body.world().removeStepListener(this);
        attached = false;
    }

    /** Whether {@link #attach()} was called and not {@link #detach()}. */
    public boolean isAttached() {
        return attached;
    }

    /** Puts the body on the position of the follower at once (a teleport, after a state restored). */
    public void place() {
        body.setPosition(follower.x() - anchorX * body.width(), follower.y() - anchorY * body.height());
    }

    /**
     * Number of points reached since the last {@link #clearReached()}, over the steps run since. Only the first 256
     * are kept: a game that reads them clears them after each read, or the later ones are lost.
     */
    public int reachedCount() {
        return reachedCount;
    }

    /** The {@code i}-th point reached (from 0) since the last {@link #clearReached()}. */
    public int reached(int i) {
        if (i < 0 || i >= reachedCount)
            throw new IndexOutOfBoundsException("Point reached " + i + " of " + reachedCount);
        return reached[i];
    }

    /** Forgets the points reached, once read. */
    public void clearReached() {
        reachedCount = 0;
    }

    @Override
    public void beforeStep(ArcadeWorld2D world, float seconds) {
        // A body out of its world waits for it, its route with it; detached by another listener of this step: still
        if (!attached || !body.isInWorld())
            return;
        follower.advance(seconds * body.timeScale());
        for (int i = 0; i < follower.reachedCount() && reachedCount < MAX_REACHED; ++i) {
            if (reachedCount == reached.length)
                reached = Arrays.copyOf(reached, reached.length * 2);
            reached[reachedCount++] = follower.reached(i);
        }
        body.moveTo(follower.x() - anchorX * body.width(), follower.y() - anchorY * body.height());
    }
}
