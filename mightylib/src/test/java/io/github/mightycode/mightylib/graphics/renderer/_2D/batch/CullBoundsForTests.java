package io.github.mightycode.mightylib.graphics.renderer._2D.batch;

import org.joml.Matrix4fc;

/** The box of a draw as the batch prepares it, for the tests of other packages (the shapes). */
public final class CullBoundsForTests {
    private CullBoundsForTests() {}

    // Cleared for a draw of this model matrix (null: identity) by this class, without size of a pixel
    public static ViewCullBounds cleared(Matrix4fc model, Class<?> owner) {
        return new ViewCullBounds().clear(model, owner);
    }

    // Cleared for this draw, one pixel of the viewport being the world vectors (xx, xy) along x and (yx, yy) along y
    public static ViewCullBounds of(Matrix4fc model, Class<?> owner, float xx, float xy, float yx, float yy) {
        return new ViewCullBounds().clear(model, owner).pixelToWorld(xx, xy, yx, yy);
    }

    // The same bounds on a surface of that many pixels per virtual pixel
    public static ViewCullBounds scaled(ViewCullBounds bounds, int pixelsPerVirtualPixel) {
        return bounds.pixelScale(pixelsPerVirtualPixel);
    }
}
