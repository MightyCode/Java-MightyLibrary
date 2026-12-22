package io.github.mightycode.mightylib.graphics.game;

import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapSlice;
import io.github.mightycode.mightylib.scenes.camera.Camera;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/*
 * Where a slice of a map is drawn: the position of the map, the offset of the slice, and its parallax, the formula of
 * Tiled: a layer of factor f is shifted by (1 - f) x (center of the view - origin of the parallax of the map). The
 * origin follows the position of the map: rooms placed side by side keep each their background.
 *
 * With a camera that rounds its view to the pixel, a slice in parallax is rounded on the screen, not in the world: the
 * camera moves by whole pixels while the shift moves by fractions, so a rounded shift would go back and forth.
 *
 * A turned camera turns the world around its origin: the center of the view is then the point of the world seen there,
 * from the view as it is written (its rounding included). The axes of the map are not those of the screen: the slice
 * is not rounded.
 * No allocation, one per renderer (its vector is reused).
 */
final class SlicePlacement {
    // Added before the rounding of a place on the screen: one that falls on a half pixel, up to the errors of the
    // computation, always goes to the same side (a fixed layer in a view of an odd size)
    private static final double HALF_PIXEL_BIAS = 1e-6;

    private final Vector2f center = new Vector2f();
    // Those of the map drawn, kept while a version reloaded is not drawn yet
    private float mapPixelsPerUnit = 1;
    private float originX, originY;

    // Takes the pixels per unit and the origin of the parallax of the map as they are now
    void follow(TileMap map) {
        mapPixelsPerUnit = map.pixelsPerUnit();
        originX = map.parallaxOriginX();
        originY = map.parallaxOriginY();
    }

    // Pixels of the map followed per unit
    float pixelsPerUnit() {
        return mapPixelsPerUnit;
    }

    /**
     * Writes the position of the slice of the map followed, in units, for the view this camera draws now; the offset
     * alone for a camera that is not in 2D.
     * @param position of the left top corner of the map, in units
     * @param scale of the map
     */
    Vector3f place(TileMapSlice slice, Camera camera, Vector3fc position, Vector3fc scale, Vector3f out) {
        double unitX = (double) scale.x() / mapPixelsPerUnit, unitY = (double) scale.y() / mapPixelsPerUnit;
        double x = position.x() + slice.offsetX() * unitX, y = position.y() + slice.offsetY() * unitY;

        if (camera instanceof Camera2D && (slice.parallaxX() != 1 || slice.parallaxY() != 1)) {
            Camera2D camera2D = (Camera2D) camera;
            // The view as it is written, its AUTO rounding refreshed
            Matrix4f view = (Matrix4f) camera2D.getView().getObject();
            float zoomX = camera2D.getZoomLevelX(), zoomY = camera2D.getZoomLevelY();
            double writtenX = -(double) view.m30() / zoomX, writtenY = -(double) view.m31() / zoomY;
            double worldOriginX = position.x() + originX * unitX, worldOriginY = position.y() + originY * unitY;

            if (camera2D.getRotation() != 0) {
                double cos = (double) view.m00() / zoomX, sin = (double) view.m01() / zoomY;
                double turnedX = writtenX + camera2D.getViewWidth() * 0.5;
                double turnedY = writtenY + camera2D.getViewHeight() * 0.5;
                x = Axis(x, worldOriginX, slice.parallaxX(), turnedX * cos + turnedY * sin, 0, 0, 0);
                y = Axis(y, worldOriginY, slice.parallaxY(), turnedY * cos - turnedX * sin, 0, 0, 0);
            } else {
                boolean snapped = camera2D.isPixelSnapped();
                float cameraPixels = camera2D.getPixelsPerUnit();
                camera2D.getDrawnViewCenter(center);
                x = Axis(x, worldOriginX, slice.parallaxX(), center.x, camera2D.getViewWidth(), writtenX,
                        snapped ? (double) cameraPixels * zoomX : 0);
                y = Axis(y, worldOriginY, slice.parallaxY(), center.y, camera2D.getViewHeight(), writtenY,
                        snapped ? (double) cameraPixels * zoomY : 0);
            }
        }

        return out.set((float) x, (float) y, position.z());
    }

    /**
     * One axis, in units.
     * @param placed where the slice is without parallax
     * @param origin of the parallax, in the world
     * @param center of the view drawn, before its rounding
     * @param viewSize what the view covers
     * @param written translation of the view as written (its left or top side), rounded
     * @param pixelsPerUnit of the screen when the view is rounded (its step is 1 / pixelsPerUnit), 0 when it is not
     */
    static double Axis(double placed, double origin, float factor, double center, double viewSize, double written,
                       double pixelsPerUnit) {
        // Moves with the map: not rounded again, it would shake against the other layers
        if (factor == 1)
            return placed;

        double position = placed + (1.0 - factor) * (center - origin);
        if (pixelsPerUnit == 0)
            return position;

        double onScreen = position - (center - viewSize * 0.5);
        return written + Math.floor(onScreen * pixelsPerUnit + 0.5 + HALF_PIXEL_BIAS) / pixelsPerUnit;
    }
}
