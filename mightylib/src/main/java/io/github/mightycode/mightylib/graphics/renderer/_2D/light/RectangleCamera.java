package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector2d;
import org.joml.Vector2f;

/*
 * A camera that shows, in an image, a rectangle of the view of another one (its place, its rounding, its zoom and its
 * rotation, by its own matrices): pixels as large, the view moved and made larger by the margins of the image. It has
 * no window: its screen is the image.
 */
abstract class RectangleCamera extends Camera2D {
    // The camera shown; null before the first drawing (the constructor of Camera2D writes the matrices)
    private Camera2D source;
    // Its matrices when the image was drawn
    private Matrix4f sourceView;
    private Matrix4f sourceProjection;
    private Vector2d point;
    private double[] linear;
    private int viewWidth;
    private int viewHeight;
    // The left top corner of the image in the view, in pixels
    private double x;
    private double y;
    private int width;
    private int height;

    RectangleCamera(String name) {
        super(null, new Vector2f());
        sourceView = new Matrix4f();
        sourceProjection = new Matrix4f();
        point = new Vector2d();
        linear = new double[4];
        setPixelSnap(EPixelSnap.OFF);
        setName(name);
    }

    // The rectangle of width x height pixels from (x, y), in the view of viewWidth x viewHeight pixels of the camera as
    // it is now
    final void show(Camera2D camera, int viewWidth, int viewHeight, double x, double y, int width, int height) {
        source = camera;
        sourceView.set((Matrix4fc) camera.getView().getObject());
        sourceProjection.set((Matrix4fc) camera.getProjection().getObject());
        this.viewWidth = viewWidth;
        this.viewHeight = viewHeight;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        // Both write the matrices again
        setPixelsPerUnit(camera.getPixelsPerUnit());
        setRotation(camera.getRotation());
        // The corner of the image, turned as the world is; with y up (invertView) it is the bottom one
        double cornerY = sourceProjection.m11() > 0f ? viewHeight - y - height : y;
        setPos((float) ((x / getPixelsPerUnit() - sourceView.m30()) / getZoomLevelX()),
                (float) ((cornerY / getPixelsPerUnit() - sourceView.m31()) / getZoomLevelY()));
    }

    @Override
    protected void writeProjection() {
        if (source == null || width <= 0 || height <= 0) {
            projection.identity();
            return;
        }
        // The clip space of the view, moved and scaled to the rectangle; the matrix itself for the rectangle of the
        // view. Moved by whole pixels, only the rounding of a vertex by the card (1/256 of a pixel) can differ
        float scaleX = viewWidth / (float) width;
        float scaleY = viewHeight / (float) height;
        projection.translation((float) ((viewWidth - 2.0 * x - width) / width),
                (float) ((height + 2.0 * y - viewHeight) / height), 0f).scale(scaleX, scaleY, 1f).mul(sourceProjection);
    }

    @Override
    protected void writeView() {
        if (source == null)
            view.identity();
        else
            view.set(sourceView);
    }

    // Where a point of the world is in the image, in texels, y up from its bottom row
    final Vector2f toTexel(float worldX, float worldY, Vector2f out) {
        OcclusionRect.ToPixel(sourceView, sourceProjection, worldX, worldY, viewWidth, viewHeight, point);
        return out.set((float) (point.x - x), (float) (height - (point.y - y)));
    }

    // The screen of a drawer that chooses what it draws: the image, its margins included
    @Override
    public Vector2f worldToScreen(float worldX, float worldY, Vector2f out) {
        OcclusionRect.ToPixel(sourceView, sourceProjection, worldX, worldY, viewWidth, viewHeight, point);
        return out.set((float) (point.x - x), (float) (point.y - y));
    }

    @Override
    public Vector2f screenToWorld(float screenX, float screenY, Vector2f out) {
        OcclusionRect.FromPixel(sourceView, sourceProjection, screenX + x, screenY + y, viewWidth,
                viewHeight, linear, point);
        return out.set((float) point.x, (float) point.y);
    }

    @Override
    public float getViewWidth() {
        return width / getPixelsPerUnit() / getZoomLevelX();
    }

    @Override
    public float getViewHeight() {
        return height / getPixelsPerUnit() / getZoomLevelY();
    }

    // Read for the matrices of a game that are not flat ones only: what is culled around the center of the view
    @Override
    public Vector2f getDrawnViewCenter(Vector2f out) {
        return source == null ? super.getDrawnViewCenter(out) : source.getDrawnViewCenter(out);
    }

    @Override
    public Vector2f getZoomLevel() {
        return new Vector2f(getZoomLevelX(), getZoomLevelY());
    }

    @Override
    public float getZoomLevelX() {
        return source == null ? 1f : source.getZoomLevelX();
    }

    @Override
    public float getZoomLevelY() {
        return source == null ? 1f : source.getZoomLevelY();
    }

    @Override
    public boolean isPixelSnapped() {
        return source != null && source.isPixelSnapped();
    }

    @Override
    public float getSurfacePixelsPerUnitX() {
        return source == null ? 1f : source.getSurfacePixelsPerUnitX();
    }

    @Override
    public float getSurfacePixelsPerUnitY() {
        return source == null ? 1f : source.getSurfacePixelsPerUnitY();
    }

    // A shape rounded in the world is rounded the same in the image
    @Override
    public Vector2f snapToPixel(Vector2f snapped) {
        return source == null ? snapped : source.snapToPixel(snapped);
    }

    @Override
    public void setZoomLevel(Vector2f newZoomLevel) {
        throw new UnsupportedOperationException("The camera of an image has the zoom of the one it shows");
    }

    @Override
    public Camera2D copy() {
        throw new UnsupportedOperationException("The camera of an image is not copied");
    }
}
