package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.OccluderGrids;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL11.GL_FLOAT;
import static org.lwjgl.opengl.GL11.GL_RGBA;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.glGetTexImage;

/*
 * The light image of a lighting with shadows read back: a camera at 1 pixel per unit at the origin (a unit is a pixel
 * of the view and of the occlusion image), a black ambient, a white light of 200 x 200 units without falloff centered
 * on (100, 100) with shadows, a grid of cells of 16 pixels. The wall: the column 9 (x from 144 to 159), rows 0 to 7
 * (y from 0 to 127).
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class Lighting2DShadowGLTest {
    static Consumer<ShadowScene> setup = scene -> {};

    public static final class ShadowScene extends Scene {
        Lighting2D lighting;
        final ArrayArcadeGrid grid = new ArrayArcadeGrid(40, 30, 16).fill(9, 0, 1, 8, EArcadeCell.SOLID);
        final PointLight2D light = new PointLight2D(200f, 200f);
        boolean air;

        @Override
        public void launch(String[] args) {
            camera2D().setPixelsPerUnit(1f);
            lighting = enableLighting2D();
            lighting.setAmbient(new Color4f(0f, 0f, 0f, 1f));
            lighting.addOccluderGrid(OccluderGrids.of(grid, 1f));
            light.setFalloff(0f).setShadows(true).setPosition(100f, 100f);
            lighting.add(light);
            setup.accept(this);
        }

        @Override
        public void display() {
            setClearColor(new Color4f(0f, 0f, 0f, 1f));
            setVirtualScene();
            clear();
            if (air)
                lighting.drawAir();
            setAndDisplayRealScene();
        }
    }

    private static ShadowScene start(SceneRunner runner, Consumer<ShadowScene> setUp) {
        setup = setUp;
        try {
            runner.start(ShadowScene::new).untilLoaded();
            runner.frames(2);
            return (ShadowScene) runner.scene();
        } finally {
            setup = scene -> {};
        }
    }

    // The red of the light image at a pixel of the view (0 to 1 for a white light of intensity 1)
    private static final class Light {
        private final FloatBuffer texels;
        private final int width;
        private final int height;

        Light(Lighting2D lighting) {
            IRenderTextureBindable image = lighting.getImage();
            width = image.getWidth();
            height = image.getHeight();
            texels = BufferUtils.createFloatBuffer(width * height * 4);
            image.bindRenderTexture(0);
            glGetTexImage(GL_TEXTURE_2D, 0, GL_RGBA, GL_FLOAT, texels);
        }

        float at(int x, int y) {
            // Its top row at the top of the view
            return texels.get(((height - 1 - y) * width + x) * 4);
        }
    }

    @Test
    void aWallStopsTheLight(SceneRunner runner) {
        ShadowScene scene = start(runner, s -> {});
        assertTrue(scene.lighting.isShadowed(scene.light));
        Light light = new Light(scene.lighting);
        assertEquals(1f, light.at(120, 100), 1e-3f, "before the wall");
        assertEquals(0f, light.at(170, 100), 1e-3f, "behind the wall");
        assertEquals(0f, light.at(150, 100), 1e-3f, "in the wall: depth 0");
        assertEquals(1f, light.at(170, 190), 1e-3f, "below the wall: free path");
        assertEquals(1f, light.at(60, 30), 1e-3f);
        runner.toEmptyScene();
    }

    @Test
    void aThinWallStopsTheLightToo(SceneRunner runner) {
        ShadowScene scene = start(runner, s -> s.grid.fill(9, 0, 1, 8, EArcadeCell.EMPTY)
                .setBoxes(9, 6, EArcadeCell.SOLID, 0, 0, 1, 16));
        Light light = new Light(scene.lighting);
        // The box: x 144, y from 96 to 111
        assertEquals(0f, light.at(170, 104), 1e-3f, "behind a wall of one pixel");
        assertEquals(1f, light.at(170, 60), 1e-3f, "beside it");
        runner.toEmptyScene();
    }

    @Test
    void theDepthLightsTheFaceOfTheWall(SceneRunner runner) {
        ShadowScene scene = start(runner, s -> s.lighting.setShadowDepth(8f));
        Light light = new Light(scene.lighting);
        assertEquals(1f, light.at(150, 100), 1e-3f, "7 pixels into the wall");
        assertEquals(0f, light.at(155, 100), 1e-3f, "12 pixels into it");
        assertEquals(0f, light.at(170, 100), 1e-3f, "behind it: the wall ended before the fragment");

        // Its own depth wins over the one of the lighting
        scene.light.setShadowDepth(16f);
        runner.frames(1);
        light = new Light(scene.lighting);
        assertEquals(16f, scene.lighting.shadowDepthOf(scene.light));
        assertEquals(1f, light.at(159, 100), 1e-3f, "the whole cell");
        assertEquals(0f, light.at(170, 100), 1e-3f);
        runner.toEmptyScene();
    }

    @Test
    void theDepthIsMeasuredFromTheFaceEntered(SceneRunner runner) {
        ShadowScene scene = start(runner, s -> s.lighting.setShadowDepth(8f));
        Light light = new Light(scene.lighting);
        // A path at 45 degrees enters the wall by its left face (x 144): 8 pixels deep whatever its length inside
        assertEquals(1f, light.at(151, 49), 1e-3f, "8 pixels from the face, 11 along the path");
        assertEquals(0f, light.at(152, 48), 1e-3f, "9 pixels from the face");

        // A floor (y from 128 to 143) under a grazing light: the path enters its top face far before the fragment
        scene.grid.fill(9, 0, 1, 8, EArcadeCell.EMPTY).fill(2, 8, 10, 1, EArcadeCell.SOLID);
        scene.light.setSize(400f, 400f).setPosition(40f, 100f);
        runner.frames(1);
        light = new Light(scene.lighting);
        assertEquals(1f, light.at(150, 135), 1e-3f, "8 pixels under the face, 23 along the path");
        assertEquals(0f, light.at(150, 136), 1e-3f, "9 pixels under the face");
        assertEquals(0f, light.at(150, 150), 1e-3f, "under the floor: never crossed");

        // A floor thinner than the depth is lit whole
        scene.lighting.setShadowDepth(16f);
        runner.frames(1);
        light = new Light(scene.lighting);
        assertEquals(1f, light.at(150, 143), 1e-3f, "its last row");
        assertEquals(0f, light.at(150, 150), 1e-3f);
        runner.toEmptyScene();
    }

    @Test
    void aLightInAWallLightsAround(SceneRunner runner) {
        ShadowScene scene = start(runner, s -> s.light.setPosition(150f, 100f));
        Light light = new Light(scene.lighting);
        assertEquals(1f, light.at(120, 100), 1e-3f, "the wall around the light is skipped");
        assertEquals(1f, light.at(190, 100), 1e-3f);
        runner.toEmptyScene();
    }

    @Test
    void withoutShadowsTheLightIsUnchanged(SceneRunner runner) {
        ShadowScene scene = start(runner, s -> s.light.setShadows(false));
        assertFalse(scene.lighting.isShadowed(scene.light));
        assertEquals(1f, new Light(scene.lighting).at(170, 100), 1e-3f, "a light without shadows");

        scene.light.setShadows(true);
        scene.lighting.setShadowsEnabled(false);
        runner.frames(1);
        assertEquals(1f, new Light(scene.lighting).at(170, 100), 1e-3f, "the shadows of the lighting turned off");
        scene.lighting.setShadowsEnabled(true);
        runner.frames(1);
        assertEquals(0f, new Light(scene.lighting).at(170, 100), 1e-3f);
        runner.toEmptyScene();
    }

    @Test
    void aLightOutOfTheViewLightsThroughAnOpening(SceneRunner runner) {
        // A wall at x from 16 to 31 with an opening at y from 96 to 111, a light left of the view
        ShadowScene scene = start(runner, s -> {
            s.grid.fill(9, 0, 1, 8, EArcadeCell.EMPTY).fill(1, 0, 1, 13, EArcadeCell.SOLID)
                    .set(1, 6, EArcadeCell.EMPTY);
            s.light.setSize(300f, 300f).setPosition(-50f, 104f);
        });
        assertTrue(scene.lighting.occlusion().x() <= -200, "the image covers the light");
        Light light = new Light(scene.lighting);
        assertEquals(1f, light.at(60, 104), 1e-3f, "through the opening");
        assertEquals(0f, light.at(60, 40), 1e-3f, "behind the wall");
        assertEquals(1f, light.at(5, 40), 1e-3f, "before the wall");
        runner.toEmptyScene();
    }

    @Test
    void theCommandLightShowsAndSwitchesTheShadows(SceneRunner runner) {
        ShadowScene scene = start(runner, s -> {});
        CommandResult shown = runner.execute("light");
        assertTrue(shown.isSuccess(), shown.getMessage());
        JSONObject data = shown.getData();
        assertTrue(data.getBoolean("shadows"));
        assertEquals(1, data.getInt("shadowLights"));
        assertEquals(1, data.getInt("occluderGrids"));
        assertEquals(8, data.getInt("occlusionCells"));
        assertEquals(8, data.getInt("occlusionRects"), "a column: the runs are merged along a row only");
        assertTrue(data.getJSONObject("occlusion").getBoolean("drawn"));
        assertTrue(data.getJSONObject("image").has("gpuMs"));

        assertTrue(runner.execute("light shadows off").isSuccess());
        runner.frames(1);
        assertFalse(scene.lighting.isShadowsEnabled());
        assertEquals(1f, new Light(scene.lighting).at(170, 100), 1e-3f, "lit as without shadows");
        assertTrue(runner.execute("light shadows on").isSuccess());

        // The occlusion image over the view: red on the wall, nothing elsewhere
        assertTrue(runner.execute("light show occlusion").isSuccess());
        assertTrue(scene.lighting.isShowOcclusion());
        runner.frames(1);
        CapturedImage image = runner.capture();
        int wall = image.rgb(150, 50);
        assertTrue(((wall >> 16) & 0xFF) > 100 && (wall & 0xFF) < 60, "red on the wall: " + Integer.toHexString(wall));
        assertEquals(0, image.rgb(60, 180) & 0xFFFFFF, "nothing where nothing occludes (black, unlit)");
        assertTrue(runner.execute("light show occlusion off").isSuccess());
        assertFalse(scene.lighting.isShowOcclusion());
        runner.toEmptyScene();
    }

    @Test
    void theGlowInTheAirIsStoppedToo(SceneRunner runner) {
        ShadowScene scene = start(runner, s -> {
            s.light.setIntensity(0f).setAirIntensity(1f);
            s.air = true;
        });
        CapturedImage image = runner.capture();
        assertTrue((image.rgb(120, 100) & 0xFF) > 200, "the glow before the wall");
        assertEquals(0, image.rgb(170, 100) & 0xFFFFFF, "no glow behind it");
        runner.toEmptyScene();
    }
}
