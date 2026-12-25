package io.github.mightycode.mightylib.graphics.renderer;

import io.github.mightycode.mightylib.graphics.shader.ShaderUniforms;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector4f;

import java.util.Objects;

/*
 * The flash of a renderer: a color and its amount in 4 bytes (what a batched draw writes with its vertices), and the
 * same values as the uniform of a program drawn alone (utils/flash.glsl): the same picture both ways. Without GL.
 */
final class FlashValue {
    // Not new Vector4f(), whose w is 1: the whole flash
    private final Vector4f values = new Vector4f(0f);
    private final ShaderValue uniform = new ShaderValue(ShaderUniforms.FLASH, Vector4f.class, values);
    private int rgba;

    // The color is copied, its alpha ignored; the amount is kept in 0..1
    void set(Color4f color, float amount) {
        Objects.requireNonNull(color, "color");
        if (Float.isNaN(amount))
            throw new IllegalArgumentException("The amount of a flash is not a number");

        int alpha = Math.round(Math.max(0f, Math.min(1f, amount)) * 255f);
        // Without amount the color means nothing: the value of a renderer that never flashed
        int packed = alpha == 0 ? 0 : (color.toIntRGBA() & 0xFFFFFF00) | alpha;
        if (packed == rgba)
            return;

        rgba = packed;
        values.set((packed >>> 24) / 255f, ((packed >> 16) & 0xFF) / 255f, ((packed >> 8) & 0xFF) / 255f, alpha / 255f);
        uniform.markChanged();
    }

    void clear() {
        if (rgba == 0)
            return;

        rgba = 0;
        values.zero();
        uniform.markChanged();
    }

    // RGBA in an int, the amount in the alpha: 0 without flash
    int rgba() {
        return rgba;
    }

    ShaderValue uniform() {
        return uniform;
    }
}
