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
 * No allocation, one per renderer (its vector is reused).
 */
final class SlicePlacement {
    private final Vector2f center = new Vector2f();

    /**
     * Writes the position of the slice, in units, for the view this camera draws now; the offset alone for a camera
     * that is not in 2D.
     * @param position of the left top corner of the map, in units
     * @param scale of the map
     */
    Vector3f place(TileMap map, TileMapSlice slice, Camera camera, Vector3fc position, Vector3fc scale, Vector3f out) {
        float pixelsPerUnit = map.pixelsPerUnit();
        double unitX = (double) scale.x() / pixelsPerUnit, unitY = (double) scale.y() / pixelsPerUnit;
        double x = position.x() + slice.offsetX() * unitX, y = position.y() + slice.offsetY() * unitY;

        if (camera instanceof Camera2D && (slice.parallaxX() != 1 || slice.parallaxY() != 1)) {
            Camera2D camera2D = (Camera2D) camera;
            // The view as it is written, its AUTO rounding refreshed
            Matrix4f view = (Matrix4f) camera2D.getView().getObject();
            boolean snapped = camera2D.isPixelSnapped();
            camera2D.getDrawnViewCenter(center);

            float zoomX = camera2D.getZoomLevelX(), zoomY = camera2D.getZoomLevelY();
            float cameraPixels = camera2D.getPixelsPerUnit();
            x = Axis(x, position.x() + map.parallaxOriginX() * unitX, slice.parallaxX(), center.x,
                    camera2D.getViewWidth(), -(double) view.m30() / zoomX,
                    snapped ? (double) cameraPixels * zoomX : 0);
            y = Axis(y, position.y() + map.parallaxOriginY() * unitY, slice.parallaxY(), center.y,
                    camera2D.getViewHeight(), -(double) view.m31() / zoomY,
                    snapped ? (double) cameraPixels * zoomY : 0);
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
        return written + Math.floor(onScreen * pixelsPerUnit + 0.5) / pixelsPerUnit;
    }
}
