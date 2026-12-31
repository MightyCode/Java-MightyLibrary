package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;

/*
 * The camera of the light image under a surface finer than it: the camera of the lighting, its view moved to the nearest
 * whole pixel of the image and made larger by its margin (LightGrid). The camera of the lighting itself draws the image
 * otherwise.
 */
final class LightImageCamera extends RectangleCamera {
    LightImageCamera() {
        super("light image");
    }

    // The view of the camera of the lighting as it is now, on the grid placed for it
    void show(Camera2D camera, LightGrid grid) {
        show(camera, grid.viewWidth(), grid.viewHeight(), -grid.margin() - grid.moveX(),
                -grid.margin() - grid.moveY(), grid.width(), grid.height());
    }
}
