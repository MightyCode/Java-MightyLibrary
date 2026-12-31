package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.graphics.renderer.IFlashable;
import io.github.mightycode.mightylib.graphics.renderer.ITintable;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer.MeshRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchGeometry2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.ImageCopies;
import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.scenes.camera.Camera;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.Direction;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4fc;

import java.util.Objects;

/**
 * Fills a rectangle with an image repeated side by side, moved by an offset: a ground, a sky, a wall of any size. The
 * image is the main texture or a region of it (an atlas), whatever the wrapping of the texture; its copies are cut at
 * the borders of the rectangle.
 * <pre>
 * RepeatedImageRenderer ground = new RepeatedImageRenderer(EngineResources.TEXTURE_2D);
 * ground.setMainTextureChannel("sand");
 * ground.setSize(480, 270).setScroll(scroll);
 * </pre>
 * The offset is given in pixels ({@link #setOffset}), or read from a {@link Scroll2D} at each draw.
 * <p>
 * Placed by its position, its reference and its size like a {@link RectangleRenderer} (its scale is its size), turned
 * with its copies. Only the copies in view are drawn, as one draw; nothing is allocated by a draw in the 2D batch.
 */
public final class RepeatedImageRenderer extends MeshRenderer implements IFlashable, ITintable {
    private static final Vector4fc WHOLE_TEXTURE = new Vector4f(0f, 1f, 0f, 1f);
    // Added before the rounding: an offset that falls on a half pixel, up to the errors of its computation, always goes
    // to the same side
    private static final double HALF_PIXEL_BIAS = 1e-6;

    // The local space: the rectangle is 1 x 1, scaled to its size
    private final ImageCopies copies = new ImageCopies();
    private final Vector4f region = new Vector4f(WHOLE_TEXTURE);
    private EDirection reference = EDirection.LeftUp;
    private float imageScale = 1f;
    private float offsetX, offsetY;
    // Its offset wins over the one above, null for none
    private Scroll2D scroll;
    private EPixelSnap pixelSnap = EPixelSnap.AUTO;
    private boolean limitReported;

    // Reused by the setters and the displays
    private final Vector3f vectorArgument = new Vector3f();
    private final Vector2f corner = new Vector2f();

    /** Drawn by a program of texture ({@code EngineResources.TEXTURE_2D}), 1 x 1 unit until a size is given. */
    public RepeatedImageRenderer(String shaderName) {
        this(new Material(shaderName));
    }

    /** Drawn with the material (shared with its other renderers). */
    public RepeatedImageRenderer(Material material) {
        super(material, true);
        copies.prepare(getMesh());
    }

    /** The place of the reference point of the rectangle, in units. */
    public RepeatedImageRenderer setPosition(float x, float y) {
        super.setPosition(vectorArgument.set(x, y, position().z));
        return this;
    }

    /** The size of the rectangle, in units; nothing is drawn when a side is 0 or less. */
    public RepeatedImageRenderer setSize(float width, float height) {
        setScale(vectorArgument.set(width, height, 1f));
        return this;
    }

    /**
     * The size of the rectangle in image pixels, divided now by the pixels per unit of the main texture when it
     * declares them ("pixelsPerUnit" of textures.json), else by those of the camera of the renderer: give the texture
     * first.
     */
    public RepeatedImageRenderer setSizePix(float width, float height) {
        float pixelsPerUnit = imagePixelsPerUnit(getMainTexture());
        return setSize(width / pixelsPerUnit, height / pixelsPerUnit);
    }

    /**
     * The point of the rectangle placed at its position, its left top corner by default. The copies are counted from
     * the left top corner whatever the reference.
     */
    public RepeatedImageRenderer setReferenceDirection(EDirection reference) {
        this.reference = Objects.requireNonNull(reference, "reference");
        return this;
    }

    public EDirection getReferenceDirection() {
        return reference;
    }

    /**
     * The region of the texture repeated (left, right, top, bottom in texture coordinates, copied; left after right:
     * flipped), never read out of it; null for the whole texture.
     */
    public RepeatedImageRenderer setTextureRegion(Vector4fc region) {
        this.region.set(region == null ? WHOLE_TEXTURE : region);
        return this;
    }

    /** See {@link #setTextureRegion}: not to be modified. */
    public Vector4fc getTextureRegion() {
        return region;
    }

    /**
     * Multiplies the size of the copies (1 by default: a pixel of the image is one of the pixels per unit of the
     * texture, or of the camera).
     *
     * @throws IllegalArgumentException when it is not a finite number above 0
     */
    public RepeatedImageRenderer setImageScale(float imageScale) {
        if (!(imageScale > 0f) || Float.isInfinite(imageScale))
            throw new IllegalArgumentException("The scale of a repeated image is above 0: " + imageScale);
        this.imageScale = imageScale;
        return this;
    }

    public float getImageScale() {
        return imageScale;
    }

    /**
     * Moves the image in the rectangle, in pixels of the image: to the right and to the bottom. At (0, 0), a copy starts
     * at the left top corner of the rectangle. Any value: an image moved by its own size is the same picture. Not read
     * while a scroll is set ({@link #setScroll}).
     *
     * @throws IllegalArgumentException when a value is not finite
     */
    public RepeatedImageRenderer setOffset(float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y))
            throw new IllegalArgumentException("A finite offset expected, got " + x + ", " + y);
        offsetX = x;
        offsetY = y;
        return this;
    }

    public float getOffsetX() {
        return offsetX;
    }

    public float getOffsetY() {
        return offsetY;
    }

    /**
     * Moves the image with this scroll, read at each draw (several renderers may share it, whatever their image); null
     * to come back to the offset of {@link #setOffset}. The scroll is updated by the scene, not by this renderer.
     */
    public RepeatedImageRenderer setScroll(Scroll2D scroll) {
        this.scroll = scroll;
        return this;
    }

    /** The scroll that moves the image, null when none does. */
    public Scroll2D getScroll() {
        return scroll;
    }

    /**
     * Whether the offset drawn is rounded, so that pixel art does not shimmer while it moves: AUTO, the default, when the
     * camera of the renderer rounds its view. To the pixel of the image, or to its part as fine as the surface of the
     * window with {@code ESurfaceResolution.WINDOW} (a fifth of a pixel in a window 5 times larger).
     */
    public RepeatedImageRenderer setPixelSnap(EPixelSnap pixelSnap) {
        this.pixelSnap = Objects.requireNonNull(pixelSnap, "pixel snap");
        return this;
    }

    public EPixelSnap getPixelSnap() {
        return pixelSnap;
    }

    /** The rounding resolved now: ON, or AUTO with a camera that rounds its view. */
    public boolean isPixelSnapped() {
        return IsPixelSnapped(pixelSnap, getCamera());
    }

    /** The rounding of a renderer drawn with this camera. */
    static boolean IsPixelSnapped(EPixelSnap pixelSnap, Camera camera) {
        if (pixelSnap != EPixelSnap.AUTO)
            return pixelSnap == EPixelSnap.ON;
        return camera instanceof Camera2D && ((Camera2D) camera).isPixelSnapped();
    }

    // Steps of the offset drawn per pixel of the image: those of the surface per virtual pixel, 0 when not rounded
    private int offsetSteps() {
        if (!isPixelSnapped())
            return 0;
        if (!(getCamera() instanceof Camera2D))
            return 1;
        Camera2D camera = (Camera2D) getCamera();
        return Math.max(1, Math.round(camera.getSurfacePixelsPerUnitX()
                / (camera.getPixelsPerUnit() * camera.getZoomLevelX())));
    }

    /** Multiplies the image by this color (sRGB, copied; white: unchanged). */
    @Override
    public RepeatedImageRenderer setTint(Color4f color) {
        setTintColor(color);
        return this;
    }

    /** See {@link #setTint}: not to be modified. */
    public Color4f getTint() {
        return tintColor();
    }

    /** Mixes the image towards this color, after the tint and before the light. */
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
        if (isVisible() && placeCopies())
            super.display();
    }

    // Finds the copies to draw, false when none
    private boolean placeCopies() {
        IRenderTextureBindable image = getMainTexture();
        float width = scale().x, height = scale().y;
        if (image == null || !(width > 0f && height > 0f))
            return false;
        double copyWidth = CopyPixels(image.getWidth(), region.x, region.y);
        double copyHeight = CopyPixels(image.getHeight(), region.z, region.w);
        if (!(copyWidth > 0 && copyHeight > 0))
            return false;

        // A pixel of the image in the local space
        double pixel = imageScale / (double) imagePixelsPerUnit(image);
        double pixelX = pixel / width, pixelY = pixel / height;
        int steps = offsetSteps();
        double x = DrawnOffset(scroll != null ? scroll.x() / pixel : offsetX, copyWidth, steps);
        double y = DrawnOffset(scroll != null ? scroll.y() / pixel : offsetY, copyHeight, steps);

        Direction.AnchorOffset(reference, 1f, 1f, corner);
        copies.setRegion(region.x, region.y, region.z, region.w);
        copies.setSize((float) (copyWidth * pixelX), (float) (copyHeight * pixelY));
        copies.setCut(corner.x, corner.y, corner.x + 1f, corner.y + 1f);
        if (!copies.find(getShaderValue(ShaderUniforms.PROJECTION), getShaderValue(ShaderUniforms.VIEW), modelMatrix(),
                corner.x + x * pixelX, corner.y + y * pixelY, true, true))
            return false;
        limitCopies();
        return true;
    }

    /**
     * The size of a copy along an axis, in pixels: that of the texture between the two sides of the region. A region
     * of whole pixels gives a whole number whatever the rounding of its texture coordinates.
     */
    static double CopyPixels(int textureSize, float low, float high) {
        return WholePixels(Math.abs((double) high - low) * textureSize);
    }

    /** A size in pixels, brought back to the whole number it is up to the errors of its computation. */
    static double WholePixels(double size) {
        double whole = Math.rint(size);
        return Math.abs(size - whole) < 1e-3 ? whole : size;
    }

    /**
     * The offset drawn along an axis, in pixels, from 0 to the size of a copy: rounded to 1 / steps of a pixel, as it is
     * with 0.
     */
    static double DrawnOffset(double offset, double copySize, int steps) {
        double drawn = steps > 0 ? Math.floor(offset * steps + 0.5 + HALF_PIXEL_BIAS) / steps : offset;
        return drawn - Math.floor(drawn / copySize) * copySize;
    }

    private void limitCopies() {
        long found = copies.count();
        if (!copies.limit() || limitReported)
            return;

        limitReported = true;
        Logger.Warn(Logger.CATEGORY_ENGINE, "RepeatedImageRenderer: an image is repeated " + found
                + " times in the view, " + ImageCopies.MAX_COPIES + " at most are drawn: a larger image is needed");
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
        copies.write(batch, modelMatrix(), color);
        batch.endDraw();
        return true;
    }

    // Drawn alone: the mesh holds the copies
    @Override
    public void draw() {
        copies.sendTo(getMesh());
        super.draw();
    }
}
