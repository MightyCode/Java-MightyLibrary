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
