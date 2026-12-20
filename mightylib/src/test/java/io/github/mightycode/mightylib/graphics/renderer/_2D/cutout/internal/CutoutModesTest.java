package io.github.mightycode.mightylib.graphics.renderer._2D.cutout.internal;

import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The cutout mode a draw reads, without GL
class CutoutModesTest {
    @Test
    void sides() {
        assertEquals(CutoutModes.NONE, CutoutModes.Of(null));
        assertEquals(CutoutModes.OUTSIDE, CutoutModes.Of(ECutoutSide.OUTSIDE));
        assertEquals(CutoutModes.INSIDE, CutoutModes.Of(ECutoutSide.INSIDE));
    }

    @Test
    void neverCutWithoutAnImageRead() {
        assertEquals(CutoutModes.NONE, CutoutModes.Resolve(CutoutModes.OUTSIDE, false),
                "no image, or another target than the surface of the view");
        assertEquals(CutoutModes.NONE, CutoutModes.Resolve(CutoutModes.INSIDE, false));
        assertEquals(CutoutModes.OUTSIDE, CutoutModes.Resolve(CutoutModes.OUTSIDE, true));
        assertEquals(CutoutModes.INSIDE, CutoutModes.Resolve(CutoutModes.INSIDE, true));
        assertEquals(CutoutModes.NONE, CutoutModes.Resolve(CutoutModes.NONE, true));
    }

    @Test
    void imageUnitBelowTheOthers() {
        assertEquals(13, CutoutModes.IMAGE_UNIT);
    }
}
