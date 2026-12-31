package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormats;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.EShadowEdge2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.IOcclusion2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Light2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;
import java.util.Random;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL11.GL_FLOAT;
import static org.lwjgl.opengl.GL11.GL_RED;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.glGetTexImage;

/*
 * The paths of the lights jump over the empty cells of the occlusion image: the same light image, bit for bit, as the
 * shader of the test that reads them texel by texel (sources/linearshadows), on occluders drawn at random.
 */
@MightySceneTest(config = Lighting2DSkipGLTest.Config.class, sources = "src/test/sources/linearshadows")
class Lighting2DSkipGLTest {
    private static final String LINEAR = "kitLinearLight2D";

    static final class Plugin implements IPlugin {
        @Override
        public String namespace() {
            return "kitlights";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.shaders().batchFormat(LINEAR, BatchFormats.LIGHT);
        }
    }

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            // A small view: the CI reads each path texel by texel on the processor
            return new SceneRunnerTest.Config().get().setWindowSize(640, 360).setVirtualSize(640, 360)
                    .addPlugin(new Plugin());
        }
    }

    public static final class RandomScene extends Scene {
        Lighting2D lighting;
        ShaderLight jumping;
        ShaderLight linear;
        Material white;
        // Corners of the quads, 8 by 8, in world units
        float[] quads = {};

        @Override
        public void launch(String[] args) {
            lighting = enableLighting2D();
            lighting.setAmbient(new Color4f(0f, 0f, 0f, 1f));
            jumping = new ShaderLight(EngineResources.LIGHT_2D);
            linear = new ShaderLight(LINEAR);
            lighting.add(jumping.setShadows(true));
            lighting.add(linear.setShadows(true));
            white = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.NONE);
            white.retain();
            lighting.addOcclusionDrawer((drawn, batch, camera) -> {
                int state = batch.state(white, camera, ELightReception2D.NONE);
                for (int i = 0; state >= 0 && i < quads.length; i += 8)
                    batch.quad(state, 0, 0f, quads[i], quads[i + 1], 0f, 0f, quads[i + 2], quads[i + 3], 1f, 0f,
                            quads[i + 4], quads[i + 5], 1f, 1f, quads[i + 6], quads[i + 7], 0f, 1f, 0xFFFFFFFF);
            });
        }

        @Override
        public void display() {
            setVirtualScene();
            clear();
            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            super.unload();
            white.release();
            jumping.material.release();
            linear.material.release();
        }
    }

    // A square light without falloff drawn by a shader, given by a disc of a radius (0: a point)
    static final class ShaderLight extends Light2D {
        private static final float[] CORNERS = {-1f, -1f, 1f, -1f, 1f, 1f, -1f, 1f};
        final Material material;
        float half = 300f;
        float radius;
        private final Vector3f color = new Vector3f();
        private final Vector4f shadow = new Vector4f();
        private final Vector2f corner = new Vector2f();

        ShaderLight(String shader) {
            material = new Material(shader).setMainTexture(EngineResources.WHITE_TEXTURE)
                    .setBlendMode(EBlendMode.ADDITIVE);
            material.retain();
        }

        @Override
        protected boolean bounds(float x, float y, Vector4f out) {
            out.set(x - half, y - half, x + half, y + half);
            return true;
        }

        @Override
        protected void draw(Lighting2D lighting, DrawBatch2D batch, Camera2D camera, float x, float y,
                            float intensity) {
            int state = batch.state(lighting.bindOcclusion(material), camera, ELightReception2D.NONE);
            assertTrue(state >= 0, "the shader is loaded");
            linearColor(color).mul(intensity);
            assertTrue(lighting.shadowOf(this, x, y, shadow));
            batch.beginDraw(state);
            for (int i = 0; i < 4; ++i) {
                float cornerX = x + CORNERS[i * 2] * half;
                float cornerY = y + CORNERS[i * 2 + 1] * half;
                batch.put(cornerX, cornerY);
                batch.put(CORNERS[i * 2], CORNERS[i * 2 + 1]);
                batch.put(CORNERS[i * 2] < 0f ? 0f : 1f, CORNERS[i * 2 + 1] < 0f ? 0f : 1f);
                batch.put(0f, 1f, 0f, 1f);
                batch.put(color.x, color.y, color.z, 0f);
                lighting.occlusion().toOcclusion(cornerX, cornerY, corner);
                batch.put(corner.x, corner.y);
                batch.put(shadow.x, shadow.y, shadow.z, shadow.w);
                batch.put(half, half, radius, radius);
                batch.put(0f, 0f, radius * lighting.occlusion().pixelsPerUnit());
            }
            batch.index(0);
            batch.index(1);
            batch.index(2);
            batch.index(0);
            batch.index(2);
            batch.index(3);
            batch.endDraw();
        }
    }

    private static float[] lightImage(SceneRunner runner, RandomScene scene, ShaderLight light) {
        scene.jumping.setEnabled(light == scene.jumping);
        scene.linear.setEnabled(light == scene.linear);
        runner.frames(1);
        IRenderTextureBindable image = scene.lighting.getImage();
        FloatBuffer texels = BufferUtils.createFloatBuffer(image.getWidth() * image.getHeight());
        image.bindRenderTexture(0);
        glGetTexImage(GL_TEXTURE_2D, 0, GL_RED, GL_FLOAT, texels);
        float[] red = new float[texels.capacity()];
        texels.get(red);
        return red;
    }

    // One level of the occlusion image, whole
    private static float[] occlusionLevel(IRenderTextureBindable image, int level) {
        FloatBuffer texels = BufferUtils.createFloatBuffer((image.getWidth() >> level) * (image.getHeight() >> level));
        image.bindRenderTexture(0);
        glGetTexImage(GL_TEXTURE_2D, level, GL_RED, GL_FLOAT, texels);
        float[] red = new float[texels.capacity()];
        texels.get(red);
        return red;
    }

    // Quads of every size and turn: thin ones, crossed ones, some around the light
    private static float[] quads(Random random, int count, float width, float height) {
        float[] quads = new float[count * 8];
        for (int i = 0; i < count; ++i) {
            float centerX = random.nextFloat() * width;
            float centerY = random.nextFloat() * height;
            float halfWidth = 0.5f + random.nextFloat() * random.nextFloat() * 60;
            float halfHeight = 0.5f + random.nextFloat() * random.nextFloat() * 30;
            double angle = random.nextInt(3) == 0 ? 0 : random.nextDouble() * Math.PI;
            for (int j = 0; j < 4; ++j) {
                float x = j == 0 || j == 3 ? -halfWidth : halfWidth;
                float y = j < 2 ? -halfHeight : halfHeight;
                quads[i * 8 + j * 2] = (float) (centerX + x * Math.cos(angle) - y * Math.sin(angle));
                quads[i * 8 + j * 2 + 1] = (float) (centerY + x * Math.sin(angle) + y * Math.cos(angle));
            }
        }
        return quads;
    }

    // Levels left full would give the same light image, and nothing jumped over
    @Test
    void theReducedLevelsSayWhereTheOcclusionImageIsEmpty(SceneRunner runner) {
        runner.start(RandomScene::new).untilLoaded().frames(2);
        RandomScene scene = (RandomScene) runner.scene();
        scene.quads = quads(new Random(20261228), 6, scene.camera2D().getViewWidth(), scene.camera2D().getViewHeight());
        runner.frames(1);
        IOcclusion2D occlusion = scene.lighting.occlusion();
        assertTrue(occlusion.isDrawn());
        IRenderTextureBindable image = occlusion.texture();
        float[] before = occlusionLevel(image, 0);
        for (int level = 1; level <= 4; ++level) {
            float[] cells = occlusionLevel(image, level);
            int stride = image.getWidth() >> level;
            int strideBefore = image.getWidth() >> (level - 1);
            int cell = 1 << level;
            int empty = 0;
            int held = 0;
            for (int y = 0; y < (occlusion.height() + cell - 1) / cell; ++y) {
                for (int x = 0; x < (occlusion.width() + cell - 1) / cell; ++x) {
                    int under = y * 2 * strideBefore + x * 2;
                    float most = Math.max(Math.max(before[under], before[under + 1]),
                            Math.max(before[under + strideBefore], before[under + strideBefore + 1]));
                    assertEquals(most, cells[y * stride + x], "level " + level + ", cell " + x + ", " + y);
                    if (most > 0.5f)
                        ++held;
                    else
                        ++empty;
                }
            }
            assertTrue(empty > 0 && held > 0, "level " + level + ": " + empty + " empty, " + held + " held");
            before = cells;
        }
        runner.toEmptyScene();
    }

    @Test
    void theLightImageIsTheOneOfPathsReadTexelByTexel(SceneRunner runner) {
        runner.start(RandomScene::new).untilLoaded().frames(2);
        RandomScene scene = (RandomScene) runner.scene();
        Random random = new Random(20261228);
        for (int zoom : new int[]{1, 3}) {
            scene.camera2D().setZoomLevel(zoom);
            scene.camera2D().setPos(0f, 0f);
            float width = scene.camera2D().getViewWidth();
            float height = scene.camera2D().getViewHeight();
            for (int i = 0; i < 24; ++i) {
                scene.quads = quads(random, 4 + random.nextInt(30), width, height);
                float x = random.nextFloat() * width;
                float y = random.nextFloat() * height;
                float radius = i % 2 == 0 ? 0f : 2 + random.nextFloat() * 12;
                EShadowEdge2D edge = i % 4 < 2 ? EShadowEdge2D.HARD : EShadowEdge2D.SMOOTH;
                for (ShaderLight light : new ShaderLight[]{scene.jumping, scene.linear}) {
                    light.radius = radius;
                    light.setPosition(x, y).setShadowDepth(i % 3 == 0 ? 0f : 12f).setShadowEdge(edge);
                }
                float[] jumping = lightImage(runner, scene, scene.jumping);
                float[] linear = lightImage(runner, scene, scene.linear);
                int different = 0;
                int lit = 0;
                for (int j = 0; j < linear.length; ++j) {
                    if (Float.floatToIntBits(linear[j]) != Float.floatToIntBits(jumping[j]))
                        ++different;
                    if (linear[j] > 0f)
                        ++lit;
                }
                String where = "zoom " + zoom + ", scene " + i + ", source " + radius + ", " + edge;
                assertTrue(lit > 100, where + ": something is lit");
                assertEquals(0, different, where + ": pixels that differ");
            }
        }
        runner.toEmptyScene();
    }
}
