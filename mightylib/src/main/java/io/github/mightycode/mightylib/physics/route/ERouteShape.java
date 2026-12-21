package io.github.mightycode.mightylib.physics.route;

/**
 * How a {@link Route} links its points.
 */
public enum ERouteShape {
    /** Straight segments from point to point. */
    LINEAR,
    /**
     * A curve through every point that rounds the corners (centripetal Catmull-Rom), cut once into a fine polyline
     * when the route is built.
     */
    SMOOTH
}
