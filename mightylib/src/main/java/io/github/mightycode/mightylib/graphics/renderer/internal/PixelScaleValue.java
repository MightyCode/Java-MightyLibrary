package io.github.mightycode.mightylib.graphics.renderer.internal;

import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;

/*
 * The pixels of the target per virtual pixel as the uniform of a program (ShaderUniforms.PIXEL_SCALE), sent beside the
 * size of the viewport. Nothing allocated for the usual scales: a pass of an effect that draws into a surface of the
 * virtual size then into a finer one changes it twice per frame.
 */
public final class PixelScaleValue {
    // From 1 on: 16 is a virtual height of 135 in a window of 2160
    private static final Float[] USUAL = new Float[16];

    static {
        for (int i = 0; i < USUAL.length; ++i)
            USUAL[i] = i + 1f;
    }

    private final ShaderValue uniform = new ShaderValue(ShaderUniforms.PIXEL_SCALE, Float.class, 1f);
    private int scale = 1;

    // The pixels of a surface per virtual pixel, from its width and the one of the virtual scene (1 or more)
    public static int OfSurface(int surfaceWidth, int virtualWidth) {
        return Math.max(1, surfaceWidth / Math.max(1, virtualWidth));
    }

    public void set(int scale) {
        if (scale == this.scale)
            return;

        this.scale = scale;
        uniform.setObject(scale >= 1 && scale <= USUAL.length ? USUAL[scale - 1] : Float.valueOf(scale));
    }

    public ShaderValue uniform() {
        return uniform;
    }
}
