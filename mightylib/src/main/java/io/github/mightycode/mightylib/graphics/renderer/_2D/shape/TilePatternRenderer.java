package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.graphics.renderer.IFlashable;
import io.github.mightycode.mightylib.graphics.renderer.ITintable;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer.MeshRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchGeometry2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.ImageCopies;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.PatternCells;
import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.Direction;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.Objects;

/**
 * Fills a rectangle with the tiles of a {@link TilePattern}: a pillar, a bridge, a crate, a grid of any size made of
 * the tiles of a sheet, its borders whole at the edges and its middle repeated. The main texture is that of the tiles.
 * <pre>
 * TilePatternRenderer bridge = new TilePatternRenderer(EngineResources.TEXTURE_2D);
 * bridge.setMainTextureChannel(set.textureName());
 * bridge.setPattern(TilePattern.of(set, 3, 40, 41, 42).withBorders(1, 0, 1, 0)).setSize(12, 1);
 * </pre>
 * Placed by its position, its reference and its size like a {@link RectangleRenderer} (its scale is its size), turned
 * with its tiles. A pixel of the tiles is one of the pixels per unit of the texture, or of the camera. The drawing may
 * be cut on each side ({@link #setCut}). Only the tiles in view are drawn, as one draw; nothing is allocated by a draw
 * in the 2D batch. An image that scrolls is a {@link RepeatedImageRenderer}.
 */
public final class TilePatternRenderer extends MeshRenderer implements IFlashable, ITintable {
    private final PatternCells cells = new PatternCells();
    // Null: nothing drawn
    private TilePattern pattern;
    private EDirection reference = EDirection.LeftUp;
    private float cutLeft, cutTop, cutRight, cutBottom;
    private boolean limitReported;

    // Reused by the setters and the displays
    private final Vector3f vectorArgument = new Vector3f();
    private final Vector2f corner = new Vector2f();
    private final Matrix4f clip = new Matrix4f();
    private final Vector4f viewBox = new Vector4f();

    /** Drawn by a program of texture ({@code EngineResources.TEXTURE_2D}), 1 x 1 unit until a size is given. */
    public TilePatternRenderer(String shaderName) {
        this(new Material(shaderName));
    }

    /** Drawn with the material (shared with its other renderers). */
    public TilePatternRenderer(Material material) {
        super(material, true);
        cells.prepare(getMesh());
        clearCut();
    }

    /** The tiles drawn, whose places are read in the main texture; null draws nothing. */
    public TilePatternRenderer setPattern(TilePattern pattern) {
        this.pattern = pattern;
        return this;
    }

    /** The tiles drawn, null for none. */
    public TilePattern getPattern() {
        return pattern;
    }

    /** The place of the reference point of the rectangle, in units. */
    public TilePatternRenderer setPosition(float x, float y) {
        super.setPosition(vectorArgument.set(x, y, position().z));
        return this;
    }

    /** The size of the rectangle, in units; nothing is drawn when a side is 0 or less. */
    public TilePatternRenderer setSize(float width, float height) {
        setScale(vectorArgument.set(width, height, 1f));
        return this;
    }

    /**
     * The point of the rectangle placed at its position, its left top corner by default. The tiles are counted from
     * the left top corner whatever the reference.
     */
    public TilePatternRenderer setReferenceDirection(EDirection reference) {
        this.reference = Objects.requireNonNull(reference, "reference");
        return this;
    }

    public EDirection getReferenceDirection() {
        return reference;
    }

    /**
     * Draws only what is between these limits, in units from the left top corner of the rectangle, whatever its
     * reference: the tiles stay where they are, the rest of them is not drawn. An infinite value: no limit on this
     * side.
     *
     * @throws IllegalArgumentException when a value is not a number
     */
    public TilePatternRenderer setCut(float left, float top, float right, float bottom) {
        if (Float.isNaN(left) || Float.isNaN(top) || Float.isNaN(right) || Float.isNaN(bottom))
            throw new IllegalArgumentException("Numbers expected for a cut, got " + left + ", " + top + ", " + right
                    + ", " + bottom);
        cutLeft = left;
        cutTop = top;
        cutRight = right;
        cutBottom = bottom;
        return this;
    }

    /** The whole rectangle is drawn again. */
    public TilePatternRenderer clearCut() {
        cutLeft = cutTop = Float.NEGATIVE_INFINITY;
        cutRight = cutBottom = Float.POSITIVE_INFINITY;
        return this;
    }

    /** Multiplies the tiles by this color (sRGB, copied; white: unchanged). */
    @Override
    public TilePatternRenderer setTint(Color4f color) {
        setTintColor(color);
        return this;
    }

    /** See {@link #setTint}: not to be modified. */
    public Color4f getTint() {
        return tintColor();
    }

    /** Mixes the tiles towards this color, after the tint and before the light. */
    @Override
    public void setFlash(Color4f color, float amount) {
        setFlashColor(color, amount);
    }

    @Override
    public void clearFlash() {
        clearFlashColor();
    }

    @Override
    public void display() {
        if (isVisible() && placeTiles())
            super.display();
    }

    // Finds the tiles to draw, false when none
    private boolean placeTiles() {
        IRenderTextureBindable image = getMainTexture();
        float width = scale().x, height = scale().y;
        if (image == null || pattern == null || !(width > 0f && height > 0f)
                || image.getWidth() <= 0 || image.getHeight() <= 0)
            return false;

        Direction.AnchorOffset(reference, 1f, 1f, corner);
        cells.set(pattern, image.getWidth(), image.getHeight(), corner.x, corner.y);
        // The view in the local space, where the rectangle is 1 x 1; every tile without 2D view
        if (!findView())
            viewBox.set(corner.x, corner.y, corner.x + 1f, corner.y + 1f);
        double pixelsPerUnit = imagePixelsPerUnit(image);
        double pixelWidth = RepeatedImageRenderer.WholePixels(width * pixelsPerUnit);
        double pixelHeight = RepeatedImageRenderer.WholePixels(height * pixelsPerUnit);
        cells.findColumns(pixelWidth, CutPixels(cutLeft, pixelsPerUnit), CutPixels(cutRight, pixelsPerUnit),
                (viewBox.x - (double) corner.x) * pixelWidth, (viewBox.z - (double) corner.x) * pixelWidth);
        cells.findRows(pixelHeight, CutPixels(cutTop, pixelsPerUnit), CutPixels(cutBottom, pixelsPerUnit),
                (viewBox.y - (double) corner.y) * pixelHeight, (viewBox.w - (double) corner.y) * pixelHeight);
        limitTiles();
        return cells.count() > 0;
    }

    private static double CutPixels(float cut, double pixelsPerUnit) {
        return RepeatedImageRenderer.WholePixels(cut * pixelsPerUnit);
    }

    private boolean findView() {
        ShaderValue projection = getShaderValue(ShaderUniforms.PROJECTION);
        ShaderValue view = getShaderValue(ShaderUniforms.VIEW);
        if (projection == null || view == null || !(projection.getObject() instanceof Matrix4f)
                || !(view.getObject() instanceof Matrix4f))
            return false;
        clip.set((Matrix4f) projection.getObject()).mul((Matrix4f) view.getObject()).mul(modelMatrix());
        return BatchGeometry2D.LocalBox(clip, viewBox);
    }

    private void limitTiles() {
        if (!cells.limit() || limitReported)
            return;

        limitReported = true;
        Logger.Warn(Logger.CATEGORY_ENGINE, "TilePatternRenderer: more than " + ImageCopies.MAX_COPIES
                + " tiles in the view, the others are not drawn: larger tiles are needed");
    }

    @Override
    protected boolean submitToBatch(DrawBatch2D batch) {
        if (!BatchGeometry2D.CanBatch(isDepthTest(), getMesh().getDrawMode()))
            return false;
        int place = batchPlace(batch);
        if (place < 0 || !BatchGeometry2D.TakesTriangles(batch, place))
            return false;

        int state = batchState(place);
        int color = batchColor();
        batch.beginDraw(state, getLayer(), getSortDepth());
        batch.flash(batchFlash());
        cells.write(batch, modelMatrix(), color);
        batch.endDraw();
        return true;
    }

    // Drawn alone: the mesh holds the tiles
    @Override
    public void draw() {
        cells.sendTo(getMesh());
        super.draw();
    }
}
