package io.github.mightycode.mightylibdemo.scenes.duel;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.combat.Hit;
import io.github.mightycode.mightylib.entities.combat.Hitbox;

/**
 * A shell of the duel: goes straight on, hits the tanks of one category, once, then leaves the world with a burst at the
 * point of contact. Out of the field, it leaves without a burst.
 */
public final class DuelShell extends Entity {
    static final float WIDTH = 0.6f, HEIGHT = 0.3f;
    // Units per second
    private static final float SPEED = 20;

    private final DuelLevel level;
    private final int direction;

    // direction: 1 to the right, -1 to the left; target: the category of collision of the tank it hits
    DuelShell(DuelLevel level, float centerX, float centerY, int direction, int target) {
        super("shell");
        this.level = level;
        this.direction = direction;
        setBox(centerX - WIDTH / 2, centerY - HEIGHT / 2, WIDTH, HEIGHT);
        add(new Hitbox().setMask(target));
    }

    @Override
    protected void update(float seconds) {
        moveBy(direction * SPEED * seconds, 0);
        if (x() > DuelLevel.WIDTH || x() + width() < 0)
            removeFromWorld();
    }

    @Override
    protected void onHitLanded(Hit hit) {
        level.burst(hit.contactX(), hit.contactY(), DuelLevel.IMPACT);
        removeFromWorld();
    }

    @Override
    protected void draw() {
        level.painter().shell(this);
    }
}
