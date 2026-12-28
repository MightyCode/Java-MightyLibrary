package io.github.mightycode.mightylib.graphics.renderer;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.IGlowSurface;
import io.github.mightycode.mightylib.graphics.shader.Shader;

// Before a draw, batched or alone, its program in use and its textures not bound yet (the glow image may be made here):
// the glow sent to its program
final class GlowDraws {
    private static final Float NONE = 0f;

    private GlowDraws() {}

    // The value given (boxed once by its material), or 0 when the target has no glow image to write
    static Float Before(Shader program, Float glow, EBlendMode blendMode) {
        GLContext context = GLContext.currentOrNull();
        IGlowSurface surface = context == null ? null : context.boundGlowSurface();
        if (surface == null)
            return NONE;
        // Multiplied, the glow under the draw would be erased
        boolean writes = program.writesGlow() && blendMode != EBlendMode.MULTIPLY;
        return surface.beforeDraw(writes, glow) > 0f ? glow : NONE;
    }
}
