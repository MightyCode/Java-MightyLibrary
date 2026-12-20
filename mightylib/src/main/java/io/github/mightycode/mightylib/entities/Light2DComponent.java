package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.Light2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import org.joml.Vector2f;

import java.util.Objects;

/**
 * Carries a 2D light with its entity: in the lighting of its world ({@link EntityWorld#setLighting2D}) while the
 * entity is in it, removed with it; placed at each drawing of the light image where the entity is drawn
 * ({@link Entity#drawPosition}: between two updates, its carrier included) plus an offset, rounded to the pixel of the
 * camera of the lighting when it rounds its view. Without a lighting, the light waits and nothing is drawn.
 */
public final class Light2DComponent extends EntityComponent {
    private final Light2D light;
    // From the top left corner of the entity, units; centered: the middle of the entity, read when drawn
    private float offsetX;
    private float offsetY;
    private boolean centered = true;
    // The world it joined (onAdded), to leave it at onRemoved
    private EntityWorld world;

    /**
     * Carries this light, placed at the middle of the entity. Its anchor becomes this component.
     * @throws IllegalArgumentException when the light is null
     */
    public Light2DComponent(Light2D light) {
        if (light == null)
            throw new IllegalArgumentException("The light of a Light2DComponent is not null");
        this.light = light;
        light.setAnchor(this::place);
    }

    /** The light carried. */
    public Light2D light() {
        return light;
    }

    /** Places the light at this offset from the top left corner of the entity, in units, instead of its middle. */
    public Light2DComponent setOffset(float offsetX, float offsetY) {
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        centered = false;
        return this;
    }

    /** Places the light at the middle of the entity again (the default). */
    public Light2DComponent centerOnEntity() {
        centered = true;
        return this;
    }

    public float offsetX() {
        return offsetX;
    }

    public float offsetY() {
        return offsetY;
    }

    @Override
    protected void onAdded(Entity entity) {
        world = Objects.requireNonNull(entity.world(), "world");
        world.addLight(this);
    }

    @Override
    protected void onRemoved() {
        if (world != null) {
            world.removeLight(this);
            world = null;
        }
    }

    // The anchor of the light: read once per drawing of the image
    private void place(Light2D anchored, Vector2f out) {
        Entity entity = entity();
        if (entity == null) {
            out.set(anchored.getPosition());
            return;
        }

        entity.drawPosition(out);
        if (centered)
            out.add(entity.width() * 0.5f, entity.height() * 0.5f);
        else
            out.add(offsetX, offsetY);
        Lighting2D lighting = anchored.getLighting();
        if (lighting != null)
            lighting.getCamera().snapToPixel(out);
    }
}
