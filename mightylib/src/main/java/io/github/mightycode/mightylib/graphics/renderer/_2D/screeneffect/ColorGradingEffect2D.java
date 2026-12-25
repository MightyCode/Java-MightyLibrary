package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.resources.EngineResources;

/**
 * Grades the colors of the image through a color lookup table ({@link LutStrip}): each sRGB color is replaced by
 * the one the table gives for it, mixed with the image by the intensity of the effect. The neutral table of the
 * engine by default. Skipped while the texture of its table is not loaded, or is no table.
 */
public final class ColorGradingEffect2D extends ScreenEffect2D {
    /** The name of the effect in a chain, unless another one is given. */
    public static final String NAME = "grading";
    /** Parameter, table: the texture of the color lookup table. */
    public static final String LUT = "lut";

    private final ScreenEffectParameter lut = lut(LUT, "mlLut", 1, EngineResources.NEUTRAL_LUT);

    public ColorGradingEffect2D() {
        this(NAME);
    }

    public ColorGradingEffect2D(String name) {
        super(name, EngineResources.SCREEN_GRADING);
    }

    /** Shows the table of this texture (TextureData) at once. */
    public ColorGradingEffect2D setLut(String texture) {
        lut.setTexture(texture);
        return this;
    }

    /** The texture of the table shown (the one it fades to, during a fade of the chain). */
    public String getLut() {
        return lut.getTexture();
    }

    @Override
    protected int passes() {
        return tableReady(lut) ? 1 : 0;
    }
}
