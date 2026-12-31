package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector2d;
import org.joml.Vector2i;

/*
 * Where the pixels of the light image are under the surface of the view, without GL. The image has the virtual size of
 * the view; under a finer surface (scale pixels of it per virtual pixel), the view moves by a part of a virtual pixel:
 * the image is drawn for that view moved to the nearest whole pixel, so that its pixels stay on the same places of the
 * world, and read moved back by the same part. A margin of a pixel on each side holds what this move shows. With a
 * scale of 1: no margin, no move.
 */
final class LightGrid {
    // A place this close to a pixel of the surface is on it: a rounded view is, but for the rounding of its matrices
    private static final double CLOSE = 1.0 / 64;

    private final Matrix4f view = new Matrix4f();
    private final Matrix4f projection = new Matrix4f();
    private final Vector2d origin = new Vector2d();
    private final Vector2i readOffset = new Vector2i();
    private int viewWidth = 1;
    private int viewHeight = 1;
    private int scale = 1;
    // In pixels of the image, y down: from the view to the nearest whole pixel, -0.5 to 0.5
    private double moveX;
    private double moveY;

    // The virtual size of the view, and the pixels of its surface per virtual pixel
    void resize(int viewWidth, int viewHeight, int scale) {
        this.viewWidth = viewWidth;
        this.viewHeight = viewHeight;
        this.scale = Math.max(1, scale);
    }

    // For the view of the camera as it is now
    void place(Camera2D camera) {
        moveX = 0;
        moveY = 0;
        if (scale > 1) {
            view.set((Matrix4fc) camera.getView().getObject());
            projection.set((Matrix4fc) camera.getProjection().getObject());
            // Not a flat view (a perspective): its points do not move together
            if (projection.m03() == 0f && projection.m13() == 0f && projection.m23() == 0f)
                moveToPixel();
        }
        // Read by gl_FragCoord, y up
        readOffset.set((int) Math.round(scale * (margin() + moveX)), (int) Math.round(scale * (margin() - moveY)));
    }

    // The origin of the world on a whole pixel, and with it every point that is a whole number of pixels away
    private void moveToPixel() {
        OcclusionRect.ToPixel(view, projection, 0, 0, viewWidth, viewHeight, origin);
        if (!Double.isFinite(origin.x) || !Double.isFinite(origin.y))
            return;

        double x = onSurface(origin.x);
        double y = onSurface(origin.y);
        moveX = Nearest(x, projection.m00() < 0f) - x;
        moveY = Nearest(y, projection.m11() > 0f) - y;
    }

    private double onSurface(double pixel) {
        double rounded = Math.rint(pixel * scale) / scale;
        return Math.abs(rounded - pixel) < CLOSE ? rounded : pixel;
    }

    // The rounding of the place of a camera (Camera2D.snapToPixel), whose view goes the other way: a half goes down,
    // up on an axis turned over
    private static double Nearest(double pixel, boolean turnedOver) {
        return turnedOver ? Math.floor(pixel + 0.5) : Math.ceil(pixel - 0.5);
    }

    int viewWidth() {
        return viewWidth;
    }

    int viewHeight() {
        return viewHeight;
    }

    // Pixels of the surface that read one pixel of the image, on each axis
    int scale() {
        return scale;
    }

    // Pixels of the image around the view, on each side
    int margin() {
        return scale > 1 ? 1 : 0;
    }

    // The size of the image
    int width() {
        return viewWidth + 2 * margin();
    }

    int height() {
        return viewHeight + 2 * margin();
    }

    double moveX() {
        return moveX;
    }

    double moveY() {
        return moveY;
    }

    // What utils/lightPixel.glsl adds to the pixel of the surface before dividing it by the scale: only read by the
    // caller
    Vector2i readOffset() {
        return readOffset;
    }
}
