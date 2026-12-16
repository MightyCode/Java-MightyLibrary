package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

/*
 * What the geometry of a geometric shape depends on through its stroke, without GL. Opaque (alpha 1), the stroke is
 * extruded by the vertex shader: its width and the zoom cost no new geometry. Semi-transparent, it is turned into a
 * fill (StrokeOutline), covered once where it overlaps itself: the geometry then depends on its half width in the
 * units of the shape (in screen pixels, on the size of a pixel). Dashes in screen pixels depend on the size of a pixel
 * either way. update gives the values of the next build and whether the last one is outdated by them.
 */
final class StrokeBuild {
    private boolean withStroke;
    private boolean asFill;
    private float dashScale = 1f;
    private float halfWidth;

    private boolean built;
    private boolean builtWithStroke;
    private boolean builtAsFill;
    private float builtDashScale = Float.NaN;
    private float builtHalfWidth = Float.NaN;
    private int builds;

    // True when update needs the size of a pixel (worldPerPixel) for these values
    static boolean NeedsPixel(float width, float alpha, EStrokeUnit unit, boolean dashed) {
        return width > 0f && unit == EStrokeUnit.SCREEN_PIXELS && (dashed || alpha < 1f);
    }

    /*
     * The values of the next build from the state of the stroke (alpha: the one of its color; worldPerPixel: world
     * units per pixel, read only when NeedsPixel); true when the geometry last built does not match them.
     */
    boolean update(float width, float alpha, EStrokeUnit unit, boolean dashed, float worldPerPixel) {
        withStroke = width > 0f;
        asFill = withStroke && alpha < 1f;
        float pixel = unit == EStrokeUnit.SCREEN_PIXELS ? worldPerPixel : 1f;
        dashScale = withStroke && dashed ? pixel : 1f;
        halfWidth = asFill ? 0.5f * width * pixel : 0f;
        return !built || withStroke != builtWithStroke || asFill != builtAsFill || dashScale != builtDashScale
                || halfWidth != builtHalfWidth;
    }

    // The geometry was built with the values of the last update
    void built() {
        built = true;
        builtWithStroke = withStroke;
        builtAsFill = asFill;
        builtDashScale = dashScale;
        builtHalfWidth = halfWidth;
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

    // Half width of the stroke turned into a fill, in the units of the shape (0 when it is not)
    float halfWidth() {
        return halfWidth;
    }

    // Number of builds, for the tests
    int builds() {
        return builds;
    }
}
