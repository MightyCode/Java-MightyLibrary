package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;

/**
 * A free drawing into the light image of a lighting (Lighting2D.addImageDrawer), after its lights: what is drawn there
 * brightens what the lighting lights. Main thread.
 */
@FunctionalInterface
public interface ILightImageDrawer {
    /**
     * Called with the light image bound, after the lights, at the size of the image: added draws (EBlendMode.ADDITIVE)
     * of linear values through the camera of the lighting, by the batch of the view or alone.
     */
    void drawLights(Lighting2D lighting, DrawBatch2D batch);
}
