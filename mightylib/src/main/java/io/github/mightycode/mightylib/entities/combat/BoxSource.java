package io.github.mightycode.mightylib.entities.combat;

import io.github.mightycode.mightylib.entities.Entity;
import org.joml.Vector4f;

// Where the box of a hitbox or of a hurtbox comes from: the box of its entity, or a box fixed relative to its top left
// corner (units)
final class BoxSource {
    private boolean fixed;
    private float x;
    private float y;
    private float width;
    private float height;

    void setEntity() {
        fixed = false;
    }

    void setFixed(float x, float y, float width, float height) {
        if (!(width >= 0) || !(height >= 0) || !Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(width)
                || !Float.isFinite(height))
            throw new IllegalArgumentException("A box of finite numbers and of a size of at least 0 is expected: "
                    + x + ", " + y + ", " + width + ", " + height);
        fixed = true;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    boolean isFixed() {
        return fixed;
    }

    float x() {
        return x;
    }

    float y() {
        return y;
    }

    float width() {
        return width;
    }

    float height() {
        return height;
    }

    // The box in units of the world; false without entity
    boolean read(Entity entity, Vector4f out) {
        if (entity == null)
            return false;
        if (fixed)
            out.set(entity.x() + x, entity.y() + y, width, height);
        else
            out.set(entity.x(), entity.y(), entity.width(), entity.height());
        return true;
    }

    String describe() {
        return fixed ? "box " + x + ", " + y + ", " + width + ", " + height : "box of the entity";
    }
}
