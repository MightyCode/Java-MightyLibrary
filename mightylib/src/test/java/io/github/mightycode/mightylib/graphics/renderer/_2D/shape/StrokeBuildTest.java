package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.StrokeOutline;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// What builds the geometry of a geometric shape again through its stroke: an opaque stroke extruded by the shader
// (width and zoom free), a semi-transparent one filled on the CPU (its half width, in pixels the zoom), the switch
// between them at alpha 1, the dashes in virtual pixels
class StrokeBuildTest {
    // On a surface of one pixel per virtual pixel
    private static boolean update(StrokeBuild build, float width, float alpha, EStrokeUnit unit, boolean dashed,
                                  float worldPerPixel) {
        return build.update(width, alpha, unit, dashed, true, worldPerPixel, 1);
    }

    // 3 pixels per virtual pixel: the dashes and the width of a virtual pixel, the outline half a pixel of the
    // surface in
    @Test
    void onAFineSurfaceTheWidthAndTheDashesAreThoseOfAVirtualPixel() {
        StrokeBuild build = new StrokeBuild();
        build.update(4f, 0.5f, EStrokeUnit.VIRTUAL_PIXELS, true, true, 0.25f, 3);
        assertEquals(0.75f, build.dashScale());
        assertEquals(2f * 0.75f - 0.5f * 0.25f, build.halfWidth());
        build.built();
        assertFalse(build.update(4f, 0.5f, EStrokeUnit.VIRTUAL_PIXELS, true, true, 0.25f, 3));
        // The virtual surface again: the same dashes, a larger inset
        assertTrue(build.update(4f, 0.5f, EStrokeUnit.VIRTUAL_PIXELS, true, true, 0.75f, 1));
        assertEquals(0.75f, build.dashScale());
        assertEquals(1.5f * 0.75f, build.halfWidth());

        // In world units the scale counts for nothing
        build.update(4f, 0.5f, EStrokeUnit.WORLD, true, true, 0.25f, 1);
        build.built();
        assertFalse(build.update(4f, 0.5f, EStrokeUnit.WORLD, true, true, 0.25f, 3));
        assertEquals(1f, build.dashScale());
    }

    @Test
    void anOpaqueStrokeIsBuiltOnce() {
        StrokeBuild build = new StrokeBuild();
        assertTrue(update(build, 2f, 1f, EStrokeUnit.WORLD, false, 1f));
        build.built();
        assertFalse(build.asFill());
        // Width and zoom go to the vertex shader
        assertFalse(update(build, 5f, 1f, EStrokeUnit.WORLD, false, 1f));
        assertFalse(update(build, 5f, 1f, EStrokeUnit.VIRTUAL_PIXELS, false, 0.25f));
        assertFalse(StrokeBuild.NeedsPixel(5f, 1f, EStrokeUnit.VIRTUAL_PIXELS, false));
        // No stroke, then a stroke again
        assertTrue(update(build, 0f, 1f, EStrokeUnit.WORLD, false, 1f));
        build.built();
        assertFalse(build.withStroke());
        assertTrue(update(build, 1f, 1f, EStrokeUnit.WORLD, false, 1f));
        assertEquals(2, build.builds());
    }

    @Test
    void aSemiTransparentStrokeIsAFillOfItsHalfWidth() {
        StrokeBuild build = new StrokeBuild();
        assertTrue(StrokeBuild.NeedsPixel(4f, 0.5f, EStrokeUnit.WORLD, false));
        assertTrue(update(build, 4f, 0.5f, EStrokeUnit.WORLD, false, 1f));
        assertTrue(build.asFill());
        // Half a pixel of the level of the zoom in: its fringe draws the rest
        assertEquals(StrokeOutline.DrawnHalfWidth(2f, StrokeOutline.LevelPixel(0)), build.halfWidth());
        assertTrue(build.halfWidth() < 2f && build.halfWidth() > 1f);
        build.built();
        // Another alpha under 1, or a zoom within the level: the same geometry
        assertFalse(update(build, 4f, 0.8f, EStrokeUnit.WORLD, false, 1.5f));
        // Zoomed out past a power of 2: another level, another inset
        assertTrue(update(build, 4f, 0.8f, EStrokeUnit.WORLD, false, 3f));
        // Another width
        assertTrue(update(build, 6f, 0.8f, EStrokeUnit.WORLD, false, 1f));
        build.built();
        // Opaque again, then semi-transparent again: built at each switch
        assertTrue(update(build, 6f, 1f, EStrokeUnit.WORLD, false, 1f));
        build.built();
        assertFalse(build.asFill());
        assertEquals(0f, build.halfWidth());
        assertTrue(update(build, 6f, 0.5f, EStrokeUnit.WORLD, false, 1f));
        build.built();
        assertEquals(4, build.builds());
        // Without width, no fill whatever the alpha
        assertTrue(update(build, 0f, 0.5f, EStrokeUnit.WORLD, false, 1f));
        assertFalse(build.asFill());
    }

    @Test
    void inVirtualPixelsTheSizeOfAPixelCounts() {
        StrokeBuild build = new StrokeBuild();
        assertTrue(StrokeBuild.NeedsPixel(4f, 0.5f, EStrokeUnit.VIRTUAL_PIXELS, false));
        // 2 pixels of half width less half a pixel, in world units
        update(build, 4f, 0.5f, EStrokeUnit.VIRTUAL_PIXELS, false, 0.5f);
        assertEquals(1.5f * 0.5f, build.halfWidth());
        build.built();
        assertFalse(update(build, 4f, 0.5f, EStrokeUnit.VIRTUAL_PIXELS, false, 0.5f));
        assertTrue(update(build, 4f, 0.5f, EStrokeUnit.VIRTUAL_PIXELS, false, 0.25f));
        assertEquals(1.5f * 0.25f, build.halfWidth());
        // Thinner than a pixel: no less than half of its half width
        update(build, 0.5f, 0.5f, EStrokeUnit.VIRTUAL_PIXELS, false, 1f);
        assertEquals(0.125f, build.halfWidth());

        // Opaque dashes in virtual pixels: the size of a pixel scales them
        StrokeBuild dashes = new StrokeBuild();
        assertTrue(StrokeBuild.NeedsPixel(4f, 1f, EStrokeUnit.VIRTUAL_PIXELS, true));
        update(dashes, 4f, 1f, EStrokeUnit.VIRTUAL_PIXELS, true, 0.5f);
        assertEquals(0.5f, dashes.dashScale());
        dashes.built();
        assertTrue(update(dashes, 4f, 1f, EStrokeUnit.VIRTUAL_PIXELS, true, 2f));
        // In world units they do not
        assertFalse(StrokeBuild.NeedsPixel(4f, 1f, EStrokeUnit.WORLD, true));
        update(dashes, 4f, 1f, EStrokeUnit.WORLD, true, 1f);
        assertEquals(1f, dashes.dashScale());
    }

    // Its fringe is then drawn full: the flat ends go half a pixel in, and the switch builds again
    @Test
    void withoutAntialiasingTheFlatEndsGoHalfAPixelIn() {
        StrokeBuild build = new StrokeBuild();
        build.update(4f, 0.5f, EStrokeUnit.VIRTUAL_PIXELS, false, true, 0.25f, 3);
        assertEquals(0f, build.flatInset());
        build.built();
        assertTrue(build.update(4f, 0.5f, EStrokeUnit.VIRTUAL_PIXELS, false, false, 0.25f, 3));
        assertEquals(0.5f * 0.25f, build.flatInset());
        build.built();
        assertFalse(build.update(4f, 0.5f, EStrokeUnit.VIRTUAL_PIXELS, false, false, 0.25f, 3));
        // In world units, half a pixel of the level
        build.update(4f, 0.5f, EStrokeUnit.WORLD, false, false, 1f, 1);
        assertEquals(0.5f * StrokeOutline.LevelPixel(0), build.flatInset());

        // Opaque: extruded by the shader, without fringe
        build.update(4f, 1f, EStrokeUnit.WORLD, false, false, 1f, 1);
        assertEquals(0f, build.flatInset());
        build.built();
        assertFalse(build.update(4f, 1f, EStrokeUnit.WORLD, false, true, 1f, 1));
    }
}
