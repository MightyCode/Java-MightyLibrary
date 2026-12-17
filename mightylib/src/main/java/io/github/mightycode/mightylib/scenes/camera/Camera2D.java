package io.github.mightycode.mightylib.scenes.camera;

import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.Objects;

/**
 * The 2D camera: a position, a zoom around a reference point and a rotation; converts points between the screen and the
 * world. Its unit is set by its pixels per unit (virtual pixels covered by one unit at zoom 1, 1 by default): the
 * position, the sizes of what it shows and the world coordinates are in units. Its position can be rounded to the
 * virtual pixel when the view is written (setPixelSnap). A drawn position may replace it in the view until the next
 * move ({@link #setDrawnViewCenter}, set by a {@link ICamera2DFrameHook} at each frame): the position kept stays that
 * of the tick.
 */
public class Camera2D extends Camera {
    private final Vector2f camPos;

    private final Vector2f zoomReference;
    private Vector2f zoomLevel = new Vector2f(1, 1);
    private float minZoomLevel = 0.0001f;
    private float maxZoomLevel = 1000.0f;
    private float rotation;

    private boolean invertView; // y-axis

    // Virtual pixels per unit at zoom 1
    private float pixelsPerUnit = 1f;
    private EPixelSnap pixelSnap = EPixelSnap.AUTO;
    // The rounding used by the last writeView: an AUTO camera writes its view again when its window changes mode
    private boolean snapWritten;

    // Placed at each frame drawn (the camera that follows), null for none
    private ICamera2DFrameHook frameHook;
    // The top left corner drawn by the view instead of camPos until the next move, when drawn
    private final Vector2f drawnPos = new Vector2f();
    private boolean drawn;

    public Camera2D(WindowInfo windowInfo, Vector2f pos){
        this(windowInfo, pos, false);
    }

    public Camera2D(WindowInfo windowInfo, Vector2f pos, boolean invertView){
        super(windowInfo);
        camPos = new Vector2f();
        zoomReference = new Vector2f();

        rotation = 0;
        this.invertView = invertView;

        updateProjection();
        setPos(pos);
        setZoomReference(EDirection.None);
    }

    public Camera2D(WindowInfo windowInfo, Vector2f pos, int minZoomLevel, int maxZoomLevel){
        this(windowInfo, pos);

        this.minZoomLevel = minZoomLevel;
        this.maxZoomLevel = maxZoomLevel;
    }

    public void invertView() {
        invertView = !invertView;

        updateProjection();
    }

    public void setZoomReference(Vector2f reference){
        setZoomReferenceX(reference.x);
        setZoomReferenceY(reference.y);
    }

    public void setZoomReferenceX(float x){
        zoomReference.x = x;
    }

    public void setZoomReferenceY(float y){
        zoomReference.y = y;
    }

    public void setZoomReference(EDirection direction){
        switch (direction){
            case Left:
            case LeftUp:
            case LeftDown:
                setZoomReferenceX(0);
                break;
            case None:
            case Up:
            case Down:
                setZoomReferenceX(0.5f);
                break;
            case Right:
            case RightUp:
            case RightDown:
                setZoomReferenceX(1f);
                break;
            default:
                // Nothing to do for the other values
                break;
        }

        switch (direction){
            case LeftUp:
            case RightUp:
            case Up:
                setZoomReferenceY(0);
                break;
            case None:
            case Left:
            case Right:
                setZoomReferenceY(0.5f);
                break;
            case RightDown:
            case LeftDown:
            case Down:
                setZoomReferenceY(1f);
                break;
            default:
                // Nothing to do for the other values
                break;
        }
    }

    /**
     * Hook called by updateProjection: writes the matrix projection (an orthographic projection of the virtual size
     * of the window divided by the pixels per unit), replacing the previous one. An override writes projection only here; updateProjection marks
     * the change after.
     */
    @Override
    protected void writeProjection() {
        float width = windowInfo.getVirtualSizeRef().x / pixelsPerUnit;
        float height = windowInfo.getVirtualSizeRef().y / pixelsPerUnit;
        float left = 0;
        float right = width;
        float bottom = (invertView) ? height : 0;
        float top = (invertView) ? 0 : height;

        projection.setOrtho(left, right, top, bottom, -10, 10);
    }

    /**
     * Hook called by updateView: writes the matrix view (position, rounded to the virtual pixel when isPixelSnapped,
     * zoom, rotation). An override writes view only here; updateView marks the change after. An override that does
     * not call super rounds itself if it wants (isPixelSnapped tells when); it is called again when the rounding of
     * an AUTO camera changes with the scale mode of its window.
     */
    @Override
    protected void writeView(){
        snapWritten = isPixelSnapped();
        float x = drawn ? drawnPos.x : camPos.x, y = drawn ? drawnPos.y : camPos.y;
        if (snapWritten) {
            x = snap(x, pixelsPerUnit * zoomLevel.x);
            y = snap(y, pixelsPerUnit * zoomLevel.y);
        }

        view.identity();
        view.translate(-x, -y, 0f);
        view.scaleLocal(zoomLevel.x, zoomLevel.y, 1);
        view.rotateZ(rotation);
    }

    /**
     * Rounds a point in units to the virtual pixel of this camera when it rounds its view ({@link #isPixelSnapped()}:
     * the step 1 / (pixels per unit × zoom)), unchanged otherwise: a point drawn between two ticks stays on the grid
     * of the pixels the view is on. No allocation.
     * @return point
     */
    public Vector2f snapToPixel(Vector2f point) {
        if (isPixelSnapped())
            point.set(snap(point.x, pixelsPerUnit * zoomLevel.x), snap(point.y, pixelsPerUnit * zoomLevel.y));
        return point;
    }

    // To the nearest multiple of 1 / pixelsPerStep
    private static float snap(float value, float pixelsPerStep) {
        return (float) Math.floor(value * pixelsPerStep + 0.5f) / pixelsPerStep;
    }

    /**
     * Virtual pixels covered by one unit at zoom 1 (strictly positive): with 16, a unit is a tile of 16 pixels. The
     * zoom of the player stays apart. Sizes given in image pixels to the renderers of this camera are divided by it
     * when they are computed.
     */
    public void setPixelsPerUnit(float pixelsPerUnit) {
        if (!(pixelsPerUnit > 0f) || Float.isInfinite(pixelsPerUnit))
            throw new IllegalArgumentException("The pixels per unit of a camera must be positive: " + pixelsPerUnit);

        this.pixelsPerUnit = pixelsPerUnit;
        updateProjection();
        updateView();
    }

    public float getPixelsPerUnit() { return pixelsPerUnit; }

    /** Whether the position is rounded to the virtual pixel when the view is written; AUTO by default. */
    public void setPixelSnap(EPixelSnap pixelSnap) {
        this.pixelSnap = Objects.requireNonNull(pixelSnap, "pixel snap");
        updateView();
    }

    public EPixelSnap getPixelSnap() { return pixelSnap; }

    /** The rounding resolved now: ON, or AUTO with its window in INTEGER scale mode. */
    public boolean isPixelSnapped() {
        return pixelSnap == EPixelSnap.ON
                || (pixelSnap == EPixelSnap.AUTO && windowInfo.getScaleMode() == EScaleMode.INTEGER);
    }

    // An AUTO camera whose window changed mode since its last view writes it again (the views call it before each
    // display). The rounding is noted here too: an override of writeView without super is rewritten once only
    @Override
    public ShaderValue getView() {
        if (pixelSnap == EPixelSnap.AUTO && snapWritten != isPixelSnapped()) {
            updateView();
            snapWritten = isPixelSnapped();
        }
        return super.getView();
    }

    @Override
    public Matrix4f getViewMatrix() {
        getView();
        return super.getViewMatrix();
    }

    public Vector2f getCamPosRef() { return camPos; }
    public Vector2f getCamPosCopy() { return new Vector2f(camPos); }

    public void moveX(float value){
        setX(camPos.x + value);
    }

    public void moveY(float value){
        setY(camPos.y + value);
    }

    /** Moves by this many virtual pixels of the screen, whatever the zoom and the pixels per unit. */
    public void moveXinZoom(float value){
        setX(camPos.x + value / (zoomLevel.x * pixelsPerUnit));
    }

    /** Moves by this many virtual pixels of the screen, whatever the zoom and the pixels per unit. */
    public void moveYinZoom(float value){
        setY(camPos.y + value / (zoomLevel.y * pixelsPerUnit));
    }

    public void setPos(Vector2f newPos){
        setPos(newPos.x, newPos.y);
    }

    /**
     * Moves the top left corner of the view to this point of the world, in units; allocates nothing. The drawn
     * position ends ({@link #setDrawnViewCenter}).
     */
    public void setPos(float x, float y){
        camPos.x = x;
        camPos.y = y;
        drawn = false;

        updateView();
    }

    /**
     * What places this camera at each frame drawn ({@link #prepareFrame()}), null for none: the camera that follows
     * sets itself. One at a time.
     */
    public void setFrameHook(ICamera2DFrameHook hook) {
        frameHook = hook;
    }

    public ICamera2DFrameHook getFrameHook() {
        return frameHook;
    }

    /**
     * Called by each view that draws this camera, before its display: its frame hook places it, then the view is
     * refreshed (the AUTO rounding). Main thread of its engine.
     */
    public void prepareFrame() {
        if (frameHook != null)
            frameHook.beforeFrame(this);
        getView();
    }

    /**
     * Draws the view centered on this point of the world (units) until the next move of the camera ({@link #setPos},
     * {@link #setViewCenter}...): the matrix of the view, its rounding, what it culls and {@link #worldToScreen} /
     * {@link #screenToWorld} follow it, while the position kept ({@link #getCamPosRef}, {@link #getViewCenter}) stays
     * that of the tick. Set by a frame hook between two ticks; allocates nothing.
     */
    public void setDrawnViewCenter(float x, float y) {
        drawnPos.set(x - getViewWidth() * 0.5f, y - getViewHeight() * 0.5f);
        drawn = true;
        updateView();
    }

    /** Back to the view of the position kept, when a drawn position was set ({@link #setDrawnViewCenter}). */
    public void clearDrawnPosition() {
        if (!drawn)
            return;
        drawn = false;
        updateView();
    }

    /** Whether the view draws a drawn position ({@link #setDrawnViewCenter}) instead of the position kept. */
    public boolean isDrawnPosition() {
        return drawn;
    }

    /** The center of the view drawn now, in units: the drawn one when set, otherwise the kept one. */
    public Vector2f getDrawnViewCenter(Vector2f out) {
        if (!drawn)
            return getViewCenter(out);
        return out.set(drawnPos.x + getViewWidth() * 0.5f, drawnPos.y + getViewHeight() * 0.5f);
    }

    /** Width of the world seen by this camera, in units: the virtual width of its window / pixels per unit / zoom. */
    public float getViewWidth() {
        return windowInfo.getVirtualSizeRef().x / pixelsPerUnit / zoomLevel.x;
    }

    /** Height of the world seen by this camera, in units: the virtual height of its window / pixels per unit / zoom. */
    public float getViewHeight() {
        return windowInfo.getVirtualSizeRef().y / pixelsPerUnit / zoomLevel.y;
    }

    /**
     * Writes the point of the world at the center of the view, in units, into out and returns it. The rotation is
     * ignored (it turns the world around its origin), and so is the rounding of the view: this is the kept position.
     */
    public Vector2f getViewCenter(Vector2f out) {
        return out.set(camPos.x + getViewWidth() * 0.5f, camPos.y + getViewHeight() * 0.5f);
    }

    /**
     * Moves the camera so that this point of the world, in units, is at the center of the view (rotation ignored);
     * allocates nothing.
     */
    public void setViewCenter(float x, float y) {
        setPos(x - getViewWidth() * 0.5f, y - getViewHeight() * 0.5f);
    }

    public void setX(float x){
        camPos.x = x;
        drawn = false;

        updateView();
    }

    public void setY(float y){
        camPos.y = y;
        drawn = false;

        updateView();
    }

    public void setZoomLevel(float zoomLevel) {
        setZoomLevel(new Vector2f(zoomLevel, zoomLevel));
    }

    public void setZoomLevelX(float zoomLevel) {
        setZoomLevel(new Vector2f(zoomLevel, this.zoomLevel.y));
    }

    public void setZoomLevelY(float zoomLevel) {
        setZoomLevel(new Vector2f(this.zoomLevel.x, zoomLevel));
    }

    // Copied (then kept between the min and max levels): the vector given stays the caller's
    public void setZoomLevel(Vector2f newZoomLevel) {
        Vector2f previousZoom = new Vector2f(this.zoomLevel);
        Vector2f zoomLevel = new Vector2f(newZoomLevel);

        if (zoomLevel.x < minZoomLevel)
            zoomLevel.x = minZoomLevel;
        if (zoomLevel.x > maxZoomLevel)
            zoomLevel.x = maxZoomLevel;

        if (zoomLevel.y < minZoomLevel)
            zoomLevel.y = minZoomLevel;
        if (zoomLevel.y > maxZoomLevel)
            zoomLevel.y = maxZoomLevel;

        this.zoomLevel = zoomLevel;

        // The size of the view in units, before and after
        float viewWidth = windowInfo.getVirtualSizeRef().x / pixelsPerUnit;
        float viewHeight = windowInfo.getVirtualSizeRef().y / pixelsPerUnit;
        float previousWidth = viewWidth / previousZoom.x;
        float previousHeight = viewHeight / previousZoom.y;

        float newWidth = viewWidth / zoomLevel.x;
        float newHeight = viewHeight / zoomLevel.y;

        float dx = previousWidth - newWidth;
        float dy = previousHeight - newHeight;

        setPos(camPos.x + dx * zoomReference.x, camPos.y + dy * zoomReference.y);
    }

    // A copy: setZoomLevel changes it
    public Vector2f getZoomLevel() {
        return new Vector2f(zoomLevel);
    }

    /** The zoom of the width, without allocation. */
    public float getZoomLevelX() {
        return zoomLevel.x;
    }

    /** The zoom of the height, without allocation. */
    public float getZoomLevelY() {
        return zoomLevel.y;
    }

    public void setRotation(float newRotation){
        rotation = newRotation;
        updateView();
    }

    public float getRotation(){
        return rotation;
    }

    /**
     * Transform a position from screen coordinates (virtual pixels, the mouse) to world 2D coordinates, in units of
     * this camera (its pixels per unit, position, zoom and rotation, the rounding of the view included)
     *
     * @param position screen position
     * @return world position
     */
    public Vector2f transformPosition(Vector2f position){
        Vector4f computedPosition = ((Matrix4f) getView().getObject()).invert(new Matrix4f())
                .transform(new Vector4f(position.x / pixelsPerUnit, position.y / pixelsPerUnit, 0.0f, 1.0f),
                        new Vector4f());

        return new Vector2f(computedPosition.x, computedPosition.y);
    }

    /**
     * Writes where this point of the world (units) is on the screen into out and returns it: virtual pixels of the
     * window, origin at the top left, y downwards (the mouse), with or without invertView. Through the view as it is
     * drawn (rounding, zoom and rotation included); allocates nothing.
     */
    public Vector2f worldToScreen(float x, float y, Vector2f out) {
        Matrix4f view = writtenView();
        float screenX = (view.m00() * x + view.m10() * y + view.m30()) * pixelsPerUnit;
        float screenY = (view.m01() * x + view.m11() * y + view.m31()) * pixelsPerUnit;
        if (invertView)
            screenY = windowInfo.getVirtualSizeRef().y - screenY;

        return out.set(screenX, screenY);
    }

    /**
     * The inverse of worldToScreen: writes the point of the world (units) under this point of the screen (virtual
     * pixels, origin at the top left, y downwards) into out and returns it; allocates nothing. NaN for a flat view.
     */
    public Vector2f screenToWorld(float x, float y, Vector2f out) {
        Matrix4f view = writtenView();
        float viewX = x / pixelsPerUnit - view.m30();
        float viewY = (invertView ? windowInfo.getVirtualSizeRef().y - y : y) / pixelsPerUnit - view.m31();

        // The linear part of the view in the plane, [a c; b d], inverted
        float a = view.m00(), b = view.m01(), c = view.m10(), d = view.m11();
        float determinant = a * d - b * c;
        if (determinant == 0f)
            return out.set(Float.NaN, Float.NaN);

        return out.set((d * viewX - c * viewY) / determinant, (a * viewY - b * viewX) / determinant);
    }

    // The matrix of the view itself, the AUTO rounding refreshed: read it, don't change it (getViewMatrix copies it)
    private Matrix4f writtenView() {
        getView();
        return view;
    }

    // The same view: the zoom is copied as it is (setZoomLevel would zoom from 1 and move the copy around its reference)
    public Camera2D copy(){
        Camera2D copy = new Camera2D(windowInfo, camPos, invertView);
        copy.minZoomLevel = minZoomLevel;
        copy.maxZoomLevel = maxZoomLevel;
        copy.zoomReference.set(zoomReference);
        copy.zoomLevel = new Vector2f(zoomLevel);
        copy.rotation = rotation;
        copy.pixelSnap = pixelSnap;
        copy.pixelsPerUnit = pixelsPerUnit;
        copy.updateProjection();
        copy.updateView();

        return copy;
    }
}
