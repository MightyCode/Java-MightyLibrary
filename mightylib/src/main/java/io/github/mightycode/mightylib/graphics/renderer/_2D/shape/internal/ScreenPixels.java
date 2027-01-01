package io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.scenes.camera.Camera;
import org.joml.Matrix4f;

/*
 * The size of a pixel of the current viewport in world units, as the vertex shaders of the shapes measure it
 * (shapeWorldPerPixel): what the levels of detail of the paths and of the SVG files are chosen from.
 */
public final class ScreenPixels {
    private ScreenPixels() {}

    /*
     * World units covered by a pixel of the current viewport through the camera, along the direction where a pixel is
     * the largest; 1 without viewport. scratch: a matrix overwritten (no allocation).
     */
    public static float WorldPerPixel(Camera camera, Matrix4f scratch) {
        GLContext context = GLContext.currentOrNull();
        if (context == null || context.viewportWidth() <= 0 || context.viewportHeight() <= 0)
            return 1f;
        ((Matrix4f) camera.getProjection().getObject()).mul((Matrix4f) camera.getView().getObject(), scratch);
        float halfWidth = context.viewportWidth() * 0.5f, halfHeight = context.viewportHeight() * 0.5f;
        float xx = scratch.m00() * halfWidth, xy = scratch.m01() * halfHeight;
        float yx = scratch.m10() * halfWidth, yy = scratch.m11() * halfHeight;
        float a = xx * xx + xy * xy, b = xx * yx + xy * yy, c = yx * yx + yy * yy;
        float halfTrace = 0.5f * (a + c);
        float smallest = halfTrace - (float) Math.sqrt(Math.max(halfTrace * halfTrace - (a * c - b * b), 0f));
        float worldPerPixel = 1f / (float) Math.sqrt(Math.max(smallest, 1e-12f));
        return Float.isFinite(worldPerPixel) ? worldPerPixel : 1f;
    }

    // Pixels of the current viewport per virtual pixel (mlPixelScale of the shaders): what a width in virtual pixels is
    // multiplied by; 1 without context
    public static int PerVirtualPixel() {
        GLContext context = GLContext.currentOrNull();
        return context == null ? 1 : context.viewportScale();
    }
}
