package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer.ITintable;
import io.github.mightycode.mightylib.graphics.renderer.MeshRenderer;
import io.github.mightycode.mightylib.graphics.renderer.Renderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.scenes.camera.Camera;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.geometry.EFlip;
import org.joml.Vector2f;

import java.util.Objects;

/**
 * Draws a 2D renderer (a textured rectangle, a shape, an SVG, a text) at its entity: before each draw, the renderer
 * is placed at the drawn top left corner of the entity ({@link Entity#drawPosition}) plus an offset (units; with the
 * reference direction {@code LeftUp}, the top left corner of the renderer is there), rounded to the virtual pixel of
 * its camera when the camera rounds its view ({@code Camera2D.snapToPixel}); its layer and sort depth are those of the
 * entity.
 * The component owns the renderer: it unloads it when the entity leaves its world, unless told otherwise. Main thread.
 * An animation goes in an {@link AnimationComponent}.
 */
public final class SpriteComponent extends EntityComponent {
    private final Renderer renderer;
    private float offsetX;
    private float offsetY;
    private boolean ownsRenderer = true;
    private final Vector2f drawn = new Vector2f();
    // The argument of setTint, made by the first tint: a color changed at each tick allocates nothing
    private Color4f tint;

    /**
     * @param renderer the renderer drawn, its texture, size, camera and reference direction set by the game
     * @throws IllegalArgumentException for an {@link Animation2DRenderer} (placed by its origin: AnimationComponent)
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

    /** The offset of the renderer from the top left corner of the entity, units. */
    public float offsetX() {
        return offsetX;
    }

    public float offsetY() {
        return offsetY;
    }

    /** Drawn or not (the renderer stays placed). */
    public SpriteComponent setVisible(boolean visible) {
        renderer.setVisible(visible);
        return this;
    }

    public boolean isVisible() {
        return renderer.isVisible();
    }

    /** True when the renderer can be mirrored left to right ({@link #setFlipX}): a textured rectangle. */
    public boolean canFlip() {
        return renderer instanceof RectangleRenderer;
    }

    /**
     * Mirrors the texture left to right (or back), its vertical mirror kept.
     *
     * @throws UnsupportedOperationException for a renderer that cannot ({@link #canFlip})
     */
    public SpriteComponent setFlipX(boolean flipped) {
        if (!canFlip())
            throw new UnsupportedOperationException("The renderer " + renderer.getClass().getSimpleName()
                    + " of the sprite cannot be mirrored");
        RectangleRenderer rectangle = (RectangleRenderer) renderer;
        boolean vertical = rectangle.getTextureFlip() == EFlip.Vertical
                || rectangle.getTextureFlip() == EFlip.HorizontalVertical;
        EFlip flip = flipped ? (vertical ? EFlip.HorizontalVertical : EFlip.Horizontal)
                : (vertical ? EFlip.Vertical : EFlip.None);
        if (rectangle.getTextureFlip() != flip)
            rectangle.setTextureFlip(flip);
        return this;
    }

    /** Mirrored left to right; false for a renderer that cannot be. */
    public boolean isFlippedX() {
        if (!canFlip())
            return false;
        EFlip flip = ((RectangleRenderer) renderer).getTextureFlip();
        return flip == EFlip.Horizontal || flip == EFlip.HorizontalVertical;
    }

    /**
     * The color of the renderer, components from 0 to 1, its texture kept: changed in place once set (nothing
     * allocated). A renderer that draws a texture or a file ({@link ITintable}: a textured rectangle, an SVG) takes
     * it as its tint: white draws it unchanged. Else the {@code Color4f} the renderer holds is the one given to its
     * {@code setColorMode}: give each renderer its own (a copy), or every renderer that shares it changes too.
     */
    public SpriteComponent setColor(float red, float green, float blue, float alpha) {
        if (renderer instanceof ITintable && !DrawsColor(renderer)) {
            if (tint == null)
                tint = new Color4f();
            tint.set(red, green, blue, alpha);
            ((ITintable) renderer).setTint(tint);
            return this;
        }

        ShaderValue value = renderer.getShaderValue(ShaderUniforms.COLOR);
        if (value != null && value.getObject() instanceof Color4f) {
            Color4f color = (Color4f) value.getObject();
            color.setR(red);
            color.setG(green);
            color.setB(blue);
            color.setA(alpha);
            value.markChanged();
        } else if (renderer instanceof MeshRenderer) {
            ((MeshRenderer) renderer).setColorMode(new Color4f(red, green, blue, alpha), false);
        } else {
            renderer.setColorMode(new Color4f(red, green, blue, alpha));
        }
        return this;
    }

    // Whether it is a rectangle of color: its program has the uniform color; while it loads, a rectangle with a texture
    // is taken for one of a program of texture
    private static boolean DrawsColor(Renderer renderer) {
        if (!(renderer instanceof RectangleRenderer))
            return false;
        RectangleRenderer rectangle = (RectangleRenderer) renderer;
        if (rectangle.material().isShaderLoaded())
            return rectangle.getShader().location(ShaderUniforms.COLOR) != -1;
        return !rectangle.isTextureEnabled();
    }

    /** False: the renderer is kept when the entity leaves its world (the game unloads it). True by default. */
    public SpriteComponent setOwnsRenderer(boolean ownsRenderer) {
        this.ownsRenderer = ownsRenderer;
        return this;
    }

    @Override
    protected void draw() {
        Entity entity = entity();
        DrawnPlace(renderer, entity, offsetX, offsetY, drawn);
        PlaceRenderer(renderer, entity, drawn.x, drawn.y);
        renderer.display();
    }

    /*
     * What a component that makes its renderer itself needs: the 2D camera of the current view.
     * what: the component and what it draws, for the message of the IllegalStateException without one
     */
    static void RequireCamera2D(String what) {
        IView view = Views.current();
        try {
            view.camera2D();
        } catch (IllegalStateException e) {
            throw new IllegalStateException(what + " needs the 2D camera of a view: make it in the code of a launched "
                    + "scene, not out of it (" + e.getMessage() + ")", e);
        }
    }

    // The drawn corner of the entity plus the offset and its shake, rounded to the pixel of the camera of the renderer
    // when it rounds its view: after the interpolation, never before
    static Vector2f DrawnPlace(Renderer renderer, Entity entity, float offsetX, float offsetY, Vector2f out) {
        entity.drawPosition(out).add(offsetX + entity.shakeX(), offsetY + entity.shakeY());
        Camera camera = renderer.getCamera();
        if (camera instanceof Camera2D)
            ((Camera2D) camera).snapToPixel(out);
        return out;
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
