package io.github.mightycode.mightylib.resources.texture;

import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.LutStrip;
import io.github.mightycode.mightylib.graphics.surface.TextureParameters;

/**
 * The neutral color lookup table of a size, created in memory (no file): a strip of size slices that changes no
 * color (LutStrip), linear, filtered without mipmaps.
 */
public final class NeutralLutTextureData extends TextureData {
    private final int size;

    /** size: slices of the table, 2 to 64. */
    public NeutralLutTextureData(String name, int size) {
        super(name, null);
        if (size < 2 || size > 64)
            throw new IllegalArgumentException("The size of a color lookup table is 2 to 64: " + size);
        this.size = size;
        setColorSpace(ETextureColorSpace.LINEAR);
        setDefaultAspectTexture(TextureParameters.LINEAR_PARAMETERS);
    }

    @Override
    protected boolean internLoad() {
        // Rebuilt at each load: the image is dropped once converted
        setBufferedImage(LutStrip.Neutral(size));

        return super.internLoad();
    }
}
