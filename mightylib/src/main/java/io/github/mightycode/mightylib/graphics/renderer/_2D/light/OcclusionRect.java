package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.internal.ViewBox;

/*
 * The rectangle of the world the occlusion image covers, without GL, in occlusion pixels (world units x the pixels per
 * unit of the camera of the lighting, y down): the box of the view of the camera (ViewBox) and the boxes of the visible
 * lights with shadows, rounded out to whole pixels. A side above the limit is cut around the view (centered on it when
 * the view itself is larger).
 */
final class OcclusionRect {
    private final ViewBox view = new ViewBox();
    private float pixelsPerUnit = 1f;
    // The view and the lights, in world units
    private float minX;
    private float minY;
    private float maxX;
    private float maxY;

    // The result of finish: left, top, width, height in occlusion pixels
    private int x;
    private int y;
    private int width;
    private int height;
    private boolean cut;

    // The view drawn now by the camera
    void viewOf(Camera2D camera) {
        view.viewOf(camera);
        startAtView(camera.getPixelsPerUnit());
    }

    // A view centered on (centerX, centerY) of width x height units, of a camera turned by rotation (radians)
    void view(float centerX, float centerY, float viewWidth, float viewHeight, float rotation, float pixels) {
        view.view(centerX, centerY, viewWidth, viewHeight, rotation);
        startAtView(pixels);
    }

    // The rectangle of the view alone, before the lights
    private void startAtView(float pixels) {
        pixelsPerUnit = pixels;
        minX = view.minX();
        minY = view.minY();
        maxX = view.maxX();
        maxY = view.maxY();
    }

    // Whether a box in world units touches the view (a light with shadows that can light it)
    boolean touchesView(float boxMinX, float boxMinY, float boxMaxX, float boxMaxY) {
        return view.touches(boxMinX, boxMinY, boxMaxX, boxMaxY, 0f);
    }

    // Grows the rectangle to a box in world units
    void include(float boxMinX, float boxMinY, float boxMaxX, float boxMaxY) {
        minX = Math.min(minX, boxMinX);
        minY = Math.min(minY, boxMinY);
        maxX = Math.max(maxX, boxMaxX);
        maxY = Math.max(maxY, boxMaxY);
    }

    // Rounds the rectangle to whole pixels, each side cut to limit pixels at most: true when it was cut
    boolean finish(int limit) {
        if (limit <= 0)
            throw new IllegalArgumentException("The limit of the occlusion image is more than 0: " + limit);

        long left = (long) Math.floor(minX * pixelsPerUnit);
        long right = (long) Math.ceil(maxX * pixelsPerUnit);
        long top = (long) Math.floor(minY * pixelsPerUnit);
        long bottom = (long) Math.ceil(maxY * pixelsPerUnit);
        long viewLeft = (long) Math.floor(view.minX() * pixelsPerUnit);
        long viewRight = (long) Math.ceil(view.maxX() * pixelsPerUnit);
        long viewTop = (long) Math.floor(view.minY() * pixelsPerUnit);
        long viewBottom = (long) Math.ceil(view.maxY() * pixelsPerUnit);

        cut = false;
        long[] side = {left, right};
        if (Cut(side, viewLeft, viewRight, limit))
            cut = true;
        x = (int) side[0];
        width = (int) Math.max(1, side[1] - side[0]);
        side[0] = top;
        side[1] = bottom;
        if (Cut(side, viewTop, viewBottom, limit))
            cut = true;
        y = (int) side[0];
        height = (int) Math.max(1, side[1] - side[0]);
        return cut;
    }

    // One side [from, to] cut to limit pixels around the view [viewFrom, viewTo]: the view kept whole when it fits
    private static boolean Cut(long[] side, long viewFrom, long viewTo, int limit) {
        if (side[1] - side[0] <= limit)
            return false;

        long viewSize = viewTo - viewFrom;
        if (viewSize >= limit) {
            long from = viewFrom + (viewSize - limit) / 2;
            side[0] = from;
            side[1] = from + limit;
            return true;
        }
        // As much of the lights as fits, the same on both sides of the view
        long extra = limit - viewSize;
        long before = Math.min(viewFrom - side[0], extra / 2);
        long after = Math.min(side[1] - viewTo, extra - before);
        before = Math.min(viewFrom - side[0], extra - after);
        side[0] = viewFrom - before;
        side[1] = viewTo + after;
        return true;
    }

    float pixelsPerUnit() {
        return pixelsPerUnit;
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

    boolean isCut() {
        return cut;
    }
}
