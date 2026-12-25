package io.github.mightycode.mightylibdemo.scenes.effects;

import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectParameter;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectRoute;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectSurface;

/**
 * An effect with work surfaces written by the demo as a game writes it: the image out of focus at the top and at the
 * bottom, blurred at a quarter of its size (cheap, wide), sharp in a band across the middle.
 */
public final class TiltShiftEffect2D extends ScreenEffect2D {
    public static final String NAME = "tilt";
    /** Parameter, number from 0 to 1: half the height of the sharp band, as a part of the image. */
    public static final String BAND = "band";

    private final ScreenEffectParameter band = number(BAND, "tiltBand", 0.3f, 0f, 1f);
    private final ScreenEffectSurface small = surface(0.25f);
    private final ScreenEffectSurface along = surface(0.25f);

    public TiltShiftEffect2D() {
        super(NAME, "tiltShift2D");
    }

    // A quarter of the size, blurred along x, blurred along y, then mixed with the image
    @Override
    protected int passes() {
        return band.getNumber() < 0.5f ? 4 : 0;
    }

    @Override
    protected void route(int pass, ScreenEffectRoute route) {
        switch (pass) {
            case 0:
                route.write(small);
                break;
            case 1:
                route.write(along);
                break;
            case 2:
                route.write(small);
                break;
            default:
                route.readInput().addImage("tiltBlurred", 1, small);
                break;
        }
    }

    @Override
    protected boolean linear() {
        return true;
    }
}
