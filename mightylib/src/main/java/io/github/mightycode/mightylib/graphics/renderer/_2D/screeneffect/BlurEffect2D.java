package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.resources.EngineResources;

/**
 * Blurs the image over a radius in pixels of the view (a Gaussian, in two passes, on linear values). Its intensity
 * multiplies the radius. Skipped while that product is below a twentieth of a pixel.
 */
public final class BlurEffect2D extends ScreenEffect2D {
    /** The name of the effect in a chain, unless another one is given. */
    public static final String NAME = "blur";
    /** Parameter, number from 0 to {@link #MAX_RADIUS}: how far a pixel spreads, in pixels of the view. */
    public static final String RADIUS = "radius";
    /** The largest radius, in pixels: the cost of a pass grows with the radius. */
    public static final float MAX_RADIUS = 32f;
    // Below, no pixel changes by a level
    private static final float LEAST_RADIUS = 0.05f;

    private final ScreenEffectParameter radius = number(RADIUS, "mlBlurRadius", 4f, 0f, MAX_RADIUS);

    public BlurEffect2D() {
        this(NAME);
    }

    public BlurEffect2D(String name) {
        super(name, EngineResources.SCREEN_BLUR);
    }

    /** How far a pixel spreads, in pixels of the view, from 0 to {@link #MAX_RADIUS}; clamped. */
    public BlurEffect2D setRadius(float radius) {
        this.radius.setNumber(radius);
        return this;
    }

    public float getRadius() {
        return radius.getNumber();
    }

    // Along x, then along y
    @Override
    protected int passes() {
        return radius.getNumber() * getIntensity() < LEAST_RADIUS ? 0 : 2;
    }

    // Light spreads: the mean of two encoded colors would be too dark
    @Override
    protected boolean linear() {
        return true;
    }
}
