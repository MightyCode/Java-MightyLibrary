package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer.Renderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;

import java.util.Objects;

/**
 * Draws a 2D renderer (a textured rectangle, a shape, an SVG, a text) at its entity: before each draw, the renderer
 * is placed at the top left corner of the entity plus an offset (units; with the reference direction
 * {@code LeftUp}, the top left corner of the renderer is there), its layer and sort depth are those of the entity.
 * The component owns the renderer: it unloads it when the entity leaves its world, unless told otherwise. Main thread.
 * An animation goes in an {@link AnimationComponent}.
 */
public final class SpriteComponent extends EntityComponent {
    private final Renderer renderer;
    private float offsetX;
    private float offsetY;
    private boolean ownsRenderer = true;

    /**
     * @param renderer the renderer drawn, its texture, size, camera and reference direction set by the game
     * @throws IllegalArgumentException for an {@link Animation2DRenderer} (placed by its hot point: AnimationComponent)
     */
    public SpriteComponent(Renderer renderer) {
        this.renderer = Objects.requireNonNull(renderer, "renderer");
        if (renderer instanceof Animation2DRenderer)
            throw new IllegalArgumentException("An animation is drawn by an AnimationComponent");
    }

    /** The renderer drawn. */
    public Renderer renderer() {
        return renderer;
    }

    /** Draws the renderer at the top left corner of the entity plus this offset, units (0, 0 by default). */
    public SpriteComponent setOffset(float offsetX, float offsetY) {
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        return this;
    }

    /** False: the renderer is kept when the entity leaves its world (the game unloads it). True by default. */
    public SpriteComponent setOwnsRenderer(boolean ownsRenderer) {
        this.ownsRenderer = ownsRenderer;
        return this;
    }

    @Override
    protected void draw() {
        Entity entity = entity();
        PlaceRenderer(renderer, entity, entity.x() + offsetX, entity.y() + offsetY);
        renderer.display();
    }

    // Moves the renderer only when its place changed (a move rebuilds its model), and orders it like the entity
    static void PlaceRenderer(Renderer renderer, Entity entity, float x, float y) {
        if (renderer.position().x != x)
            renderer.setX(x);
        if (renderer.position().y != y)
            renderer.setY(y);
        OrderRenderer(renderer, entity);
    }

    static void OrderRenderer(Renderer renderer, Entity entity) {
        if (renderer.getLayer() != entity.layer())
            renderer.setLayer(entity.layer());
        if (Float.compare(renderer.getSortDepth(), entity.depth()) != 0)
            renderer.setSortDepth(entity.depth());
    }

    @Override
    protected void onRemoved() {
        if (ownsRenderer)
            renderer.unload();
    }
}
