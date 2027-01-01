package io.github.mightycode.mightylib.graphics.renderer.internal;

import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;

/*
 * The pixels of the target per virtual pixel as the uniform of a program (ShaderUniforms.PIXEL_SCALE), sent beside the
 * size of the viewport. Nothing allocated while it stays the same.
 */
public final class PixelScaleValue {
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
        uniform.setObject((float) scale);
    }

    public ShaderValue uniform() {
        return uniform;
    }
}
