package io.github.mightycode.mightylib.entities;

/**
 * Told when the entity of a {@link RouteComponent} reaches a point of its route ({@link RouteComponent#setListener}),
 * during the update of its entity, on the thread of its world: it may add or remove entities.
 */
@FunctionalInterface
public interface IRouteListener {
    /**
     * @param entity the entity on the route
     * @param point  the point reached, from 0
     */
    void onRoutePoint(Entity entity, int point);
}
