package io.github.mightycode.mightylib.graphics.renderer._2D.light.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;

/**
 * The light mode of a draw, resolved from its reception: kept in its batched state (BatchStateTable.withLight) and
 * sent to its program as mlLightMode (utils/light2D.glsl reads the same numbers). Without GL.
 */
public final class LightModes {
    /** Not lit: the color as it is. */
    public static final int NONE = 0;
    /** Multiplied by the light image at the fragment. */
    public static final int FULL = 1;
    /** Multiplied by the ambient light; with zones of ambient light, their image is read as FULL (IViewLight). */
    public static final int AMBIENT = 2;

    /**
     * The texture unit of the light image (below 16, the units an OpenGL 3.3 fragment shader is sure to have, next to
     * DrawBatch2D.TABLE_UNIT): refused to the materials like it.
     */
    public static final int IMAGE_UNIT = 14;

    private LightModes() {}

    /**
     * The mode of a draw. lit: a lighting is active in its view and the draw goes to the surface of the view;
     * lightingCamera: the draw uses the matrices of the camera of that lighting (read only for INHERIT).
     */
    public static int Resolve(ELightReception2D reception, boolean lit, boolean lightingCamera) {
        if (!lit)
            return NONE;

        switch (reception) {
            case FULL:
                return FULL;
            case AMBIENT:
                return AMBIENT;
            case NONE:
                return NONE;
            case INHERIT:
            default:
                return lightingCamera ? FULL : NONE;
        }
    }
}
