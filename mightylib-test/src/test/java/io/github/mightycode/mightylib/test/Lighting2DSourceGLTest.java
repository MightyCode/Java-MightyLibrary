package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import org.junit.jupiter.api.Test;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL11.GL_FLOAT;
import static org.lwjgl.opengl.GL11.GL_RGBA;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.glGetTexImage;

/*
 * A light given by a disc or an oval (PointLight2D.setSource), read in the light image of the scene of
 * Lighting2DShadowGLTest: a unit is a pixel, the light centered on (100, 100), a wall on the column 9 (x from 144 to
 * 159, y from 0 to 127). The center of the pixel n is at n + 0.5.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class Lighting2DSourceGLTest {
    private static final float STEP = 2e-3f;

    private static Lighting2DShadowGLTest.ShadowScene start(SceneRunner runner) {
        runner.start(Lighting2DShadowGLTest.ShadowScene::new).untilLoaded();
        return (Lighting2DShadowGLTest.ShadowScene) runner.scene();
    }

    private static final class Image {
        private final FloatBuffer texels;
        private final int width;
        private final int height;

        // The light image after the changes made to the light
        Image(SceneRunner runner, Lighting2DShadowGLTest.ShadowScene scene) {
            runner.frames(2);
            IRenderTextureBindable image = scene.lighting.getImage();
            width = image.getWidth();
            height = image.getHeight();
            texels = BufferUtils.createFloatBuffer(width * height * 4);
            image.bindRenderTexture(0);
            glGetTexImage(GL_TEXTURE_2D, 0, GL_RGBA, GL_FLOAT, texels);
        }

        float at(int x, int y) {
            return texels.get(((height - 1 - y) * width + x) * 4);
        }
    }

    @Test
    void theLightIsFullOverItsSourceAndFadesFromItsEdge(SceneRunner runner) {
        Lighting2DShadowGLTest.ShadowScene scene = start(runner);
        PointLight2D light = scene.light;
        // An oval of 40 x 20, 80 units from its edge to the one of the light on every side
        light.setSize(200f, 180f).setSource(40f, 20f).setFalloff(1f).setShadows(false);
        Image image = new Image(runner, scene);
        assertEquals(1f, image.at(100, 100), STEP, "its center");
        assertEquals(1f, image.at(118, 100), STEP, "the end of the oval");
        assertEquals(1f, image.at(100, 108), STEP, "its side");
        assertEquals(1f - 40.5f / 80f, image.at(160, 100), STEP, "40.5 units past its end");
        assertEquals(1f - 40.5f / 80f, image.at(100, 150), STEP, "40.5 units past its side: as much");
        // From the end of its segment, (110, 100): 30.5 along x and along y
        float diagonal = (float) Math.sqrt(2 * 30.5 * 30.5) - 10f;
        assertEquals(1f - diagonal / 80f, image.at(140, 130), STEP, "and as far around its end");
        assertEquals(0f, image.at(199, 189), STEP, "nothing in the corner of its box");

        // Turned by a quarter turn, the oval is upright
        light.setSize(180f, 180f).setRotation((float) (Math.PI / 2));
        image = new Image(runner, scene);
        assertEquals(1f, image.at(100, 118), STEP, "its end is down");
        assertTrue(image.at(118, 100) < 0.95f, "its side to the right: " + image.at(118, 100));

        // Without a source: from its center, as before
        light.setSize(200f, 200f).setRotation(0f).setSource(0f, 0f);
        image = new Image(runner, scene);
        assertEquals(1f - 60.5f / 100f, image.at(160, 100), STEP);
        runner.toEmptyScene();
    }

    @Test
    void aSourceAsLargeAsItsLightHasNoWrongValue(SceneRunner runner) {
        Lighting2DShadowGLTest.ShadowScene scene = start(runner);
        scene.light.setSize(60f, 20f).setSource(500f, 500f).setFalloff(2f).setShadows(false);
        Image image = new Image(runner, scene);
        assertEquals(1f, image.at(100, 100), STEP);
        for (int x = 60; x < 140; ++x) {
            float value = image.at(x, 100);
            assertTrue(value >= 0f && value <= 1f + STEP, "at " + x + ": " + value);
        }
        runner.toEmptyScene();
    }

    @Test
    void theShadowOfASourceHasASoftEdge(SceneRunner runner) {
        Lighting2DShadowGLTest.ShadowScene scene = start(runner);
        scene.light.setSize(400f, 400f);
        // A point: lit from y = 100 + 28 * 100 / 44 = 163.6 on at x = 200, by the low left corner of the wall
        Image image = new Image(runner, scene);
        assertEquals(0f, image.at(200, 161), STEP);
        assertEquals(1f, image.at(200, 166), STEP);

        // A disc of 20: its lowest point from y = 151 on, its highest one from 176 on
        scene.light.setSource(20f, 20f);
        image = new Image(runner, scene);
        assertEquals(0f, image.at(200, 147), STEP, "no point of the disc seen");
        assertEquals(1f, image.at(200, 181), STEP, "all of it");
        float last = 0f;
        int between = 0;
        for (int y = 147; y <= 181; ++y) {
            float value = image.at(200, y);
            assertTrue(value >= last - STEP, "it only grows, at " + y + ": " + last + " then " + value);
            if (value > STEP && value < 1f - STEP)
                ++between;
            last = value;
        }
        assertTrue(between >= 15, "a soft edge of about 25 pixels: " + between);
        assertEquals(0.5f, image.at(200, 163), 0.15f, "half of the disc where the point began");
        // Nearer the wall, a thinner edge
        int near = 0;
        for (int y = 128; y < 180; ++y) {
            if (image.at(162, y) > STEP && image.at(162, y) < 1f - STEP)
                ++near;
        }
        assertTrue(near < between, "near the wall " + near + ", far from it " + between);
        runner.toEmptyScene();
    }

    @Test
    void aSourceThatGoesThroughAWallLightsNothingBehindIt(SceneRunner runner) {
        Lighting2DShadowGLTest.ShadowScene scene = start(runner);
        // A disc of radius 40 centered 14 units before the wall: it goes past its other face
        scene.light.setSize(300f, 300f).setPosition(130f, 60f);
        for (float[] source : new float[][]{{80f, 80f}, {80f, 10f}, {10f, 80f}}) {
            scene.light.setSource(source[0], source[1]);
            Image image = new Image(runner, scene);
            for (int y = 5; y <= 100; y += 5)
                assertEquals(0f, image.at(165, y), STEP, source[0] + " x " + source[1] + " at " + y);
            assertEquals(1f, image.at(100, 60), STEP, "its side of the wall");
        }
        runner.toEmptyScene();
    }

    @Test
    void theFaceOfAWallIsLitAsByAPoint(SceneRunner runner) {
        Lighting2DShadowGLTest.ShadowScene scene = start(runner);
        scene.lighting.setShadowDepth(8f);
        scene.light.setSource(20f, 20f);
        Image image = new Image(runner, scene);
        for (int x = 144; x < 160; ++x)
            assertEquals(Lighting2DShadowGLTest.left(x - 143, 8f), image.at(x, 100), STEP, "faded, x " + x);
        assertEquals(0f, image.at(155, 100), STEP, "12 pixels into it");
        assertEquals(0f, image.at(170, 60), STEP, "behind it");

        // Its center in the wall: the wall that holds it is lit whole, as by a point
        scene.light.setPosition(150f, 60f);
        image = new Image(runner, scene);
        assertEquals(1f, image.at(158, 60), STEP);
        runner.toEmptyScene();
    }
}
