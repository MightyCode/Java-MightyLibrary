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
 * An occluder written by the game: a turned polygon with equal sides, drawn white into the occlusion image of the
 * lighting (an IOcclusionDrawer: the occluders of the engine are rectangles) and drawn in the world with its color, the
 * same corners in both. Its two materials are made at their first drawing and freed by release. Main thread.
 */
public final class PolygonOccluder implements IOcclusionDrawer {
    private static final int WHITE = 0xFFFFFFFF;

    private final float centerX;
    private final float centerY;
    private final float radius;
    private final int color;
    private float angle;
    private Material occlusion;
    private Material world;
    // The corners around it, x and y, turned by its angle
    private final float[] corners;

    /**
     * @param centerX its center, in world units
     * @param centerY its center, in world units
     * @param radius  from its center to its corners, in world units
     * @param sides   its sides, 3 or more
     */
    public PolygonOccluder(float centerX, float centerY, float radius, int sides, Color4f color) {
        this.centerX = centerX;
        this.centerY = centerY;
        this.radius = radius;
        corners = new float[sides * 2];
        this.color = color.toIntRGBA();
        setAngle(0f);
    }

    /** Its turn around its center, in radians. */
    public void setAngle(float radians) {
        angle = radians;
        int sides = corners.length / 2;
        for (int i = 0; i < sides; ++i) {
            double corner = angle + i * 2 * Math.PI / sides;
            corners[i * 2] = centerX + radius * (float) Math.cos(corner);
            corners[i * 2 + 1] = centerY + radius * (float) Math.sin(corner);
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
            draw(batch, state, WHITE);
    }

    /** Draws it in the world with its color, through this camera, lit as the draws of the scene. */
    public void display(DrawBatch2D batch, Camera2D camera) {
        if (world == null) {
            world = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.ALPHA);
            world.retain();
        }
        int state = batch.state(world, camera);
        if (state >= 0)
            draw(batch, state, color);
    }

    // Triangles around its first corner, each a quad whose last two corners are one
    private void draw(DrawBatch2D batch, int state, int rgba) {
        for (int i = 2; i < corners.length - 2; i += 2)
            batch.quad(state, 0, 0f,
                    corners[0], corners[1], 0f, 0f,
                    corners[i], corners[i + 1], 1f, 0f,
                    corners[i + 2], corners[i + 3], 1f, 1f,
                    corners[i + 2], corners[i + 3], 1f, 1f,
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
