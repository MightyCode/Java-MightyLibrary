package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.physics.cutout.internal.CutoutPixels;

import java.util.Objects;

/**
 * Carries a cutout zone with its entity (an object carried that opens hollow walls): in the cutout set of its world
 * ({@link EntityWorld#setCutouts}) while the entity is in it, removed with it; without a set, the zone waits and cuts
 * nothing. At whole physics pixels: at the pixel corner of the body of the entity ({@link ArcadeBodyComponent}, the
 * position of the step, never the smoothed one of the drawing) plus an offset, otherwise at the position of the entity
 * rounded to the pixel. While the body is out of its physics world (an object picked up, then carried:
 * {@link Entity#attachTo}), the zone follows the entity, where its body would be put back.
 * <p>
 * Placed at the update of its entity, by {@link #place}, and at the end of each {@link EntityWorld#update}, once every
 * entity moved, the inactive ones too: a zone carried is never a tick behind its carrier. Step the physics before
 * {@link EntityWorld#update}: the zone is then the one of that step.
 */
public final class Cutout2DComponent extends EntityComponent {
    private final CutoutZone2D zone;
    private final int[] box = new int[4];
    // The shape asked in units: a circle of this radius, or a rectangle (width, height) when rectangle
    private float radius;
    private float width;
    private float height;
    private boolean rectangle;
    // The pixels per unit the shape was made for (0: to make)
    private float shapePixelsPerUnit;
    // From the top left corner of the body (or of the entity), units; the middle of it until setOffset
    private float offsetX;
    private float offsetY;
    private boolean offsetSet;
    // The world it joined (onAdded), to leave it at onRemoved
    private EntityWorld world;

    /** Carries a circle of this radius, in units. */
    public Cutout2DComponent(float radius) {
        zone = new CutoutZone2D(CutoutShapes.circle(1));
        setRadius(radius);
    }

    /** The zone carried. */
    public CutoutZone2D zone() {
        return zone;
    }

    /**
     * A circle of this radius in units, rounded to the physics pixels (from one to {@link CutoutShapes#MAX_RADIUS}).
     * @throws IllegalArgumentException for a radius not more than 0, or not finite
     */
    public Cutout2DComponent setRadius(float radius) {
        if (!(radius > 0) || Float.isInfinite(radius))
            throw new IllegalArgumentException("The radius of a cutout is more than 0, got " + radius);
        this.radius = radius;
        rectangle = false;
        shapePixelsPerUnit = 0;
        updateShape();
        return this;
    }

    /** The radius in units of its circle, 0 for a rectangle. */
    public float radius() {
        return rectangle ? 0 : radius;
    }

    /**
     * A rectangle of this size in units, centered on its position, rounded to the physics pixels (at least one).
     * @throws IllegalArgumentException for a side not more than 0, or not finite
     */
    public Cutout2DComponent setSize(float width, float height) {
        if (!(width > 0) || !(height > 0) || Float.isInfinite(width) || Float.isInfinite(height))
            throw new IllegalArgumentException("The size of a cutout is more than 0, got " + width + " x " + height);
        this.width = width;
        this.height = height;
        rectangle = true;
        shapePixelsPerUnit = 0;
        updateShape();
        return this;
    }

    /** Whether the zone is a rectangle (setSize) rather than a circle. */
    public boolean isRectangle() {
        return rectangle;
    }

    /**
     * Places the zone at this offset from the top left corner of the body of the entity (of the entity without
     * body), in units rounded to the pixel; the middle of the body by default.
     */
    public Cutout2DComponent setOffset(float offsetX, float offsetY) {
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        offsetSet = true;
        return this;
    }

    public Cutout2DComponent setEnabled(boolean enabled) {
        zone.setEnabled(enabled);
        return this;
    }

    public boolean isEnabled() {
        return zone.isEnabled();
    }

    /**
     * Whether the point (units) is in the zone: the pixel under it, rounded down.
     * @throws IllegalArgumentException out of the pixels (not finite included)
     */
    public boolean contains(float x, float y) {
        float ppu = pixelsPerUnit();
        return zone.contains(CutoutPixels.FloorPixel(x, ppu), CutoutPixels.FloorPixel(y, ppu));
    }

    /**
     * Whether a box in units overlaps the zone, rounded to the pixels like {@code ArcadeWorld2D.fits}.
     * @throws IllegalArgumentException as {@link CutoutSet2D#overlaps(float, float, float, float)}
     */
    public boolean overlaps(float x, float y, float width, float height) {
        CutoutPixels.RoundBox(x, y, width, height, pixelsPerUnit(), box);
        return zone.overlaps(box[0], box[1], box[2], box[3]);
    }

    /** Places the zone now at its entity (done at each update of its world). Nothing without entity. */
    public void place() {
        Entity entity = entity();
        if (entity == null)
            return;

        updateShape();
        float ppu = pixelsPerUnit();
        ArcadeBodyComponent bodyComponent = entity.component(ArcadeBodyComponent.class);
        ArcadeBody body = bodyComponent == null ? null : bodyComponent.body();
        int cornerX;
        int cornerY;
        float boxWidth;
        float boxHeight;
        if (body != null) {
            if (body.isInWorld()) {
                cornerX = body.pixelX();
                cornerY = body.pixelY();
            } else {
                // Where setSolid(true) would put the body back
                cornerX = Math.round((entity.x() + bodyComponent.offsetX()) * ppu);
                cornerY = Math.round((entity.y() + bodyComponent.offsetY()) * ppu);
            }
            boxWidth = body.width();
            boxHeight = body.height();
        } else {
            cornerX = Math.round(entity.x() * ppu);
            cornerY = Math.round(entity.y() * ppu);
            boxWidth = entity.width();
            boxHeight = entity.height();
        }
        float dx = offsetSet ? offsetX : boxWidth * 0.5f;
        float dy = offsetSet ? offsetY : boxHeight * 0.5f;
        zone.setPosition(cornerX + Math.round(dx * ppu), cornerY + Math.round(dy * ppu));
    }

    // The pixels per unit of the set of its world, else of the world of its body, else 1
    private float pixelsPerUnit() {
        if (world != null && world.cutouts() != null)
            return world.cutouts().pixelsPerUnit();
        Entity entity = entity();
        ArcadeBodyComponent body = entity == null ? null : entity.component(ArcadeBodyComponent.class);
        if (body != null && body.body() != null)
            return body.body().world().pixelsPerUnit();
        return 1f;
    }

    // The shape in pixels, made again when the pixels per unit change
    private void updateShape() {
        float ppu = pixelsPerUnit();
        if (ppu == shapePixelsPerUnit)
            return;
        shapePixelsPerUnit = ppu;
        if (rectangle)
            zone.setShape(CutoutShapes.rectangle(Math.max(1, Math.round(width * ppu)),
                    Math.max(1, Math.round(height * ppu))));
        else
            zone.setShape(CutoutShapes.circle(Math.max(1, Math.min(CutoutShapes.MAX_RADIUS,
                    Math.round(radius * ppu)))));
    }

    @Override
    protected void onAdded(Entity entity) {
        world = Objects.requireNonNull(entity.world(), "world");
        world.addCutout(this);
        place();
    }

    @Override
    protected void update(float seconds) {
        place();
    }

    @Override
    protected void onRemoved() {
        if (world != null) {
            world.removeCutout(this);
            world = null;
        }
    }

    // The set of the world changed (EntityWorld.setCutouts): the zone moves to it
    void joinSet(CutoutSet2D set) {
        CutoutSet2D current = zone.set();
        if (current == set)
            return;
        if (current != null)
            current.remove(zone);
        if (set != null)
            set.add(zone);
        shapePixelsPerUnit = 0;
        updateShape();
    }
}
