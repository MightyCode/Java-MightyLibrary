package io.github.mightycode.mightylib.graphics.renderer.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;

/*
 * A rectangle over the whole target bound (normalized device coordinates, no camera), drawn alone with its own
 * material: the final pass of a view, the passes of its full screen effects. Its vertex shader is
 * framebuffers/postProcessingV.glsl (output texCoords); the texture read is the main texture of its material, or
 * the one left bound on unit 0. Never lit.
 */
public final class FullScreenPass extends RectangleRenderer {
    public FullScreenPass(String shaderName) {
        super(shaderName);
        setLightReception(ELightReception2D.NONE);
    }

    @Override
    protected float[] calculatePosition() {
        return WholeTarget();
    }

    // The corners of the target, in normalized device coordinates
    public static float[] WholeTarget() {
        return new float[]{
                -1, 1,
                -1, -1,
                1, -1,
                1, 1
        };
    }

    // A value sent only when the program of the pass has its uniform
    public FullScreenPass optional(ShaderValue value) {
        putOptionalValue(value.getName(), value);
        return this;
    }
}
