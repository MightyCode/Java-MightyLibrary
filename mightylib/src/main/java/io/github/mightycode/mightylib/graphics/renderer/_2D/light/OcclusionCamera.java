package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import org.joml.Vector2f;

/*
 * The camera of the occlusion image: the world units of its rectangle, without zoom, rotation nor rounding, y down
 * (its top row at the top of the image, as a view). It has no window: its view is the rectangle, its zoom is fixed.
 */
final class OcclusionCamera extends Camera2D {
    private float left;
    private float top;
    private float width;
    private float height;

    OcclusionCamera() {
        super(null, new Vector2f());
        setPixelSnap(EPixelSnap.OFF);
        setName("occlusion");
    }

    // The rectangle in occlusion pixels, at pixelsPerUnit of them in a unit
    void show(int x, int y, int pixelWidth, int pixelHeight, float pixelsPerUnit) {
        setPixelsPerUnit(pixelsPerUnit);
        left = x / pixelsPerUnit;
        top = y / pixelsPerUnit;
        width = pixelWidth / pixelsPerUnit;
        height = pixelHeight / pixelsPerUnit;
        setPos(left, top);
        updateProjection();
    }

    @Override
    protected void writeProjection() {
        if (width <= 0f || height <= 0f) {
            projection.identity();
            return;
        }
        // Units of the rectangle from its top left corner (the view moves them there)
        projection.setOrtho(0f, width, height, 0f, -10f, 10f);
    }

    @Override
    protected void writeView() {
        view.identity().translate(-left, -top, 0f);
    }

    @Override
    public float getViewWidth() {
        return width;
    }

    @Override
    public float getViewHeight() {
        return height;
    }

    @Override
    public void setZoomLevel(Vector2f newZoomLevel) {
        throw new UnsupportedOperationException("The camera of the occlusion image has no zoom");
    }

    @Override
    public Camera2D copy() {
        throw new UnsupportedOperationException("The camera of the occlusion image is not copied");
    }
}
