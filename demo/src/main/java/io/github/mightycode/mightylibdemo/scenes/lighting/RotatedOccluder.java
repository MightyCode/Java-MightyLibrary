package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.IOcclusionDrawer;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

/**
 * An occluder written by the game: a turned rectangle, drawn white into the occlusion image of the lighting (an
 * IOcclusionDrawer: the occluders of the engine are axis-aligned) and drawn in the world with its color, the same
 * corners in both. Its two materials are made at their first drawing and freed by release. Main thread.
 */
public final class RotatedOccluder implements IOcclusionDrawer {
    private static final int WHITE = 0xFFFFFFFF;
    private static final float[] SIGNS = {-1f, -1f, 1f, -1f, 1f, 1f, -1f, 1f};

    private final float centerX;
    private final float centerY;
    private final float halfWidth;
    private final float halfHeight;
    private final int color;
    private float angle;
    private Material occlusion;
    private Material world;
    // The corners around it, x and y, turned by its angle
    private final float[] corners = new float[8];

    /**
     * @param centerX its center, in world units
     * @param centerY its center, in world units
     * @param width   its width before it turns, in world units
     * @param height  its height before it turns, in world units
     */
    public RotatedOccluder(float centerX, float centerY, float width, float height, Color4f color) {
        this.centerX = centerX;
        this.centerY = centerY;
        halfWidth = width * 0.5f;
        halfHeight = height * 0.5f;
        this.color = color.toIntRGBA();
        setAngle(0f);
    }

    /** Its turn around its center, in radians. */
    public void setAngle(float radians) {
        angle = radians;
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        for (int i = 0; i < 4; ++i) {
            float x = SIGNS[i * 2] * halfWidth;
            float y = SIGNS[i * 2 + 1] * halfHeight;
            corners[i * 2] = centerX + x * cos - y * sin;
            corners[i * 2 + 1] = centerY + x * sin + y * cos;
        }
    }

    public float getAngle() {
        return angle;
    }

    // White on the occlusion image: it stops the light of the lights with shadows
    @Override
    public void drawOcclusion(Lighting2D lighting, DrawBatch2D batch, Camera2D camera) {
        if (occlusion == null) {
            occlusion = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.NONE);
            occlusion.retain();
        }
        int state = batch.state(occlusion, camera, ELightReception2D.NONE);
        if (state >= 0)
            quad(batch, state, WHITE);
    }

    /** Draws it in the world with its color, through this camera, lit as the draws of the scene. */
    public void display(DrawBatch2D batch, Camera2D camera) {
        if (world == null) {
            world = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.ALPHA);
            world.retain();
        }
        int state = batch.state(world, camera);
        if (state >= 0)
            quad(batch, state, color);
    }

    private void quad(DrawBatch2D batch, int state, int rgba) {
        batch.quad(state, 0, 0f,
                corners[0], corners[1], 0f, 0f,
                corners[2], corners[3], 1f, 0f,
                corners[4], corners[5], 1f, 1f,
                corners[6], corners[7], 0f, 1f,
                rgba);
    }

    /** Frees its materials; drawn again, it makes others. */
    public void release() {
        if (occlusion != null)
            occlusion.release();
        if (world != null)
            world.release();
        occlusion = null;
        world = null;
    }
}
