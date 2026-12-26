package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.graphics.renderer.IFlashable;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer.MeshRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.ViewCullBounds;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchGeometry2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.GaugeCut;
import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.Direction;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4fc;

import java.util.Objects;

/**
 * Shows a value from 0 to 1 as a rectangle cut in two parts, the filled one and the rest, each with its color: a life
 * bar, an icon that recharges, the progress of a loading.
 * <pre>
 * GaugeRenderer life = new GaugeRenderer(EngineResources.COLOR_SHAPE_2D);
 * life.setPosition(16, 16).setSizePix(100, 8);
 * life.setColors(ColorList.Red(), ColorList.Black());
 * life.setValue(hitPoints / (float) maxHitPoints);
 * </pre>
 * Drawn in color by a program of color, or with an image by a program of texture ({@code EngineResources.TEXTURE_2D}):
 * the main texture or a region of it (an atlas), stretched on the whole rectangle, whose parts are multiplied by their
 * color. The colors are only those of {@link #setColors}.
 * <p>
 * The value is shown as it is given, never smoothed. Placed by its position, its reference and its size like a
 * {@link RectangleRenderer} (its scale is its size). Nothing is allocated by a draw in the 2D batch.
 */
public final class GaugeRenderer extends MeshRenderer implements IFlashable {
    private static final Vector4fc WHOLE_TEXTURE = new Vector4f(0f, 1f, 0f, 1f);

    // The local space: the rectangle is 1 x 1, scaled to its size
    private final GaugeCut cut = new GaugeCut();
    private final Vector4f region = new Vector4f(WHOLE_TEXTURE);
    private EDirection reference = EDirection.LeftUp;
    private EGaugeFill fill = EGaugeFill.LEFT_TO_RIGHT;
    private EPixelSnap pixelSnap = EPixelSnap.AUTO;
    private float value;

    // By part (GaugeCut.FILLED, GaugeCut.REST)
    private final Color4f[] colors = {ColorList.White(), new Color4f(0f, 0f, 0f, 0f)};
    // The part being drawn, its color as the program of color reads it
    private int part;
    private final Color4f partColor = ColorList.White();
    private final ShaderValue partColorValue = new ShaderValue(ShaderUniforms.COLOR, Color4f.class, partColor);

    // Reused by the setters and the displays
    private final Vector3f vectorArgument = new Vector3f();
    private final Vector2f corner = new Vector2f();

    /**
     * Drawn by a program of color ({@code EngineResources.COLOR_SHAPE_2D}) or of texture
     * ({@code EngineResources.TEXTURE_2D}), empty and 1 x 1 unit until a value and a size are given.
     */
    public GaugeRenderer(String shaderName) {
        this(new Material(shaderName));
    }

    /** Drawn with the material (shared with its other renderers). */
    public GaugeRenderer(Material material) {
        super(material, true);
        cut.prepare(getMesh());
    }

    /** The place of the reference point of the rectangle, in units. */
    public GaugeRenderer setPosition(float x, float y) {
        super.setPosition(vectorArgument.set(x, y, position().z));
        return this;
    }

    /** The size of the whole rectangle, in units; nothing is drawn when a side is 0 or less. */
    public GaugeRenderer setSize(float width, float height) {
        setScale(vectorArgument.set(width, height, 1f));
        return this;
    }

    /**
     * The size of the whole rectangle in pixels, divided now by the pixels per unit of the main texture when it
     * declares them ("pixelsPerUnit" of textures.json), else by those of the camera of the renderer: give the texture
     * first.
     */
    public GaugeRenderer setSizePix(float width, float height) {
        float pixelsPerUnit = imagePixelsPerUnit(getMainTexture());
        return setSize(width / pixelsPerUnit, height / pixelsPerUnit);
    }

    /** The point of the rectangle placed at its position, its left top corner by default. */
    public GaugeRenderer setReferenceDirection(EDirection reference) {
        this.reference = Objects.requireNonNull(reference, "reference");
        return this;
    }

    public EDirection getReferenceDirection() {
        return reference;
    }

    /**
     * The region of the texture shown by the whole rectangle (left, right, top, bottom in texture coordinates, copied;
     * left after right: flipped), never read out of it; null for the whole texture.
     */
    public GaugeRenderer setTextureRegion(Vector4fc region) {
        this.region.set(region == null ? WHOLE_TEXTURE : region);
        return this;
    }

    /** See {@link #setTextureRegion}: not to be modified. */
    public Vector4fc getTextureRegion() {
        return region;
    }

    /** Where the filled part starts and where it goes, from the left to the right by default. */
    public GaugeRenderer setFill(EGaugeFill fill) {
        this.fill = Objects.requireNonNull(fill, "fill");
        return this;
    }

    public EGaugeFill getFill() {
        return fill;
    }

    /**
     * The color of the filled part and that of the rest (sRGB, copied), white and transparent by default; they multiply
     * the image when there is one. A part of alpha 0 is not drawn.
     */
    public GaugeRenderer setColors(Color4f filled, Color4f rest) {
        Objects.requireNonNull(filled, "filled");
        Objects.requireNonNull(rest, "rest");
        colors[GaugeCut.FILLED].set(filled);
        colors[GaugeCut.REST].set(rest);
        return this;
    }

    /** See {@link #setColors}: not to be modified. */
    public Color4f getFilledColor() {
        return colors[GaugeCut.FILLED];
    }

    /** See {@link #setColors}: not to be modified. */
    public Color4f getRestColor() {
        return colors[GaugeCut.REST];
    }

    /**
     * The share of the rectangle that is filled, from 0 to 1 (limited to them), 0 at first.
     *
     * @throws IllegalArgumentException when it is NaN: a maximum of 0 in the division, most often
     */
    public GaugeRenderer setValue(float value) {
        if (Float.isNaN(value))
            throw new IllegalArgumentException("The value of a gauge is a number from 0 to 1, not NaN");
        this.value = Math.max(0f, Math.min(1f, value));
        return this;
    }

    public float getValue() {
        return value;
    }

    /**
     * Whether the border between the two parts is rounded to the pixel, that of the image or, without image, that of
     * the camera: AUTO, the default, when the camera of the renderer rounds its view. Rounded, each part keeps at
     * least one of these pixels between 0 and 1 (not seen for sure when an image is drawn smaller than its size). A
     * radial fill, or a gauge of less than two pixels, is never rounded.
     */
    public GaugeRenderer setPixelSnap(EPixelSnap pixelSnap) {
        this.pixelSnap = Objects.requireNonNull(pixelSnap, "pixel snap");
        return this;
    }

    public EPixelSnap getPixelSnap() {
        return pixelSnap;
    }

    /** The rounding resolved now: ON, or AUTO with a camera that rounds its view. */
    public boolean isPixelSnapped() {
        return RepeatedImageRenderer.IsPixelSnapped(pixelSnap, getCamera());
    }

    /**
     * Mixes the image towards this color, after the colors of the parts and before the light. Read by programs of
     * texture; a gauge of color ignores it.
     */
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
        if (!isVisible() || !(scale().x > 0f && scale().y > 0f))
            return;

        cut.cut(fill, drawnValue());
        Direction.AnchorOffset(reference, 1f, 1f, corner);
        // Also after a color given by setColorMode
        if (getShaderValue(ShaderUniforms.COLOR) != partColorValue)
            putOptionalValue(ShaderUniforms.COLOR, partColorValue);
        displayPart(GaugeCut.FILLED);
        displayPart(GaugeCut.REST);
    }

    private void displayPart(int part) {
        Color4f color = colors[part];
        if (cut.count(part) == 0 || !(color.getA() > 0f))
            return;

        this.part = part;
        partColor.set(color);
        // Not only marked as changed: updateShaderValue may have put another color in it
        partColorValue.setObject(partColor);
        setTintColor(color);
        super.display();
    }

    private float drawnValue() {
        if (GaugeCut.IsRadial(fill) || !isPixelSnapped())
            return value;
        return GaugeCut.Snapped(value, axisPixels());
    }

    // The pixels along the axis of the fill: those of the image shown, else those of the camera, with its zoom
    private double axisPixels() {
        boolean vertical = GaugeCut.IsVertical(fill);
        IRenderTextureBindable image = getMainTexture();
        if (image == null)
            return RepeatedImageRenderer.WholePixels((double) (vertical ? scale().y : scale().x)
                    * cameraPixelsPerUnit() * cameraZoom(vertical));
        return vertical ? RepeatedImageRenderer.CopyPixels(image.getHeight(), region.z, region.w)
                : RepeatedImageRenderer.CopyPixels(image.getWidth(), region.x, region.y);
    }

    private float cameraZoom(boolean vertical) {
        if (!(getCamera() instanceof Camera2D))
            return 1f;
        Camera2D camera = (Camera2D) getCamera();
        return vertical ? camera.getZoomLevelY() : camera.getZoomLevelX();
    }

    @Override
    protected boolean submitToBatch(DrawBatch2D batch) {
        if (!BatchGeometry2D.CanBatch(isDepthTest(), getMesh().getDrawMode()))
            return false;
        int place = batchPlace(batch);
        if (place < 0 || !BatchGeometry2D.TakesTriangles(batch, place))
            return false;
        if (viewCulled(batch, place))
            return true;

        int state = batchState(place);
        int color = batchColor();
        batch.beginDraw(state, getLayer(), getSortDepth());
        batch.flash(batchFlash());
        cut.write(part, batch, modelMatrix(), corner, region, color);
        batch.endDraw();
        return true;
    }

    // The whole rectangle: the two parts are culled together
    @Override
    protected boolean viewCullBounds(ViewCullBounds out) {
        out.local(corner.x, corner.y, corner.x + 1f, corner.y + 1f);
        return true;
    }

    // Drawn alone: the mesh holds the part
    @Override
    public void draw() {
        cut.sendTo(getMesh(), part, corner, region);
        super.draw();
    }
}
