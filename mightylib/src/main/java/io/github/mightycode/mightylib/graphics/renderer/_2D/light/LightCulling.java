package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.internal.ViewBox;
import org.joml.Vector4f;

/*
 * The lights and the zones of ambient light out of the view of the camera of a lighting are not drawn, without GL: the
 * box of the view drawn now (ViewBox), one pixel larger (the rounding of the view).
 */
final class LightCulling {
    private final ViewBox view = new ViewBox();
    private final Vector4f bounds = new Vector4f();
    private float pixel;

    // The view of the camera now (before the lights are tested)
    void viewOf(Camera2D camera) {
        view.viewOf(camera);
        pixel = 1f / camera.getPixelsPerUnit();
    }

    // A light drawn at (x, y) touches the view (or has no box)
    boolean visible(Light2D light, float x, float y) {
        if (!light.bounds(x, y, bounds))
            return true;
        return view.touches(bounds.x, bounds.y, bounds.z, bounds.w, pixel);
    }

    // The box of these four corners (x then y) touches the view
    boolean visible(float[] corners) {
        float minX = Math.min(Math.min(corners[0], corners[2]), Math.min(corners[4], corners[6]));
        float minY = Math.min(Math.min(corners[1], corners[3]), Math.min(corners[5], corners[7]));
        float maxX = Math.max(Math.max(corners[0], corners[2]), Math.max(corners[4], corners[6]));
        float maxY = Math.max(Math.max(corners[1], corners[3]), Math.max(corners[5], corners[7]));
        return view.touches(minX, minY, maxX, maxY, pixel);
    }
}
