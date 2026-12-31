package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector2d;
import org.joml.Vector2f;

/*
 * The camera of the occlusion image: the camera of the lighting (its place, its rounding, its zoom and its rotation,
 * by its own matrices), its view made larger by the margins of the image. A shape drawn by both covers the same pixels
 * of the view, whatever the zoom. It has no window: its screen is the rectangle of the image.
 */
final class OcclusionCamera extends Camera2D {
    // The camera of the lighting; null before the first drawing (the constructor of Camera2D writes the matrices)
    private Camera2D source;
    // Its matrices when the image was drawn
    private Matrix4f sourceView;
    private Matrix4f sourceProjection;
    private Vector2d point;
    private double[] linear;
    private int viewWidth;
    private int viewHeight;
    private int x;
    private int y;
    private int width;
    private int height;

    OcclusionCamera() {
        super(null, new Vector2f());
        sourceView = new Matrix4f();
        sourceProjection = new Matrix4f();
        point = new Vector2d();
        linear = new double[4];
        setPixelSnap(EPixelSnap.OFF);
        setName("occlusion");
    }

    // The rectangle, seen by the camera of the lighting as it is now
    void show(Camera2D camera, OcclusionRect rect) {
        source = camera;
        sourceView.set((Matrix4fc) camera.getView().getObject());
        sourceProjection.set((Matrix4fc) camera.getProjection().getObject());
        viewWidth = rect.viewWidth();
        viewHeight = rect.viewHeight();
        x = rect.x();
        y = rect.y();
        width = rect.width();
        height = rect.height();
        // Both write the matrices again
        setPixelsPerUnit(camera.getPixelsPerUnit());
        setRotation(camera.getRotation());
        // The corner of the image, turned as the world is; with y up (invertView) it is the bottom one
        int cornerY = sourceProjection.m11() > 0f ? viewHeight - y - height : y;
        setPos((x / getPixelsPerUnit() - sourceView.m30()) / getZoomLevelX(),
                (cornerY / getPixelsPerUnit() - sourceView.m31()) / getZoomLevelY());
    }

    @Override
    protected void writeProjection() {
        if (source == null || width <= 0 || height <= 0) {
            projection.identity();
            return;
        }
        // The clip space of the view, moved and scaled to the rectangle; the matrix itself without a margin. Moved by
        // whole pixels: only the rounding of a vertex by the card (1/256 of a pixel) can differ from the view
        float scaleX = viewWidth / (float) width;
        float scaleY = viewHeight / (float) height;
        projection.translation((viewWidth - 2f * x - width) / width, (height + 2f * y - viewHeight) / height,
                0f).scale(scaleX, scaleY, 1f).mul(sourceProjection);
    }

    @Override
    protected void writeView() {
        if (source == null)
            view.identity();
        else
            view.set(sourceView);
    }

    // Where a point of the world is in the image, in texels, y up from its bottom row
    Vector2f toTexel(float worldX, float worldY, Vector2f out) {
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
        OcclusionRect.FromPixel(sourceView, sourceProjection, (double) screenX + x, (double) screenY + y, viewWidth,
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
        throw new UnsupportedOperationException("The camera of the occlusion image has the zoom of its lighting");
    }

    @Override
    public Camera2D copy() {
        throw new UnsupportedOperationException("The camera of the occlusion image is not copied");
    }
}
