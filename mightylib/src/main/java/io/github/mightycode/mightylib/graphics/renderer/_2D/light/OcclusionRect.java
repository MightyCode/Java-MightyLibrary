package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.internal.ViewBox;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector2d;

/*
 * The rectangle the occlusion image covers, without GL, in pixels of the view, that of the light image, whose margin is
 * in it (LightGrid; 0, 0: its top left corner, y down;
 * negative in the margin before it): the view and, around it, the boxes on the screen of the visible lights with
 * shadows. Its margins are whole pixels: a pixel of the image is a pixel of the view, whatever the zoom, the rotation
 * and the place of the camera. A side above the limit is cut around the view (centered on it when the view itself is
 * larger). It knows also the box of the world it shows, for the cells of the grids to draw.
 */
final class OcclusionRect {
    // A place on the screen is rounded to this part of a pixel, as the card does for a vertex: the rounding of the
    // matrices never adds a pixel, nor moves a light off the corner of a pixel
    static final double STEPS = 256.0;

    private final ViewBox view = new ViewBox();
    private final Matrix4f viewMatrix = new Matrix4f();
    private final Matrix4f projection = new Matrix4f();
    private final Vector2d point = new Vector2d();
    private final double[] linear = new double[4];
    private int viewWidth = 1;
    private int viewHeight = 1;
    private float pixelsPerUnit = 1f;
    private float zoom = 1f;
    // The view and the lights, in pixels of the view
    private double minX;
    private double minY;
    private double maxX;
    private double maxY;
    // The box of the last one put on the screen
    private double boxLeft;
    private double boxTop;
    private double boxRight;
    private double boxBottom;
    // The view and the lights in the world: the box shown by a view that is not flat (a perspective)
    private double worldLeft;
    private double worldTop;
    private double worldRight;
    private double worldBottom;

    // The result of finish: left, top, width, height in pixels of the view
    private int x;
    private int y;
    private int width;
    private int height;
    private boolean cut;
    // The box of the world shown, in world units x the pixels per unit, rounded out
    private int gridX;
    private int gridY;
    private int gridWidth;
    private int gridHeight;

    // The view drawn now by the camera, width x height pixels: the rectangle of the view alone, before the lights
    void viewOf(Camera2D camera, int width, int height) {
        view.viewOf(camera);
        viewMatrix.set((Matrix4fc) camera.getView().getObject());
        projection.set((Matrix4fc) camera.getProjection().getObject());
        viewWidth = width;
        viewHeight = height;
        pixelsPerUnit = camera.getPixelsPerUnit();
        // Not the same along x and y: the one that keeps the areas
        zoom = (float) Math.sqrt((double) camera.getZoomLevelX() * camera.getZoomLevelY());
        minX = 0;
        minY = 0;
        maxX = width;
        maxY = height;
        worldLeft = view.minX();
        worldTop = view.minY();
        worldRight = view.maxX();
        worldBottom = view.maxY();
    }

    // Whether a box in world units touches the view (a light with shadows that can light it): on the axes of the
    // world, then on those of the screen
    boolean touchesView(float boxMinX, float boxMinY, float boxMaxX, float boxMaxY) {
        if (!view.touches(boxMinX, boxMinY, boxMaxX, boxMaxY, 0f))
            return false;
        toScreen(boxMinX, boxMinY, boxMaxX, boxMaxY);
        return boxRight >= 0 && boxLeft <= viewWidth && boxBottom >= 0 && boxTop <= viewHeight;
    }

    // Grows the rectangle to a box in world units
    void include(float boxMinX, float boxMinY, float boxMaxX, float boxMaxY) {
        toScreen(boxMinX, boxMinY, boxMaxX, boxMaxY);
        minX = Math.min(minX, boxLeft);
        minY = Math.min(minY, boxTop);
        maxX = Math.max(maxX, boxRight);
        maxY = Math.max(maxY, boxBottom);
        worldLeft = Math.min(worldLeft, boxMinX);
        worldTop = Math.min(worldTop, boxMinY);
        worldRight = Math.max(worldRight, boxMaxX);
        worldBottom = Math.max(worldBottom, boxMaxY);
    }

    // The box on the screen of the four corners of a box of the world
    private void toScreen(float boxMinX, float boxMinY, float boxMaxX, float boxMaxY) {
        boxLeft = Double.POSITIVE_INFINITY;
        boxTop = Double.POSITIVE_INFINITY;
        boxRight = Double.NEGATIVE_INFINITY;
        boxBottom = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < 4; ++i) {
            ToPixel(viewMatrix, projection, (i & 1) == 0 ? boxMinX : boxMaxX, (i & 2) == 0 ? boxMinY : boxMaxY,
                    viewWidth, viewHeight, point);
            boxLeft = Math.min(boxLeft, point.x);
            boxTop = Math.min(boxTop, point.y);
            boxRight = Math.max(boxRight, point.x);
            boxBottom = Math.max(boxBottom, point.y);
        }
    }

    // Where a point of the world is in a target of width x height pixels, from its top left corner
    static void ToPixel(Matrix4fc view, Matrix4fc projection, double x, double y, int width, int height,
                        Vector2d out) {
        // The view first: far from the origin, it brings the point near 0 before anything is rounded
        double viewX = view.m00() * x + view.m10() * y + view.m30();
        double viewY = view.m01() * x + view.m11() * y + view.m31();
        double viewZ = view.m02() * x + view.m12() * y + view.m32();
        double w = projection.m03() * viewX + projection.m13() * viewY + projection.m23() * viewZ + projection.m33();
        double clipX = (projection.m00() * viewX + projection.m10() * viewY + projection.m20() * viewZ
                + projection.m30()) / w;
        double clipY = (projection.m01() * viewX + projection.m11() * viewY + projection.m21() * viewZ
                + projection.m31()) / w;
        out.set(Math.rint((clipX + 1.0) * 0.5 * width * STEPS) / STEPS,
                Math.rint((1.0 - clipY) * 0.5 * height * STEPS) / STEPS);
    }

    // The inverse of ToPixel for a flat view, not rounded: NaN when the view is a line or a point. linear: 4 values
    // written over
    static void FromPixel(Matrix4fc view, Matrix4fc projection, double pixelX, double pixelY, int width, int height,
                          double[] linear, Vector2d out) {
        Linear(view, projection, width, height, linear);
        double determinant = linear[0] * linear[3] - linear[1] * linear[2];
        if (determinant == 0) {
            out.set(Double.NaN, Double.NaN);
            return;
        }
        ToPixel(view, projection, 0, 0, width, height, out);
        double x = pixelX - out.x;
        double y = pixelY - out.y;
        out.set((linear[3] * x - linear[2] * y) / determinant, (linear[0] * y - linear[1] * x) / determinant);
    }

    // What one unit of the world along x (a, b) then along y (c, d) makes in pixels, for a flat view
    private static void Linear(Matrix4fc view, Matrix4fc projection, int width, int height, double[] out) {
        double halfWidth = width * 0.5;
        double halfHeight = height * 0.5;
        out[0] = (projection.m00() * view.m00() + projection.m10() * view.m01()) * halfWidth;
        out[1] = -(projection.m01() * view.m00() + projection.m11() * view.m01()) * halfHeight;
        out[2] = (projection.m00() * view.m10() + projection.m10() * view.m11()) * halfWidth;
        out[3] = -(projection.m01() * view.m10() + projection.m11() * view.m11()) * halfHeight;
    }

    // Rounds the rectangle to whole pixels, each side cut to limit pixels at most: true when it was cut
    boolean finish(int limit) {
        if (limit <= 0)
            throw new IllegalArgumentException("The limit of the occlusion image is more than 0: " + limit);

        cut = false;
        long[] side = {(long) Math.floor(minX), (long) Math.ceil(maxX)};
        if (Cut(side, viewWidth, limit))
            cut = true;
        x = (int) side[0];
        width = (int) Math.max(1, side[1] - side[0]);
        side[0] = (long) Math.floor(minY);
        side[1] = (long) Math.ceil(maxY);
        if (Cut(side, viewHeight, limit))
            cut = true;
        y = (int) side[0];
        height = (int) Math.max(1, side[1] - side[0]);
        findWorldBox();
        return cut;
    }

    // One side [from, to] cut to limit pixels around the view [0, viewSize]: the view kept whole when it fits
    private static boolean Cut(long[] side, long viewSize, int limit) {
        if (side[1] - side[0] <= limit)
            return false;

        if (viewSize >= limit) {
            long from = (viewSize - limit) / 2;
            side[0] = from;
            side[1] = from + limit;
            return true;
        }
        // As much of the lights as fits, the same on both sides of the view
        long extra = limit - viewSize;
        long before = Math.min(-side[0], extra / 2);
        long after = Math.min(side[1] - viewSize, extra - before);
        before = Math.min(-side[0], extra - after);
        side[0] = -before;
        side[1] = viewSize + after;
        return true;
    }

    // The box of the world under the rectangle: its four corners turned back
    private void findWorldBox() {
        FromPixel(viewMatrix, projection, x + width * 0.5, y + height * 0.5, viewWidth, viewHeight, linear, point);
        double determinant = linear[0] * linear[3] - linear[1] * linear[2];
        boolean flat = projection.m03() == 0f && projection.m13() == 0f && projection.m23() == 0f;
        double left = worldLeft;
        double top = worldTop;
        double right = worldRight;
        double bottom = worldBottom;
        if (flat && determinant != 0 && Double.isFinite(determinant)) {
            double halfX = (Math.abs(linear[3]) * width + Math.abs(linear[2]) * height) * 0.5 / Math.abs(determinant);
            double halfY = (Math.abs(linear[1]) * width + Math.abs(linear[0]) * height) * 0.5 / Math.abs(determinant);
            left = point.x - halfX;
            top = point.y - halfY;
            right = point.x + halfX;
            bottom = point.y + halfY;
        }
        gridX = Whole(Math.floor(left * pixelsPerUnit));
        gridY = Whole(Math.floor(top * pixelsPerUnit));
        gridWidth = Math.max(1, Whole(Math.ceil(right * pixelsPerUnit)) - gridX);
        gridHeight = Math.max(1, Whole(Math.ceil(bottom * pixelsPerUnit)) - gridY);
    }

    // In the int range, half of it so that a size does not overflow
    private static int Whole(double value) {
        return (int) Math.max(Integer.MIN_VALUE / 2.0, Math.min(Integer.MAX_VALUE / 2.0, value));
    }

    // The pixels per unit of the camera, at zoom 1
    float pixelsPerUnit() {
        return pixelsPerUnit;
    }

    // Pixels of the view per pixel at zoom 1
    float zoom() {
        return zoom;
    }

    int viewWidth() {
        return viewWidth;
    }

    int viewHeight() {
        return viewHeight;
    }

    int x() {
        return x;
    }

    int y() {
        return y;
    }

    int width() {
        return width;
    }

    int height() {
        return height;
    }

    int gridX() {
        return gridX;
    }

    int gridY() {
        return gridY;
    }

    int gridWidth() {
        return gridWidth;
    }

    int gridHeight() {
        return gridHeight;
    }

    boolean isCut() {
        return cut;
    }
}
