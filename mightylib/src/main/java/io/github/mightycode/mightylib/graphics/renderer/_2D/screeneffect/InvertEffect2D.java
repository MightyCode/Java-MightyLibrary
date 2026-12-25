package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.resources.EngineResources;

/** Inverts the colors of the image (the negative of the sRGB values), mixed with the image by its intensity. */
public final class InvertEffect2D extends ScreenEffect2D {
    /** The name of the effect in a chain, unless another one is given. */
    public static final String NAME = "invert";

    public InvertEffect2D() {
        this(NAME);
    }

    public InvertEffect2D(String name) {
        super(name, EngineResources.SCREEN_INVERT);
    }
}
