package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import org.joml.Vector2f;

/**
 * The occlusion image of a lighting (Lighting2D.occlusion), read only: one channel, a red above one half where the
 * light of the lights with shadows stops: each of its pixels is a pixel of the light image (Lighting2D.getImage),
 * whatever the zoom, the rotation and the place of the camera, with a margin of whole pixels around it for the lights
 * that reach out of it. It covers the rectangle x, y, width, height of pixels of the light image (0, 0: its top left
 * corner, y down, negative in the margin), drawn at the bottom left of its texture (which can be larger), its top
 * row at the top of the rectangle; outside it nothing occludes. Drawn once per frame before the lights while a light
 * with shadows is in the view. Main thread.
 */
public interface IOcclusion2D {
    /** Whether the image was drawn for the last drawing of the light image (false: nothing occludes). */
    boolean isDrawn();

    /** Its texture (R8), null before its first drawing. */
    IRenderTextureBindable texture();

    /**
     * Left side of the rectangle, in pixels of the light image: 0, less with a margin, more when that image itself is
     * larger than the limit (Lighting2D.setOcclusionLimit).
     */
    int x();

    /**
     * Top side of the rectangle, in pixels of the light image: 0, less with a margin, more when that image itself is
     * larger than the limit (Lighting2D.setOcclusionLimit).
     */
    int y();

    /** Width of the rectangle, in pixels. */
    int width();

    /** Height of the rectangle, in pixels. */
    int height();

    /**
     * Its pixels in one world unit at the last drawing: the pixels per unit of the camera of the lighting x its zoom
     * (with another zoom along x than along y, the square root of their product).
     */
    float pixelsPerUnit();

    /**
     * Writes where a point of the world (units) is in the texture into out and returns it: in texels, x right from its
     * left column, y up from its bottom row (the coordinates of shadow2D in utils/shadow2D.glsl), for the image of the
     * last drawing.
     */
    Vector2f toOcclusion(float x, float y, Vector2f out);
}
