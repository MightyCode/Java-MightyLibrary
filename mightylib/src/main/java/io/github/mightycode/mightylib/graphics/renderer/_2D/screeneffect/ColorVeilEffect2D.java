package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.utils.internal.Durations;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

/**
 * Mixes the whole image towards a color: a veil of a steady amount (a fade to black tied to a ScreenFade2D, a
 * tint), and a flash of another color that falls back by itself. An amount of 1 shows the color alone. Skipped
 * while both are at 0.
 */
public final class ColorVeilEffect2D extends ScreenEffect2D {
    /** The name of the effect in a chain, unless another one is given. */
    public static final String NAME = "veil";
    /** Parameter, color: the color of the veil, its alpha multiplying the amount. */
    public static final String COLOR = "color";
    /** Parameter, number from 0 to 1: how much of the veil covers the image (0 by default). */
    public static final String AMOUNT = "amount";
    /** Parameter, color: the color of the flash in progress, its alpha what is left of it (moved by the effect). */
    public static final String FLASH = "flash";

    private final ScreenEffectParameter color = color(COLOR, "mlVeilColor", new Color4f(0f, 0f, 0f, 1f));
    private final ScreenEffectParameter amount = number(AMOUNT, "mlVeilAmount", 0f, 0f, 1f);
    private final ScreenEffectParameter flash = color(FLASH, "mlVeilFlash", new Color4f(1f, 1f, 1f, 0f));
    // The flash in progress: its duration, what is left of it and its amount at the start
    private float flashSeconds;
    private double flashLeft;
    private float flashStart;

    public ColorVeilEffect2D() {
        this(NAME);
    }

    public ColorVeilEffect2D(String name) {
        super(name, EngineResources.SCREEN_VEIL);
    }

    /** The color of the veil (sRGB, copied). */
    public ColorVeilEffect2D setColor(Color4f color) {
        this.color.setColor(color);
        return this;
    }

    /** Writes the color of the veil in out and returns it. */
    public Color4f getColor(Color4f out) {
        return color.getColor(out);
    }

    /** How much of the veil covers the image, from 0 (none) to 1 (its color alone); clamped. */
    public ColorVeilEffect2D setAmount(float amount) {
        this.amount.setNumber(amount);
        return this;
    }

    public float getAmount() {
        return amount.getNumber();
    }

    /**
     * Covers the image with this color now (sRGB, copied; its alpha: how much at the start), then lets it fall back
     * to nothing in this many seconds of the clock of the chain, linearly. A flash in progress is replaced; 0
     * second or less: no flash.
     */
    public ColorVeilEffect2D flash(Color4f color, float seconds) {
        if (!(seconds > 0f)) {
            flashLeft = 0;
            flash.set(color.getR(), color.getG(), color.getB(), 0f);
            return this;
        }
        flashSeconds = seconds;
        flashLeft = seconds;
        flashStart = color.getA();
        flash.set(color.getR(), color.getG(), color.getB(), flashStart);
        return this;
    }

    /** True while a flash is falling back. */
    public boolean isFlashing() {
        return flashLeft > 0;
    }

    @Override
    protected void update(float seconds) {
        if (flashLeft <= 0)
            return;

        flashLeft -= seconds;
        if (Durations.IsOver(flashLeft))
            flashLeft = 0;
        flash.set(flash.get(0), flash.get(1), flash.get(2), (float) (flashStart * flashLeft / flashSeconds));
    }

    @Override
    protected int passes() {
        return amount.getNumber() * color.get(3) > 0f || flash.get(3) > 0f ? 1 : 0;
    }
}
