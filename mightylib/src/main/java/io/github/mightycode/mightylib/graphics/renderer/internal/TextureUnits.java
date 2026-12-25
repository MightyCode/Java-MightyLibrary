package io.github.mightycode.mightylib.graphics.renderer.internal;

import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.internal.CutoutModes;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.internal.LightModes;

/** The texture units a material takes besides its main texture. */
public final class TextureUnits {
    private TextureUnits() {}

    /** Why a material refuses a texture on this unit, null when it takes it. */
    public static String Refusal(int unit) {
        if (unit <= 0 || unit > Material.MAX_TEXTURE_CHANNELS)
            return "Texture channel " + unit + " out of 1.." + Material.MAX_TEXTURE_CHANNELS
                    + " (unit 0 is the main texture: setMainTexture)";
        // Bound by the 2D batch to the table of its draws before the draw calls: a texture there would replace it
        if (unit == DrawBatch2D.TABLE_UNIT)
            return "Texture channel " + unit + " is the table of the 2D batch (DrawBatch2D.TABLE_UNIT)";
        // Bound to the light image of the view for a lit draw
        if (unit == LightModes.IMAGE_UNIT)
            return "Texture channel " + unit + " is the light image of the 2D lighting";
        // Bound to the cutout image of the view for a cut draw
        if (unit == CutoutModes.IMAGE_UNIT)
            return "Texture channel " + unit + " is the cutout image of the view";
        return null;
    }
}
