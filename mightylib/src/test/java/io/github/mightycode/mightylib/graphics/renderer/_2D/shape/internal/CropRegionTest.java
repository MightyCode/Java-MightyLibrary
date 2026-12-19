package io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

// The region a renderer draws at a deep zoom, without GL: the view in user units of the root, its cells, the fallback
class CropRegionTest {
    private final CropRegion choice = new CropRegion();

    // From user units of the root to clip space: the view centered on (x, y), half of it this many units wide
    private static Matrix4f view(float x, float y, float half) {
        return new Matrix4f().scale(1f / half, 1f / half, 1f).translate(-x, -y, 0f);
    }

    @Test
    void aDocumentSeenWholeIsDrawnWhole() {
        // 140 units seen on 200: the whole level
        assertEquals(CropRegion.EKind.WHOLE, choice.choose(view(70, 70, 100), 0, 0, 140, 140, 2));
        // Zoomed in 10 times: the region (3 cells of 16) is under half of the document
        assertEquals(CropRegion.EKind.REGION, choice.choose(view(70, 70, 7), 0, 0, 140, 140, 5));
        // A perspective: the whole level
        Matrix4f perspective = view(70, 70, 1).m03(0.5f);
        assertEquals(CropRegion.EKind.WHOLE, choice.choose(perspective, 0, 0, 140, 140, 10));
    }

    @Test
    void theRegionIsTheThreeCellsAroundTheCenterOfTheView() {
        // A view of 2 units: cells of 2, the center (130.5, 70.5) in the cell (65, 35)
        assertEquals(CropRegion.EKind.REGION, choice.choose(view(130.5f, 70.5f, 1), 0, 0, 140, 140, 10));
        assertEquals(1, choice.exponent());
        assertEquals(65, choice.cellX());
        assertEquals(35, choice.cellY());
        assertEquals(128f, choice.crop().minX());
        assertEquals(68f, choice.crop().minY());
        assertEquals(134f, choice.crop().maxX());
        assertEquals(74f, choice.crop().maxY());
        // The box of the view itself
        assertEquals(129.5f, choice.view().minX(), 1e-4f);
        assertEquals(71.5f, choice.view().maxY(), 1e-4f);
        // The view moves within the cell: the same region
        choice.choose(view(131.9f, 70.1f, 1), 0, 0, 140, 140, 10);
        assertEquals(65, choice.cellX());
        // Its center into the next cell: the next region
        choice.choose(view(132.1f, 70.1f, 1), 0, 0, 140, 140, 10);
        assertEquals(66, choice.cellX());
        // A rotated view: the box of its corners (2 sqrt 2 wide: cells of 4)
        Matrix4f rotated = new Matrix4f().rotateZ((float) Math.PI / 4).scale(1f).translate(-70, -70, 0);
        choice.choose(rotated, 0, 0, 140, 140, 10);
        assertEquals(2, choice.exponent());
    }

    @Test
    void cellsHoldAtLeast64PixelsOfTheLevel() {
        // A view of 2^-10 units at the level 4 (overzoomed): cells of 2^(6 - 4)
        choice.choose(view(70, 70, 0.0005f), 0, 0, 140, 140, 4);
        assertEquals(2, choice.exponent());
    }

    @Test
    void aViewOutOfTheDocumentDrawsTheFallbackLevel() {
        assertEquals(CropRegion.EKind.OUTSIDE, choice.choose(view(500, 70, 1), 0, 0, 140, 140, 10));
        // The region of 6 units, the document of 140: 140 / 12 = 11.7, four levels coarser
        assertEquals(6, choice.fallback());
        choice.choose(view(70, 70, 1), 0, 0, 140, 140, 10);
        assertEquals(6, choice.fallback());
    }

    @Test
    void theExponentOfASide() {
        assertEquals(0, CropRegion.CeilExponent(1f));
        assertEquals(1, CropRegion.CeilExponent(1.5f));
        assertEquals(-3, CropRegion.CeilExponent(0.125f));
        assertEquals(-2, CropRegion.CeilExponent(0.13f));
    }
}
