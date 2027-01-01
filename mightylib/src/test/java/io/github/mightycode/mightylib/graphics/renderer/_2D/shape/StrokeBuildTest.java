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
    @Test
    void anOpaqueStrokeIsBuiltOnce() {
        StrokeBuild build = new StrokeBuild();
        assertTrue(build.update(2f, 1f, EStrokeUnit.WORLD, false, 1f));
        build.built();
        assertFalse(build.asFill());
        // Width and zoom go to the vertex shader
        assertFalse(build.update(5f, 1f, EStrokeUnit.WORLD, false, 1f));
        assertFalse(build.update(5f, 1f, EStrokeUnit.VIRTUAL_PIXELS, false, 0.25f));
        assertFalse(StrokeBuild.NeedsPixel(5f, 1f, EStrokeUnit.VIRTUAL_PIXELS, false));
        // No stroke, then a stroke again
        assertTrue(build.update(0f, 1f, EStrokeUnit.WORLD, false, 1f));
        build.built();
        assertFalse(build.withStroke());
        assertTrue(build.update(1f, 1f, EStrokeUnit.WORLD, false, 1f));
        assertEquals(2, build.builds());
    }

    @Test
    void aSemiTransparentStrokeIsAFillOfItsHalfWidth() {
        StrokeBuild build = new StrokeBuild();
        assertTrue(StrokeBuild.NeedsPixel(4f, 0.5f, EStrokeUnit.WORLD, false));
        assertTrue(build.update(4f, 0.5f, EStrokeUnit.WORLD, false, 1f));
        assertTrue(build.asFill());
        // Half a pixel of the level of the zoom in: its fringe draws the rest
        assertEquals(StrokeOutline.DrawnHalfWidth(2f, StrokeOutline.LevelPixel(0)), build.halfWidth());
        assertTrue(build.halfWidth() < 2f && build.halfWidth() > 1f);
        build.built();
        // Another alpha under 1, or a zoom within the level: the same geometry
        assertFalse(build.update(4f, 0.8f, EStrokeUnit.WORLD, false, 1.5f));
        // Zoomed out past a power of 2: another level, another inset
        assertTrue(build.update(4f, 0.8f, EStrokeUnit.WORLD, false, 3f));
        // Another width
        assertTrue(build.update(6f, 0.8f, EStrokeUnit.WORLD, false, 1f));
        build.built();
        // Opaque again, then semi-transparent again: built at each switch
        assertTrue(build.update(6f, 1f, EStrokeUnit.WORLD, false, 1f));
        build.built();
        assertFalse(build.asFill());
        assertEquals(0f, build.halfWidth());
        assertTrue(build.update(6f, 0.5f, EStrokeUnit.WORLD, false, 1f));
        build.built();
        assertEquals(4, build.builds());
        // Without width, no fill whatever the alpha
        assertTrue(build.update(0f, 0.5f, EStrokeUnit.WORLD, false, 1f));
        assertFalse(build.asFill());
    }

    @Test
    void inVirtualPixelsTheSizeOfAPixelCounts() {
        StrokeBuild build = new StrokeBuild();
        assertTrue(StrokeBuild.NeedsPixel(4f, 0.5f, EStrokeUnit.VIRTUAL_PIXELS, false));
        // 2 pixels of half width less half a pixel, in world units
        build.update(4f, 0.5f, EStrokeUnit.VIRTUAL_PIXELS, false, 0.5f);
        assertEquals(1.5f * 0.5f, build.halfWidth());
        build.built();
        assertFalse(build.update(4f, 0.5f, EStrokeUnit.VIRTUAL_PIXELS, false, 0.5f));
        assertTrue(build.update(4f, 0.5f, EStrokeUnit.VIRTUAL_PIXELS, false, 0.25f));
        assertEquals(1.5f * 0.25f, build.halfWidth());
        // Thinner than a pixel: no less than half of its half width
        build.update(0.5f, 0.5f, EStrokeUnit.VIRTUAL_PIXELS, false, 1f);
        assertEquals(0.125f, build.halfWidth());

        // Opaque dashes in virtual pixels: the size of a pixel scales them
        StrokeBuild dashes = new StrokeBuild();
        assertTrue(StrokeBuild.NeedsPixel(4f, 1f, EStrokeUnit.VIRTUAL_PIXELS, true));
        dashes.update(4f, 1f, EStrokeUnit.VIRTUAL_PIXELS, true, 0.5f);
        assertEquals(0.5f, dashes.dashScale());
        dashes.built();
        assertTrue(dashes.update(4f, 1f, EStrokeUnit.VIRTUAL_PIXELS, true, 2f));
        // In world units they do not
        assertFalse(StrokeBuild.NeedsPixel(4f, 1f, EStrokeUnit.WORLD, true));
        dashes.update(4f, 1f, EStrokeUnit.WORLD, true, 1f);
        assertEquals(1f, dashes.dashScale());
    }
}
