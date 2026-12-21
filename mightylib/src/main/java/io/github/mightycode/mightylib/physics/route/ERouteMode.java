package io.github.mightycode.mightylib.physics.route;

/**
 * What a {@link RouteFollower} does at the end of its route.
 */
public enum ERouteMode {
    /** Goes back the other way (the default of an open route). */
    PING_PONG,
    /**
     * Goes on to the first point by one more straight segment, then around again (the default of a closed route,
     * whose last segment is already part of it).
     */
    LOOP,
    /** Stops at the end; the next {@link RouteFollower#start()} goes back the other way. */
    ONCE
}
