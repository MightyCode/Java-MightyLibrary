package io.github.mightycode.mightylib.graphics.renderer._2D.cutout.internal;

import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;

/**
 * The cutout mode of a draw, sent to its program as mlCutoutMode (utils/cutout2D.glsl reads the same numbers).
 * Without GL.
 */
public final class CutoutModes {
    /** Never cut. */
    public static final int NONE = 0;
    /** Seen only outside the zones. */
    public static final int OUTSIDE = 1;
    /** Seen only inside the zones. */
    public static final int INSIDE = 2;

    /**
     * The texture unit of the cutout image (below 16, next to the light image and the table of the 2D batch): refused
     * to the materials like them.
     */
    public static final int IMAGE_UNIT = 13;

    private CutoutModes() {}

    /** The mode of a side, {@link #NONE} for {@code null}. */
    public static int Of(ECutoutSide side) {
        if (side == null)
            return NONE;
        return side == ECutoutSide.OUTSIDE ? OUTSIDE : INSIDE;
    }

    /**
     * The mode a draw reads. image: the view has a cutout image and the draw goes to the surface of the view;
     * otherwise never cut.
     */
    public static int Resolve(int mode, boolean image) {
        return image ? mode : NONE;
    }
}
