package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ILightImageDrawer;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

/**
 * A free drawing into the light image of the lighting (an ILightImageDrawer): the shaft of light under a window, a
 * trapezoid added to the light of the lights (its color read as linear values: the image is linear), never stopped
 * by the occluders. Its material is made at its first drawing and freed by release. Main thread.
 */
public final class WindowShaft implements ILightImageDrawer {
    private final float[] corners;
    private final int color;
    private Material material;

    /**
     * @param top      the top of the shaft (the window), in world units
     * @param left     the left of the window, in world units
     * @param width    the width of the window, in world units
     * @param bottom   the bottom of the shaft (the floor), in world units
     * @param slant    how far right the shaft goes at the floor, in world units
     */
    public WindowShaft(float left, float top, float width, float bottom, float slant, Color4f color) {
        corners = new float[]{left, top, left + width, top, left + width + slant, bottom, left + slant, bottom};
        this.color = color.toIntRGBA();
    }

    @Override
    public void drawLights(Lighting2D lighting, DrawBatch2D batch, Camera2D camera) {
        if (material == null) {
            material = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.ADDITIVE);
            material.retain();
        }
        int state = batch.state(material, camera, ELightReception2D.NONE);
        if (state < 0)
            return;
        batch.quad(state, 0, 0f,
                corners[0], corners[1], 0f, 0f,
                corners[2], corners[3], 1f, 0f,
                corners[4], corners[5], 1f, 1f,
                corners[6], corners[7], 0f, 1f,
                color);
    }

    /** Frees its material; drawn again, it makes another. */
    public void release() {
        if (material != null) {
            material.release();
            material = null;
        }
    }
}
