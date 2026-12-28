package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Occluder2D;
import org.joml.Vector2f;

import java.util.Objects;

/**
 * Carries an occluder with its entity (a door, a moving platform): in the 2D lighting of its world
 * ({@link EntityWorld#setLighting2D}) while the entity is in it, removed with it; placed at each drawing of the
 * occlusion image where the entity is drawn ({@link Entity#drawPosition}: between two updates, its carrier included):
 * its top left corner at the top left corner of the entity plus an offset, rounded to the pixel of the camera of the
 * lighting when it rounds its view, then turned around its center (setRotation). Its size is the one of the entity,
 * read at each drawing, unless set. Without a lighting, the occluder waits and stops nothing.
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
        occluder.setAnchor(this::place);
    }

    /** The occluder carried. */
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

    /** Its turn around the center of its box, in radians (Occluder2D.setRotation); 0 by default. */
    public Occluder2DComponent setRotation(float radians) {
        occluder.setRotation(radians);
        return this;
    }

    public float rotation() {
        return occluder.getRotation();
    }

    /** Turns the occluder on or off (an open door): it stays in its lighting. */
    public Occluder2DComponent setEnabled(boolean enabled) {
        occluder.setEnabled(enabled);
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

    // The anchor of the occluder: read once per drawing of the occlusion image, its center
    private void place(Occluder2D anchored, Vector2f out) {
        Entity entity = entity();
        if (entity == null) {
            out.set(anchored.getPosition());
            return;
        }

        if (!sized)
            anchored.setSize(Math.max(0f, entity.width()), Math.max(0f, entity.height()));
        entity.drawPosition(corner).add(offsetX, offsetY);
        Lighting2D lighting = anchored.getLighting();
        if (lighting != null)
            lighting.getCamera().snapToPixel(corner);
        out.set(corner.x + anchored.getWidth() * 0.5f, corner.y + anchored.getHeight() * 0.5f);
    }
}
