package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Occluder2D;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Carries an occluder with its entity (a door, a moving platform): in the 2D lighting of its world
 * ({@link EntityWorld#setLighting2D}) while the entity is in it, removed with it; placed at each drawing of the
 * occlusion image where the entity is drawn ({@link Entity#drawPosition}: between two updates, its carrier included):
 * its top left corner at the top left corner of the entity plus an offset, rounded to the pixel of the camera of the
 * lighting when it rounds its view, then turned around its center (setRotation). Its size is the one of the entity,
 * read at each drawing, unless set. Without a lighting, the occluder waits and stops nothing. More rectangles may be
 * added ({@link #addBox}: a door open in its middle), turned on and off with it and turned as one.
 */
public final class Occluder2DComponent extends EntityComponent {
    private final Occluder2D occluder;
    // From the top left corner of the entity, units
    private float offsetX;
    private float offsetY;
    // Its own size, or the one of the entity (sized false)
    private boolean sized;
    // The world it joined (onAdded), to leave it at onRemoved
    private EntityWorld world;
    private final Vector2f corner = new Vector2f();
    // The more rectangles (addBox), each with its offset from the top left corner of the entity
    private final List<Box> boxes = new ArrayList<>(0);

    private static final class Box {
        private final Occluder2D occluder;
        private final float offsetX;
        private final float offsetY;

        private Box(Occluder2D occluder, float offsetX, float offsetY) {
            this.occluder = occluder;
            this.offsetX = offsetX;
            this.offsetY = offsetY;
        }
    }

    /** Carries a new occluder of the size of the entity, at its top left corner. */
    public Occluder2DComponent() {
        this(new Occluder2D(0f, 0f));
    }

    /**
     * Carries this occluder, at the size of the entity until setSize. Its anchor becomes this component.
     * @throws IllegalArgumentException when the occluder is null
     */
    public Occluder2DComponent(Occluder2D occluder) {
        if (occluder == null)
            throw new IllegalArgumentException("The occluder of an Occluder2DComponent is not null");
        this.occluder = occluder;
        occluder.setAnchor((anchored, out) -> place(anchored, this.offsetX, this.offsetY, out));
    }

    /**
     * Adds a rectangle at this offset from the top left corner of the entity, of this size, in units (0 or more): on
     * or off and turned like the occluder. Best with a size set on the occluder too: without it, the occluder covers
     * the entity.
     * @throws IllegalArgumentException for a size below 0 or not finite
     */
    public Occluder2DComponent addBox(float offsetX, float offsetY, float width, float height) {
        Occluder2D added = new Occluder2D(width, height).setRotation(occluder.getRotation())
                .setEnabled(occluder.isEnabled());
        added.setAnchor((anchored, out) -> place(anchored, offsetX, offsetY, out));
        boxes.add(new Box(added, offsetX, offsetY));
        if (world != null && world.lighting2D() != null)
            world.lighting2D().addOccluder(added);
        return this;
    }

    /** The number of rectangles carried: 1, and those of {@link #addBox}. */
    public int boxCount() {
        return 1 + boxes.size();
    }

    /** A rectangle carried, from 0 (the occluder) to {@link #boxCount()} - 1, in the order they were added. */
    public Occluder2D occluder(int index) {
        return index == 0 ? occluder : boxes.get(index - 1).occluder;
    }

    // Every rectangle in this lighting, or out of it (the world of the entity)
    void join(Lighting2D lighting) {
        lighting.addOccluder(occluder);
        for (Box box : boxes)
            lighting.addOccluder(box.occluder);
    }

    void leave(Lighting2D lighting) {
        lighting.removeOccluder(occluder);
        for (Box box : boxes)
            lighting.removeOccluder(box.occluder);
    }

    /** The occluder carried (the first one with {@link #addBox}). */
    public Occluder2D occluder() {
        return occluder;
    }

    /** Places the top left corner of the occluder at this offset from the top left corner of the entity, in units. */
    public Occluder2DComponent setOffset(float offsetX, float offsetY) {
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        return this;
    }

    public float offsetX() {
        return offsetX;
    }

    public float offsetY() {
        return offsetY;
    }

    /** Its own size in units (0 or more) instead of the size of the entity. */
    public Occluder2DComponent setSize(float width, float height) {
        occluder.setSize(width, height);
        sized = true;
        return this;
    }

    /** Back to the size of the entity (the default). */
    public Occluder2DComponent sizeOfEntity() {
        sized = false;
        return this;
    }

    /** Whether it has its own size (setSize) instead of the one of the entity. */
    public boolean hasOwnSize() {
        return sized;
    }

    /**
     * Its turn around the center of its box, in radians (Occluder2D.setRotation); 0 by default. With more rectangles
     * ({@link #addBox}), they turn together around the center of the box that holds them all.
     */
    public Occluder2DComponent setRotation(float radians) {
        occluder.setRotation(radians);
        for (Box box : boxes)
            box.occluder.setRotation(radians);
        return this;
    }

    public float rotation() {
        return occluder.getRotation();
    }

    /** Turns the occluder on or off (an open door): it stays in its lighting. */
    public Occluder2DComponent setEnabled(boolean enabled) {
        occluder.setEnabled(enabled);
        for (Box box : boxes)
            box.occluder.setEnabled(enabled);
        return this;
    }

    public boolean isEnabled() {
        return occluder.isEnabled();
    }

    @Override
    protected void onAdded(Entity entity) {
        world = Objects.requireNonNull(entity.world(), "world");
        world.addOccluder(this);
    }

    @Override
    protected void onRemoved() {
        if (world != null) {
            world.removeOccluder(this);
            world = null;
        }
    }

    // The anchor of an occluder: read once per drawing of the occlusion image, its center
    private void place(Occluder2D anchored, float x, float y, Vector2f out) {
        Entity entity = entity();
        if (entity == null) {
            out.set(anchored.getPosition());
            return;
        }

        if (!sized)
            occluder.setSize(Math.max(0f, entity.width()), Math.max(0f, entity.height()));
        entity.drawPosition(corner).add(x, y);
        Lighting2D lighting = anchored.getLighting();
        if (lighting != null)
            lighting.getCamera().snapToPixel(corner);
        out.set(corner.x + anchored.getWidth() * 0.5f, corner.y + anchored.getHeight() * 0.5f);
        if (!boxes.isEmpty() && anchored.getRotation() != 0f)
            turnAround(x + anchored.getWidth() * 0.5f, y + anchored.getHeight() * 0.5f, anchored.getRotation(), out);
    }

    // Moves the center of a rectangle, at (x, y) from the corner of the entity, by its turn around the center of all
    private void turnAround(float x, float y, float radians, Vector2f out) {
        float left = offsetX;
        float top = offsetY;
        float right = offsetX + occluder.getWidth();
        float bottom = offsetY + occluder.getHeight();
        for (Box box : boxes) {
            left = Math.min(left, box.offsetX);
            top = Math.min(top, box.offsetY);
            right = Math.max(right, box.offsetX + box.occluder.getWidth());
            bottom = Math.max(bottom, box.offsetY + box.occluder.getHeight());
        }
        float dx = x - (left + right) * 0.5f;
        float dy = y - (top + bottom) * 0.5f;
        float cos = (float) Math.cos(radians);
        float sin = (float) Math.sin(radians);
        out.add(dx * cos - dy * sin - dx, dx * sin + dy * cos - dy);
    }
}
