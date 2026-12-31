package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.TilePattern;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.TilePatternRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.PatternShape;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.scenes.camera.Camera;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2f;

import java.util.Objects;

/**
 * Fills the box of its entity with the tiles of a sheet (a pillar, a platform, a crate, a grid of any size): the
 * tiles of a {@link TilePattern}, its borders whole at the edges and its middle repeated, counted from the drawn top
 * left corner of the entity plus an offset. They move with the entity by whole pixels when the camera rounds its view,
 * as a {@link SpriteComponent} does, and take its layer and its depth. {@link #cutTo} keeps only what is on one side of
 * a limit of the world (a door that slides into a wall). The tiles are the clips of a set of animations by their index
 * (the ids of the tiles of a tile set of Tiled), read once the set is loaded and again when it is reloaded; a clip of
 * several frames gives its first one. Without renderer ({@link #TilesComponent}: an engine without window), nothing is
 * drawn and everything else works the same. The component owns its renderer: it unloads it when the entity leaves its
 * world. Main thread.
 */
public final class TilesComponent extends EntityComponent {
    // Null without drawing
    private final TilePatternRenderer renderer;
    private final AnimationSetData set;
    private final int columns;
    private final int[] tiles;
    private int borderLeft, borderTop, borderRight, borderBottom;

    // The version of the set the pattern was made from, or refused with; -1: not read yet
    private int readVersion = -1;
    private String textureName;

    private float offsetX, offsetY;
    // NaN: the size of the entity
    private float width = Float.NaN, height = Float.NaN;
    private boolean visible = true;
    // Units of the world, infinite: no limit
    private float cutLeft, cutTop, cutRight, cutBottom;

    private final Vector2f drawn = new Vector2f();
    private final Vector2f limit = new Vector2f();

    /**
     * The tiles without drawing them (no GL needed: an engine without window).
     *
     * @param set     the set of the tiles, loaded or not yet
     * @param columns the number of tiles in a row of the pattern
     * @param tiles   the index of each tile in the set, row after row, {@link TilePattern#EMPTY} for an empty cell
     * @throws IllegalArgumentException for a pattern {@link TilePattern#of} refuses (what depends on the set: only
     *                                  when it is loaded)
     */
    public TilesComponent(AnimationSetData set, int columns, int... tiles) {
        this(null, set, columns, tiles);
    }

    private TilesComponent(TilePatternRenderer renderer, AnimationSetData set, int columns, int... tiles) {
        this.renderer = renderer;
        this.set = Objects.requireNonNull(set, "set");
        this.columns = columns;
        this.tiles = tiles.clone();
        Check(set, columns, tiles);
        noCut();
    }

    /**
     * The tiles, drawn when the engine has windows (a renderer made for them) and without drawing in an engine without
     * window: the same code of a game runs in both. The parameters are those of
     * {@link #TilesComponent(AnimationSetData, int, int...)}.
     *
     * @throws IllegalArgumentException for a pattern refused
     * @throws IllegalStateException without a current engine, or in an engine with windows out of a view that has a 2D
     *                               camera (the code of a launched scene has one)
     */
    public static TilesComponent of(AnimationSetData set, int columns, int... tiles) {
        // Before the renderer: a refusal leaves nothing to unload
        Check(Objects.requireNonNull(set, "set"), columns, tiles);
        if (Engine.current().isHeadless())
            return new TilesComponent(set, columns, tiles);

        SpriteComponent.RequireCamera2D("tiles: an entity filled with tiles");
        return new TilesComponent(new TilePatternRenderer(EngineResources.TEXTURE_2D), set, columns, tiles);
    }

    private static void Check(AnimationSetData set, int columns, int[] tiles) {
        PatternShape.Check(columns, tiles, TilePattern.EMPTY);
        if (set.isLoaded())
            TilePattern.of(set, columns, tiles);
    }

    /** The renderer drawn; null for a component without drawing ({@link #TilesComponent}). */
    public TilePatternRenderer renderer() {
        return renderer;
    }

    /**
     * The columns (left, right) and the rows (top, bottom) of tiles that stay at the edges, 0 by default: see
     * {@link TilePattern#withBorders}.
     *
     * @throws IllegalArgumentException for a border below 0, or borders that leave no tile between them
     */
    public TilesComponent setBorders(int left, int top, int right, int bottom) {
        PatternShape.CheckBorders(columns, tiles.length / columns, left, top, right, bottom);
        borderLeft = left;
        borderTop = top;
        borderRight = right;
        borderBottom = bottom;
        readVersion = -1;
        return this;
    }

    /** Draws the tiles from the top left corner of the entity plus this offset, units (0, 0 by default). */
    public TilesComponent setOffset(float offsetX, float offsetY) {
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        return this;
    }

    /**
     * The size filled with tiles, units, instead of the size of the entity.
     *
     * @throws IllegalArgumentException for a side below 0 or not finite
     */
    public TilesComponent setSize(float width, float height) {
        if (!(width >= 0) || !(height >= 0) || Float.isInfinite(width) || Float.isInfinite(height))
            throw new IllegalArgumentException("a size of at least 0 expected, got " + width + " x " + height);
        this.width = width;
        this.height = height;
        return this;
    }

    /** Fills the box of the entity, whatever its size (the default). */
    public TilesComponent clearSize() {
        width = height = Float.NaN;
        return this;
    }

    /** The width filled with tiles, units: that of the entity unless {@link #setSize} gave one. */
    public float width() {
        return Float.isNaN(width) ? entity().width() : width;
    }

    /** The height filled with tiles, units: see {@link #width()}. */
    public float height() {
        return Float.isNaN(height) ? entity().height() : height;
    }

    /** Draws the tiles or not. */
    public TilesComponent setVisible(boolean visible) {
        this.visible = visible;
        return this;
    }

    /** Drawn or not; true by default. */
    public boolean isVisible() {
        return visible;
    }

    /**
     * Draws only what is between these limits of the world, units, rounded to the pixel as the tiles are; an infinite
     * value: no limit on this side. The limits do not move: the entity slides behind them, at each frame, its shake
     * included. Only the drawing of these tiles is cut, not the body nor the other components.
     *
     * @throws IllegalArgumentException when a value is not a number
     */
    public TilesComponent cutTo(float left, float top, float right, float bottom) {
        if (Float.isNaN(left) || Float.isNaN(top) || Float.isNaN(right) || Float.isNaN(bottom))
            throw new IllegalArgumentException("numbers expected, got " + left + ", " + top + ", " + right + ", "
                    + bottom);
        cutLeft = left;
        cutTop = top;
        cutRight = right;
        cutBottom = bottom;
        return this;
    }

    /** All the tiles are drawn again. */
    public TilesComponent noCut() {
        return cutTo(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY,
                Float.POSITIVE_INFINITY);
    }

    // Takes the place of the tiles of another one (its script reloaded): what they show, their offset and their size if
    // asked
    void copyState(TilesComponent previous, boolean offset, boolean size) {
        visible = previous.visible;
        cutLeft = previous.cutLeft;
        cutTop = previous.cutTop;
        cutRight = previous.cutRight;
        cutBottom = previous.cutBottom;
        if (offset) {
            offsetX = previous.offsetX;
            offsetY = previous.offsetY;
        }
        if (size) {
            width = previous.width;
            height = previous.height;
        }
    }

    // Nothing without renderer, nor before the set is loaded
    @Override
    protected void draw() {
        if (renderer == null || !visible || !readPattern())
            return;

        Entity entity = entity();
        SpriteComponent.DrawnPlace(renderer, entity, offsetX, offsetY, drawn);
        SpriteComponent.PlaceRenderer(renderer, entity, drawn.x, drawn.y);
        float width = width(), height = height();
        // A size given again rebuilds the model
        if (renderer.scale().x != width || renderer.scale().y != height)
            renderer.setSize(width, height);

        // The limits rounded as the tiles are, then from their corner: a limit of the world stays on its pixel
        snapLimit(cutLeft, cutTop);
        float left = limit.x - drawn.x, top = limit.y - drawn.y;
        snapLimit(cutRight, cutBottom);
        renderer.setCut(left, top, limit.x - drawn.x, limit.y - drawn.y);
        renderer.display();
    }

    private void snapLimit(float x, float y) {
        limit.set(Float.isInfinite(x) ? 0 : x, Float.isInfinite(y) ? 0 : y);
        Camera camera = renderer.getCamera();
        if (camera instanceof Camera2D)
            ((Camera2D) camera).snapToPixel(limit);
        if (Float.isInfinite(x))
            limit.x = x;
        if (Float.isInfinite(y))
            limit.y = y;
    }

    // The pattern of the version of the set loaded now, false when there is none to draw
    private boolean readPattern() {
        int version = set.getVersion();
        if (!set.isLoaded()) {
            // Still loading: asked again by the next draw. Failed: said once
            if (set.hasFailed() && version != readVersion) {
                readVersion = version;
                Logger.Error(Logger.CATEGORY_ENTITIES, entity() + ": the set of animations " + set.getDataName()
                        + " of its tiles failed to load, nothing is drawn");
            }
            return false;
        }
        if (version == readVersion)
            return renderer.getPattern() != null;

        renderer.setPattern(null);
        readVersion = version;
        try {
            renderer.setPattern(TilePattern.of(set, columns, tiles)
                    .withBorders(borderLeft, borderTop, borderRight, borderBottom));
        } catch (IllegalArgumentException e) {
            Logger.Error(Logger.CATEGORY_ENTITIES, entity() + ": its tiles are not drawn: " + e.getMessage());
            return false;
        }
        if (!set.textureName().equals(textureName)) {
            textureName = set.textureName();
            renderer.setMainTextureChannel(textureName);
        }
        return true;
    }

    @Override
    protected void onRemoved() {
        onDiscarded();
    }

    @Override
    protected void onDiscarded() {
        if (renderer != null)
            renderer.unload();
    }
}
