package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.Light2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.resources.animation.Animation;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.resources.animation.FallbackAnimationSetData;
import org.joml.Vector2f;
import org.joml.Vector4f;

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
    // The animated pattern of a PointLight2D, null without
    private Animator pattern;
    // The current frame: left, right, top, bottom, then u0, v0, u1, v1 for the light
    private final Vector4f frame = new Vector4f();
    private final Vector4f region = new Vector4f();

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

    /** Placed at the middle of the entity (no offset given, or {@link #centerOnEntity}). */
    public boolean isCenteredOnEntity() {
        return centered;
    }

    public float offsetX() {
        return offsetX;
    }

    public float offsetY() {
        return offsetY;
    }

    /**
     * Gives the light the pattern of this animator: at each update of the entity, the animator moves by the time of
     * the world (nothing in a pause), and the light reads the texture of the set played and the region of its current
     * frame, also read again at each drawing of the light image (a clip shown by {@code show} before the first update
     * is drawn). While the set is loading, the light has no pattern. Main thread.
     * @param pattern null: no pattern, the light without texture (when it had a pattern)
     * @throws IllegalStateException when the light is not a {@link PointLight2D} (the only light with a texture)
     */
    public Light2DComponent setPattern(Animator pattern) {
        if (pattern != null && !(light instanceof PointLight2D))
            throw new IllegalStateException("A pattern is for a PointLight2D, not a " + light.getClass().getSimpleName());
        Animator previous = this.pattern;
        this.pattern = pattern;
        if (pattern != null)
            applyPattern();
        else if (previous != null)
            ((PointLight2D) light).setTexture(null).setTextureRegion(null);
        return this;
    }

    /** The animator of the pattern of the light, null without. */
    public Animator pattern() {
        return pattern;
    }

    @Override
    protected void update(float seconds) {
        if (pattern == null)
            return;
        pattern.update(seconds);
        pattern.lateUpdate();
        applyPattern();
    }

    // The texture of the set played and the region of its current frame; no pattern while the set loads
    private void applyPattern() {
        PointLight2D point = (PointLight2D) light;
        Animation animation = pattern.getCurrentAnimation();
        AnimationSetData played = animation == null ? null : animation.set();
        if (played == null || played instanceof FallbackAnimationSetData || !played.isLoaded()) {
            point.setTexture(null).setTextureRegion(null);
            return;
        }
        // left, right, top, bottom to u0, v0, u1, v1
        animation.currentTexturePosition(frame);
        region.set(frame.x, frame.z, frame.y, frame.w);
        point.setTexture(played.textureName()).setTextureRegion(region);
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
        if (pattern != null)
            applyPattern();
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
