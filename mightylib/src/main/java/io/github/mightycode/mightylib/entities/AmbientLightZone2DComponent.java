package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.AmbientLightZone2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

import java.util.Objects;

/**
 * Carries a zone of ambient light with its entity (a dark room, a cloud of darkness): in the 2D lighting of its world
 * ({@link EntityWorld#setLighting2D}) while the entity is in it, removed with it; placed at each drawing of the light
 * image where the entity is drawn ({@link Entity#drawPosition}: between two updates, its carrier included): its top
 * left corner at the top left corner of the entity plus an offset, rounded to the pixel of the camera of the lighting
 * when it rounds its view, then turned around its center (setRotation). Its size is the one of the entity, read at each
 * drawing, unless set. Without a lighting, the zone waits and changes nothing.
 */
public final class AmbientLightZone2DComponent extends EntityComponent {
    private final AmbientLightZone2D zone;
    // From the top left corner of the entity, units
    private float offsetX;
    private float offsetY;
    // Its own size, or the one of the entity (sized false)
    private boolean sized;
    // The world it joined (onAdded), to leave it at onRemoved
    private EntityWorld world;
    private final Vector2f corner = new Vector2f();

    /** Carries a new black zone of the size of the entity, at its top left corner. */
    public AmbientLightZone2DComponent() {
        this(new AmbientLightZone2D(0f, 0f));
    }

    /**
     * Carries this zone, at the size of the entity until setSize. Its anchor becomes this component.
     * @throws IllegalArgumentException when the zone is null
     */
    public AmbientLightZone2DComponent(AmbientLightZone2D zone) {
        if (zone == null)
            throw new IllegalArgumentException("The zone of an AmbientLightZone2DComponent is not null");
        this.zone = zone;
        zone.setAnchor(this::place);
    }

    /** The zone carried. */
    public AmbientLightZone2D zone() {
        return zone;
    }

    /** Places the top left corner of the zone at this offset from the top left corner of the entity, in units. */
    public AmbientLightZone2DComponent setOffset(float offsetX, float offsetY) {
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
    public AmbientLightZone2DComponent setSize(float width, float height) {
        zone.setSize(width, height);
        sized = true;
        return this;
    }

    /** Back to the size of the entity (the default). */
    public AmbientLightZone2DComponent sizeOfEntity() {
        sized = false;
        return this;
    }

    /** Whether it has its own size (setSize) instead of the one of the entity. */
    public boolean hasOwnSize() {
        return sized;
    }

    /** Its ambient light, in sRGB (AmbientLightZone2D.setColor); black by default. */
    public AmbientLightZone2DComponent setColor(Color4f color) {
        zone.setColor(color);
        return this;
    }

    /** Where zones overlap, the largest order wins (AmbientLightZone2D.setOrder); 0 by default. */
    public AmbientLightZone2DComponent setOrder(int order) {
        zone.setOrder(order);
        return this;
    }

    /** The same fade on its four edges, inward, in units (0: sharp, the default). */
    public AmbientLightZone2DComponent setEdgeFade(float width) {
        zone.setEdgeFade(width);
        return this;
    }

    /** How wide each edge fades, inward, in units (AmbientLightZone2D.setEdgeFade). */
    public AmbientLightZone2DComponent setEdgeFade(float left, float top, float right, float bottom) {
        zone.setEdgeFade(left, top, right, bottom);
        return this;
    }

    /** Its turn around its center, in radians (AmbientLightZone2D.setRotation); 0 by default. */
    public AmbientLightZone2DComponent setRotation(float radians) {
        zone.setRotation(radians);
        return this;
    }

    public float rotation() {
        return zone.getRotation();
    }

    /** Turns the zone on or off (a room whose lamp is on): it stays in its lighting. */
    public AmbientLightZone2DComponent setEnabled(boolean enabled) {
        zone.setEnabled(enabled);
        return this;
    }

    public boolean isEnabled() {
        return zone.isEnabled();
    }

    @Override
    protected void onAdded(Entity entity) {
        world = Objects.requireNonNull(entity.world(), "world");
        world.addAmbientZone(this);
    }

    @Override
    protected void onRemoved() {
        if (world != null) {
            world.removeAmbientZone(this);
            world = null;
        }
    }

    // The anchor of the zone: read once per drawing of the light image, its center
    private void place(AmbientLightZone2D anchored, Vector2f out) {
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
