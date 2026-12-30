package io.github.mightycode.mightylib.graphics.renderer._2D.light;

/**
 * How a 2D draw receives the light of its view. Without a lighting active, or drawn into another target than the
 * surface of its view, a draw is never lit.
 */
public enum ELightReception2D {
    /** FULL when the draw uses the camera of the lighting of its view, NONE otherwise (a HUD on the screen camera). */
    INHERIT,
    /** Multiplied by the light image: the ambient light, its zones and the lights. */
    FULL,
    /** Multiplied by the ambient light and its zones alone, the lights ignored (a far background). */
    AMBIENT,
    /** Drawn as it is, never darkened (emissive: a lamp, a glowing sign). */
    NONE
}
