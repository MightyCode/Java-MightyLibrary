package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.IOcclusionDrawer;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

/**
 * An occluder written by the game: a turning bar, drawn white into the occlusion image of the lighting (an
 * IOcclusionDrawer) and drawn in the world with its color, the same corners in both.
 */
public class RotatedOccluderRoom extends Scene {
    // @start region=drawer
    /** A rectangle turned around its center, in world units. */
    public static final class TurningBar implements IOcclusionDrawer {
        private static final float[] SIGNS = {-1f, -1f, 1f, -1f, 1f, 1f, -1f, 1f};

        private final float centerX, centerY, halfWidth, halfHeight;
        private final float[] corners = new float[8];
        private Material white;
        private int drawings;

        public TurningBar(float centerX, float centerY, float width, float height) {
            this.centerX = centerX;
            this.centerY = centerY;
            halfWidth = width / 2;
            halfHeight = height / 2;
            setAngle(0f);
        }

        public void setAngle(float radians) {
            float cos = (float) Math.cos(radians);
            float sin = (float) Math.sin(radians);
            for (int i = 0; i < 4; ++i) {
                float x = SIGNS[i * 2] * halfWidth;
                float y = SIGNS[i * 2 + 1] * halfHeight;
                corners[i * 2] = centerX + x * cos - y * sin;
                corners[i * 2 + 1] = centerY + x * sin + y * cos;
            }
        }

        // Called after the grids and the occluders, the image bound: white stops the light
        @Override
        public void drawOcclusion(Lighting2D lighting, DrawBatch2D batch, Camera2D camera) {
            if (white == null) {
                white = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.NONE);
                white.retain();
            }
            int state = batch.state(white, camera, ELightReception2D.NONE);
            if (state < 0)
                return;
            quad(batch, state, 0xFFFFFFFF);
            ++drawings;
        }

        /** Its corners drawn by the batch with this state, in this color (0xRRGGBBAA). */
        public void quad(DrawBatch2D batch, int state, int rgba) {
            batch.quad(state, 0, 0f, corners[0], corners[1], 0f, 0f, corners[2], corners[3], 1f, 0f,
                    corners[4], corners[5], 1f, 1f, corners[6], corners[7], 0f, 1f, rgba);
        }

        /** The times it was drawn into the occlusion image. */
        public int drawings() {
            return drawings;
        }

        /** Frees its material: called by the scene that made it. */
        public void release() {
            if (white != null)
                white.release();
            white = null;
        }
    }
    // @end

    // @start region=scene
    private static final int BAR_COLOR = new Color4f(0.6f, 0.45f, 0.3f, 1f).toIntRGBA();

    private TurningBar bar;
    private Material barColor;
    private float angle;

    @Override
    public void launch(String[] args) {
        setClearColor(0.5f, 0.5f, 0.55f);
        Lighting2D lighting = enableLighting2D();
        lighting.setAmbient(new Color4f(0.05f, 0.05f, 0.1f, 1f));
        lighting.add(new PointLight2D(360, 360).setColor(new Color4f(1f, 0.75f, 0.4f, 1f)).setIntensity(1.5f)
                .setShadows(true).setPosition(100, 150));

        bar = new TurningBar(220, 150, 90, 14);
        lighting.addOcclusionDrawer(bar);
        // The same bar in the world, lit like the rest of the scene
        barColor = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.ALPHA);
        barColor.retain();
    }

    @Override
    public void update() {
        super.update();
        angle += 0.8f * GameTime.DeltaTime();
        bar.setAngle(angle);
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        super.display();
        int state = batch2D().state(barColor, camera2D());
        if (state >= 0)
            bar.quad(batch2D(), state, BAR_COLOR);
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        bar.release();
        barColor.release();
    }
    // @end

    /** The bar of the scene. */
    public TurningBar bar() {
        return bar;
    }
}
