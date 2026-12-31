package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;

/**
 * A free drawing into the light image of a lighting (Lighting2D.addImageDrawer), after its lights: what is drawn there
 * brightens what the lighting lights. Main thread.
 */
@FunctionalInterface
public interface ILightImageDrawer {
    /**
     * Called with the light image bound, after the lights, at the size of the image: draws of linear values in world
     * units through {@code camera}, never through Lighting2D.getCamera: the image can be drawn by another one (its view
     * at the pixels of the image). It can change from a frame to the next: a renderer drawn alone is given it
     * (setReferenceCamera) at each call. By the batch of the view or alone. The blending is the one of the material
     * drawn with: EBlendMode.ADDITIVE adds to the lights, another one replaces what they drew.
     */
    void drawLights(Lighting2D lighting, DrawBatch2D batch, Camera2D camera);
}
