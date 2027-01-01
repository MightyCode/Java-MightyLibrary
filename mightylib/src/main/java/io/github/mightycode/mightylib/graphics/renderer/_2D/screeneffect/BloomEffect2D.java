package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.EFrameBufferFormat;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

/**
 * Makes the bright colors of the image glow: a halo of their light around them, in pixels of the view, whatever their
 * shape. What glows is what the draws give (Material.setGlow: chosen by the game, as strong as it asks, whatever the
 * light of the scene), and the bright colors of the image: the largest component of a color drawn (0 to 1) is compared
 * with the threshold, so that a pure red glows as a white does. At a threshold of 1, only what the draws give glows. The
 * halo of a small source is weaker than the one of a large source of the same color: a larger glow makes up for it.
 * Placed before a color grading, the halo is graded with the image. Its intensity multiplies its strength; skipped
 * while that product is 0.
 */
public final class BloomEffect2D extends ScreenEffect2D {
    /** The name of the effect in a chain, unless another one is given. */
    public static final String NAME = "bloom";
    /** Parameter, number from 0 to 1: the largest component of a color (sRGB) above which it glows. */
    public static final String THRESHOLD = "threshold";
    /** Parameter, number from 0 to 1: how softly the glow starts above the threshold. */
    public static final String KNEE = "knee";
    /** Parameter, number from 0 to {@link #MAX_STRENGTH}: how much light the halo adds. */
    public static final String STRENGTH = "strength";
    /** Parameter, number from 1 to {@link #MAX_SPREAD}: how far the halo goes. */
    public static final String SPREAD = "spread";
    /** Parameter, color: multiplies the halo. */
    public static final String TINT = "tint";
    /** The largest strength. */
    public static final float MAX_STRENGTH = 4f;
    /** The largest spread. */
    public static final float MAX_SPREAD = 6f;

    // A smaller level would hold the mean of the image rather than a halo
    private static final int LEAST_SIDE = 2;

    private final ScreenEffectParameter threshold = number(THRESHOLD, "mlBloomThreshold", 0.8f, 0f, 1f);
    private final ScreenEffectParameter knee = number(KNEE, "mlBloomKnee", 0.5f, 0f, 1f);
    private final ScreenEffectParameter strength = number(STRENGTH, "mlBloomStrength", 1f, 0f, MAX_STRENGTH);
    private final ScreenEffectParameter spread = number(SPREAD, "mlBloomSpread", 4f, 1f, MAX_SPREAD);
    private final ScreenEffectParameter tint = color(TINT, "mlBloomTint", new Color4f(1f, 1f, 1f, 1f));
    // Each half of the one before, the first one half of the view
    private final ScreenEffectSurface[] levels = new ScreenEffectSurface[(int) MAX_SPREAD];
    // What glows of an image finer than the virtual pixels, each of its pixels cut before the mean of a virtual pixel:
    // the other way around, a lone bright pixel between four virtual ones would fall under the threshold and its halo
    // flicker when it moves
    private final ScreenEffectSurface cut = surface(1f, EFrameBufferFormat.RGBA16F);

    public BloomEffect2D() {
        this(NAME);
    }

    public BloomEffect2D(String name) {
        super(name, EngineResources.SCREEN_BLOOM);
        for (int i = 0; i < levels.length; ++i)
            levels[i] = surface(1f / (2 << i), EFrameBufferFormat.RGBA16F);
    }

    /**
     * The largest component of a color, sRGB from 0 to 1, above which it glows (0.8 by default): a color at the
     * threshold or below adds no light; at 1, only the draws that glow by themselves (Material.setGlow) have a halo.
     * Clamped.
     */
    public BloomEffect2D setThreshold(float threshold) {
        this.threshold.setNumber(threshold);
        return this;
    }

    public float getThreshold() {
        return threshold.getNumber();
    }

    /**
     * The part of the way from the threshold to 1 over which the glow of a color rises to its full, from 0 (at once,
     * colors around the threshold may flicker) to 1 (only at 1); 0.5 by default, clamped.
     */
    public BloomEffect2D setKnee(float knee) {
        this.knee.setNumber(knee);
        return this;
    }

    public float getKnee() {
        return knee.getNumber();
    }

    /**
     * How much light the halo adds, from 0 (skipped) to {@link #MAX_STRENGTH}: at 1 (the default), the halo in the
     * middle of a large bright area is as bright as the area. Clamped.
     */
    public BloomEffect2D setStrength(float strength) {
        this.strength.setNumber(strength);
        return this;
    }

    public float getStrength() {
        return strength.getNumber();
    }

    /**
     * How far the halo goes, from 1 (a few pixels of the view) to {@link #MAX_SPREAD}, about twice as far at each
     * step (4 by default), its light spread over more pixels. Clamped, and limited by the size of a small view.
     */
    public BloomEffect2D setSpread(float spread) {
        this.spread.setNumber(spread);
        return this;
    }

    public float getSpread() {
        return spread.getNumber();
    }

    /** The color that multiplies the halo (sRGB, copied; its alpha multiplies the strength), white by default. */
    public BloomEffect2D setTint(Color4f tint) {
        this.tint.setColor(tint);
        return this;
    }

    /** Writes the color of the halo in out and returns it. */
    public Color4f getTint(Color4f out) {
        return tint.getColor(out);
    }

    // The levels of this frame: the last one in part, none too small
    private int levelCount() {
        int count = (int) Math.ceil(spread.getNumber());
        while (count > 1 && Math.min(levels[count - 1].width(), levels[count - 1].height()) < LEAST_SIDE)
            --count;
        return count;
    }

    // 1 when the image is cut by a pass of its own, before the levels; else the first level cuts it
    private int cutPasses() {
        return pixelScale() > 1 ? 1 : 0;
    }

    // Down to the last level, up to the first one, then onto the image: an even number, but for the cut (so does its
    // shader know it)
    @Override
    protected int passes() {
        boolean nothing = strength.getNumber() * getIntensity() <= 0f || (threshold.getNumber() >= 1f && !hasGlow());
        return nothing ? 0 : cutPasses() + 2 * levelCount();
    }

    @Override
    protected void route(int pass, ScreenEffectRoute route) {
        if (pass == 0)
            route.addGlow("mlBloomGlow", 2);
        if (pass < cutPasses())
            route.readFine().write(cut);
        else
            routeLevel(pass - cutPasses(), route);
    }

    private void routeLevel(int pass, ScreenEffectRoute route) {
        int count = levelCount();
        if (pass < count)
            route.write(levels[pass]);
        else if (pass < 2 * count - 1)
            route.write(levels[2 * count - 2 - pass]).setBlendMode(EBlendMode.ADDITIVE);
        else
            route.addInput("mlBloomInput", 1);
    }

    @Override
    protected boolean readsGlow() {
        return strength.getNumber() > 0f;
    }

    // Light adds up on linear values
    @Override
    protected boolean linear() {
        return true;
    }
}
