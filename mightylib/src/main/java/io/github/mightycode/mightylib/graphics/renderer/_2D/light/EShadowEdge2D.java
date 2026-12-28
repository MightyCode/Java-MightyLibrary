package io.github.mightycode.mightylib.graphics.renderer._2D.light;

/**
 * The edge of the shadows a light casts (Lighting2D.setShadowEdge, Light2D.setShadowEdge). Its width is the one of a
 * pixel of the view, whatever the zoom; for a softer shadow, give the light a source (PointLight2D.setSource).
 */
public enum EShadowEdge2D {
    /** Each pixel lit or in the shadow: the edge is a stair of pixels, as in a pixel art. */
    HARD,
    /**
     * Anti-aliased: a pixel the edge goes through is lit in part. For shapes drawn smooth; costs more GPU time. The
     * outline of the occluders themselves stays the one of their pixels.
     */
    SMOOTH
}
