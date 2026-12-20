package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import org.joml.Vector2f;

/**
 * The occlusion image of a lighting (Lighting2D.occlusion), read only: one channel, a red above one half where the
 * light of the lights with shadows stops, aligned on the axes of the world, one pixel per pixel of the camera of the
 * lighting (occlusion pixels: world units x its pixels per unit, y down). It covers the rectangle x, y, width, height
 * of occlusion pixels, drawn at the bottom left of its texture (which can be larger), its top row at the top of the
 * rectangle; outside it nothing occludes. Drawn once per frame before the lights while a light with shadows is in the
 * view. Main thread.
 */
public interface IOcclusion2D {
    /** Whether the image was drawn for the last drawing of the light image (false: nothing occludes). */
    boolean isDrawn();

    /** Its texture (R8), null before its first drawing. */
    IRenderTextureBindable texture();

    /** Occlusion pixel of the left side of the rectangle. */
    int x();

    /** Occlusion pixel of the top side of the rectangle. */
    int y();

    /** Width of the rectangle, in pixels. */
    int width();

    /** Height of the rectangle, in pixels. */
    int height();

    /** Occlusion pixels in one world unit: those of the camera of the lighting at the last drawing. */
    float pixelsPerUnit();

    /**
     * Writes where a point of the world (units) is in the texture into out and returns it: in texels, x right from its
     * left column, y up from its bottom row (the coordinates of shadow2D in utils/shadow2D.glsl), for the image of the
     * last drawing.
     */
    Vector2f toOcclusion(float x, float y, Vector2f out);
}
