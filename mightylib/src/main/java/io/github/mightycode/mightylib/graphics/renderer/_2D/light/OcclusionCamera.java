package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;

/*
 * The camera of the occlusion image: the camera of the light image, its view made larger by whole pixels, the margins
 * of the rectangle. A shape drawn by both covers the same pixels, whatever the zoom.
 */
final class OcclusionCamera extends RectangleCamera {
    OcclusionCamera() {
        super("occlusion");
    }

    // The rectangle, seen by the camera of the light image as it is now
    void show(Camera2D camera, OcclusionRect rect) {
        show(camera, rect.viewWidth(), rect.viewHeight(), rect.x(), rect.y(), rect.width(), rect.height());
    }
}
