package io.github.mightycode.mightylibdemo.scenes.entities;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Vector2f;

import java.util.function.Supplier;

/**
 * The center of an entity asked again at each read (a player made again with its room), for a camera: as the frame draws
 * it, and evenly in a slow motion. Without entity, the point does not change. For one that stays the same:
 * {@link Entity#centerTarget()}.
 */
public final class EntityTarget implements ITarget2D {
    private final Supplier<Entity> entity;
    private final Vector2f last = new Vector2f();

    public EntityTarget(Supplier<Entity> entity) {
        this.entity = entity;
    }

    @Override
    public void position(Vector2f out) {
        Entity followed = entity.get();
        if (followed != null)
            last.set(followed.centerX(), followed.centerY());
        out.set(last);
    }

    @Override
    public void drawPosition(Vector2f out) {
        Entity followed = entity.get();
        if (followed != null)
            followed.drawPosition(out).add(followed.width() / 2, followed.height() / 2);
        else
            out.set(last);
    }

    @Override
    public void steadyPosition(Vector2f out) {
        Entity followed = entity.get();
        if (followed != null)
            last.set(followed.steadyPosition(out).add(followed.width() / 2, followed.height() / 2));
        else
            out.set(last);
    }
}
