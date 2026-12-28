package io.github.mightycode.mightylib.graphics.renderer._2D.light;

/**
 * How the light looks inside the occluders that stop it (Lighting2D.setOccluderLight, Light2D.setOccluderLight). What
 * is behind an occluder is in the shadow, whatever the look. The occluder that holds the center of the light is lit
 * whole, whatever the look.
 */
public enum EOccluderLight2D {
    /**
     * Full on the faces it lights, then fading to nothing at the shadow depth (Lighting2D.setShadowDepth): nothing at
     * the depth 0.
     */
    FADE,
    /** Nothing enters, whatever the shadow depth: a sharp limit at the outline. */
    DARK,
    /**
     * The first occluder met is lit whole, whatever its thickness and the shadow depth. Occluders that touch each
     * other, as the tiles of a wall, are one; the next one, behind a gap, is in the shadow.
     */
    LIT
}
