package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.entities.Entity;

/**
 * A platform of the zones of Lighting2D that goes from left to right and back: what it carries follows it between two
 * updates.
 */
public final class MovingPlatform extends Entity {
    private final float left;
    private final float right;
    private float speed = 90f;

    /**
     * @param left  the leftmost x of the platform, in pixels of the world
     * @param right the rightmost x of the platform, in pixels of the world
     */
    public MovingPlatform(float left, float right) {
        super("platform");
        this.left = left;
        this.right = right;
    }

    @Override
    protected void update(float seconds) {
        if ((x() >= right && speed > 0) || (x() <= left && speed < 0))
            speed = -speed;
        moveBy(speed * seconds, 0f);
    }
}
