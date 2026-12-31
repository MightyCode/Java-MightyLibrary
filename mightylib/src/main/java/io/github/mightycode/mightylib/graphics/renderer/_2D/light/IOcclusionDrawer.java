package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;

/**
 * A free drawing into the occlusion image of a lighting (Lighting2D.addOcclusionDrawer), after its grids and its
 * occluders: what is drawn there stops the light of the lights with shadows (a turned wall, a polygon, the mask of a
 * sprite). Main thread.
 */
@FunctionalInterface
public interface IOcclusionDrawer {
    /**
     * Called with the occlusion image bound (one channel, cleared to 0), after the grids and the occluders: a pixel
     * whose red is above one half stops the light. Draws in world units through {@code camera}, the camera of the
     * light image (the place, zoom and rotation of that of the lighting) with a larger view: a shape covers the same
     * pixels in both images. Its screen (screenToWorld, worldToScreen) is the rectangle of the image, margins included:
     * getViewWidth and getViewHeight units, not the screen of the window. By the batch of the view or alone, with their
     * own material (white shapes).
     */
    void drawOcclusion(Lighting2D lighting, DrawBatch2D batch, Camera2D camera);
}
