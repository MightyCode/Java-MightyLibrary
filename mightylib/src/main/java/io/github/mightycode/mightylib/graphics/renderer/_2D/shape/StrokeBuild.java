package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.graphics.path.PathDetail;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.StrokeOutline;

/*
 * What the geometry of a geometric shape depends on through its stroke, without GL. Opaque (alpha 1), the stroke is
 * extruded by the vertex shader: its width and the zoom cost no new geometry. Semi-transparent, it is turned into a
 * fill (StrokeOutline), covered once where it overlaps itself: the geometry then depends on its half width in the
 * units of the shape less half a pixel of the target, as its fringe (StrokeOutline.DrawnHalfWidth: the size of a pixel
 * itself for a width in virtual pixels, the one of its level of detail in world units, so that a zoom builds it again
 * only across a power of 2). Without antialiasing, its flat ends go half a pixel in too (flatInset): that fringe is
 * then drawn full, where the one of an opaque stroke is not drawn. Dashes in virtual pixels depend on the size of a
 * virtual pixel either way. update gives the values of the next build and whether the last one is outdated by them.
 */
final class StrokeBuild {
    private boolean withStroke;
    private boolean asFill;
    private float dashScale = 1f;
    private float halfWidth;
    private float flatInset;

    private boolean built;
    private boolean builtWithStroke;
    private boolean builtAsFill;
    private float builtDashScale = Float.NaN;
    private float builtHalfWidth = Float.NaN;
    private float builtFlatInset = Float.NaN;
    private int builds;

    // True when update needs the size of a pixel (worldPerPixel) for these values
    static boolean NeedsPixel(float width, float alpha, EStrokeUnit unit, boolean dashed) {
        return width > 0f && (alpha < 1f || (dashed && unit == EStrokeUnit.VIRTUAL_PIXELS));
    }

    /*
     * The values of the next build from the state of the stroke (alpha: the one of its color; worldPerPixel: world
     * units per pixel of the target, and pixelScale: pixels of the target per virtual pixel, read only when
     * NeedsPixel); true when the geometry last built does not match them.
     */
    boolean update(float width, float alpha, EStrokeUnit unit, boolean dashed, boolean antialiasing,
                   float worldPerPixel, int pixelScale) {
        withStroke = width > 0f;
        asFill = withStroke && alpha < 1f;
        boolean inPixels = unit == EStrokeUnit.VIRTUAL_PIXELS;
        float unitScale = inPixels ? worldPerPixel * pixelScale : 1f;
        dashScale = withStroke && dashed ? unitScale : 1f;
        if (asFill) {
            float pixel = inPixels ? worldPerPixel : StrokeOutline.LevelPixel(PathDetail.level(1f / worldPerPixel));
            halfWidth = StrokeOutline.DrawnHalfWidth(0.5f * width * unitScale, pixel);
            flatInset = antialiasing ? 0f : 0.5f * pixel;
        } else {
            halfWidth = 0f;
            flatInset = 0f;
        }
        return !built || withStroke != builtWithStroke || asFill != builtAsFill || dashScale != builtDashScale
                || halfWidth != builtHalfWidth || flatInset != builtFlatInset;
    }

    // The geometry was built with the values of the last update
    void built() {
        built = true;
        builtWithStroke = withStroke;
        builtAsFill = asFill;
        builtDashScale = dashScale;
        builtHalfWidth = halfWidth;
        builtFlatInset = flatInset;
        builds++;
    }

    boolean withStroke() {
        return withStroke;
    }

    // The stroke is turned into a fill
    boolean asFill() {
        return asFill;
    }

    // World units per unit of the dashes
    float dashScale() {
        return dashScale;
    }

    // Half width of the outline of the stroke turned into a fill (half a pixel in), in the units of the shape (0 when
    // it is not)
    float halfWidth() {
        return halfWidth;
    }

    // How far the flat edges of the stroke turned into a fill (the butt ends, the filled head of an arrow) go in, in
    // the units of the shape: half a pixel without antialiasing, else 0
    float flatInset() {
        return flatInset;
    }

    // Number of builds, for the tests
    int builds() {
        return builds;
    }
}
