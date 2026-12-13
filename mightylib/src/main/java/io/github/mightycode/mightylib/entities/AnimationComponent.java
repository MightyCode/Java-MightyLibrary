package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.resources.animation.Animator;
import org.joml.Vector2f;

import java.util.Objects;

/**
 * Plays and draws an animation at its entity: its {@link Animator} advances at each update of the entity (before the
 * hooks of the entity), and before each draw the renderer is placed at the top left corner of the entity plus an
 * offset (units; the origin of each frame is placed there, see {@link Animation2DRenderer}), its layer and sort depth those
 * of the entity. The component owns the renderer: it unloads it when the entity leaves its world, unless told
 * otherwise. Main thread.
 */
public final class AnimationComponent extends EntityComponent {
    private final Animation2DRenderer renderer;
    private final Vector2f place = new Vector2f();
    private float placedX = Float.NaN;
    private float placedY = Float.NaN;
    private float offsetX;
    private float offsetY;
    private boolean ownsRenderer = true;

    /** @param renderer the renderer of the animation, {@code init(animator)} called by the game */
    public AnimationComponent(Animation2DRenderer renderer) {
        this.renderer = Objects.requireNonNull(renderer, "renderer");
    }

    /** The renderer drawn. */
    public Animation2DRenderer renderer() {
        return renderer;
    }

    /** The animator of the renderer: the animation played, its speed. */
    public Animator animator() {
        return renderer.getAnimator();
    }

    /** Draws the animation at the top left corner of the entity plus this offset, units (0, 0 by default). */
    public AnimationComponent setOffset(float offsetX, float offsetY) {
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        return this;
    }

    /** False: the renderer is kept when the entity leaves its world (the game unloads it). True by default. */
    public AnimationComponent setOwnsRenderer(boolean ownsRenderer) {
        this.ownsRenderer = ownsRenderer;
        return this;
    }

    @Override
    protected void update(float seconds) {
        renderer.update();
    }

    @Override
    protected void draw() {
        Entity entity = entity();
        float x = entity.x() + offsetX;
        float y = entity.y() + offsetY;
        if (x != placedX || y != placedY) {
            placedX = x;
            placedY = y;
            renderer.setPosition(place.set(x, y));
        }
        SpriteComponent.OrderRenderer(renderer, entity);
        renderer.display();
    }

    @Override
    protected void onRemoved() {
        if (ownsRenderer)
            renderer.unload();
    }
}
