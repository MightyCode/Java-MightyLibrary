package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.RouteComponent;
import io.github.mightycode.mightylib.physics.route.Route;

/**
 * A platform of the zones of Lighting2D that goes from left to right and back on a route: what it carries follows it
 * between two updates.
 */
public final class MovingPlatform {
    private static final float SPEED = 90f;

    private MovingPlatform() {
    }

    /**
     * A platform whose top left corner goes from {@code left} to {@code right} and back at the row {@code top}, in
     * pixels of the world.
     */
    public static Entity of(float left, float right, float top, float width, float height) {
        Entity platform = new Entity("platform").setBox(left, top, width, height);
        platform.add(new RouteComponent(Route.of(left, top, right, top)).setAnchor(0, 0).setSpeed(SPEED));
        return platform;
    }
}
