package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.EShadowEdge2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.IOcclusionDrawer;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

/**
 * An occluder written by the game: a turning triangle, a shape the engine has no occluder for, drawn white into the
 * occlusion image of the lighting (an IOcclusionDrawer) and drawn in the world with its color, the same corners in
 * both.
 */
public class TriangleOccluderRoom extends Scene {
    // @start region=drawer
    /** A triangle with equal sides turned around its center, in world units. */
    public static final class TurningTriangle implements IOcclusionDrawer {
        private final float centerX, centerY, radius;
        private final float[] corners = new float[6];
        private Material white;
        private int drawings;

        /** @param radius from its center to its corners */
        public TurningTriangle(float centerX, float centerY, float radius) {
            this.centerX = centerX;
            this.centerY = centerY;
            this.radius = radius;
            setAngle(0f);
        }

        public void setAngle(float radians) {
            for (int i = 0; i < 3; ++i) {
                double corner = radians + i * 2 * Math.PI / 3;
                corners[i * 2] = centerX + radius * (float) Math.cos(corner);
                corners[i * 2 + 1] = centerY + radius * (float) Math.sin(corner);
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
            draw(batch, state, 0xFFFFFFFF);
            ++drawings;
        }

        /** Drawn by the batch with this state, in this color (0xRRGGBBAA): a quad whose last two corners are one. */
        public void draw(DrawBatch2D batch, int state, int rgba) {
            batch.quad(state, 0, 0f, corners[0], corners[1], 0f, 0f, corners[2], corners[3], 1f, 0f,
                    corners[4], corners[5], 1f, 1f, corners[4], corners[5], 1f, 1f, rgba);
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
    private static final int TRIANGLE_COLOR = new Color4f(0.6f, 0.45f, 0.3f, 1f).toIntRGBA();

    private TurningTriangle triangle;
    private Material triangleColor;
    private float angle;

    @Override
    public void launch(String[] args) {
        setClearColor(0.5f, 0.5f, 0.55f);
        Lighting2D lighting = enableLighting2D();
        lighting.setAmbient(new Color4f(0.05f, 0.05f, 0.1f, 1f));
        // No stair of pixels along the shadow of a shape that turns
        lighting.setShadowEdge(EShadowEdge2D.SMOOTH);
        lighting.add(new PointLight2D(360, 360).setColor(new Color4f(1f, 0.75f, 0.4f, 1f)).setIntensity(1.5f)
                .setShadows(true).setPosition(100, 150));

        triangle = new TurningTriangle(220, 150, 40);
        lighting.addOcclusionDrawer(triangle);
        // The same triangle in the world, lit like the rest of the scene
        triangleColor = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.ALPHA);
        triangleColor.retain();
    }

    @Override
    public void update() {
        super.update();
        angle += 0.8f * GameTime.DeltaTime();
        triangle.setAngle(angle);
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        super.display();
        int state = batch2D().state(triangleColor, camera2D());
        if (state >= 0)
            triangle.draw(batch2D(), state, TRIANGLE_COLOR);
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        triangle.release();
        triangleColor.release();
    }
    // @end

    /** The triangle of the scene. */
    public TurningTriangle triangle() {
        return triangle;
    }
}
