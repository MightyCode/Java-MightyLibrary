package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;

/*
 * The rectangle of the world the occlusion image covers, without GL, in occlusion pixels (world units x the pixels per
 * unit of the camera of the lighting, y down): the box of the view of the camera (the bounding box of the view turned
 * back when the camera turns: Camera2D turns the world around its origin) and the boxes of the visible lights with
 * shadows, rounded out to whole pixels. A side above the limit is cut around the view (centered on it when the view
 * itself is larger).
 */
final class OcclusionRect {
    private final Vector2f center = new Vector2f();
    private float pixelsPerUnit = 1f;
    // The view, then the view and the lights, in world units
    private float viewMinX;
    private float viewMinY;
    private float viewMaxX;
    private float viewMaxY;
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
        camera.getDrawnViewCenter(center);
        view(center.x, center.y, camera.getViewWidth(), camera.getViewHeight(), camera.getRotation(),
                camera.getPixelsPerUnit());
    }

    // A view centered on (centerX, centerY) of width x height units, of a camera turned by rotation (radians)
    void view(float centerX, float centerY, float viewWidth, float viewHeight, float rotation, float pixels) {
        pixelsPerUnit = pixels;
        float halfWidth = viewWidth * 0.5f;
        float halfHeight = viewHeight * 0.5f;
        if (rotation == 0f) {
            viewMinX = centerX - halfWidth;
            viewMaxX = centerX + halfWidth;
            viewMinY = centerY - halfHeight;
            viewMaxY = centerY + halfHeight;
        } else {
            // The world point p is seen where R(rotation) p is in the view: the view turned back by -rotation
            float cos = (float) Math.cos(rotation);
            float sin = (float) Math.sin(rotation);
            float cx = cos * centerX + sin * centerY;
            float cy = -sin * centerX + cos * centerY;
            float extentX = Math.abs(cos) * halfWidth + Math.abs(sin) * halfHeight;
            float extentY = Math.abs(sin) * halfWidth + Math.abs(cos) * halfHeight;
            viewMinX = cx - extentX;
            viewMaxX = cx + extentX;
            viewMinY = cy - extentY;
            viewMaxY = cy + extentY;
        }
        minX = viewMinX;
        minY = viewMinY;
        maxX = viewMaxX;
        maxY = viewMaxY;
    }

    // Whether a box in world units touches the view (a light with shadows that can light it)
    boolean touchesView(float boxMinX, float boxMinY, float boxMaxX, float boxMaxY) {
        return boxMaxX >= viewMinX && boxMinX <= viewMaxX && boxMaxY >= viewMinY && boxMinY <= viewMaxY;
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
        long viewLeft = (long) Math.floor(viewMinX * pixelsPerUnit);
        long viewRight = (long) Math.ceil(viewMaxX * pixelsPerUnit);
        long viewTop = (long) Math.floor(viewMinY * pixelsPerUnit);
        long viewBottom = (long) Math.ceil(viewMaxY * pixelsPerUnit);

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
