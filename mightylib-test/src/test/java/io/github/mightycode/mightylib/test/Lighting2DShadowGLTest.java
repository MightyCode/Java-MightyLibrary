package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawSortKeys;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.EOccluderLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.EShadowEdge2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.IOcclusionDrawer;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Light2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.OccluderGrids;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Occluder2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;
import java.util.function.Consumer;
import java.util.function.Supplier;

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
@MightySceneTest(config = Lighting2DShadowGLTest.Config.class)
class Lighting2DShadowGLTest {
    // A view as small as what the tests read: the CI computes each path of light on the processor, hundreds of frames
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new SceneRunnerTest.Config().get().setWindowSize(480, 480).setVirtualSize(480, 480);
        }
    }

    static Consumer<ShadowScene> setup = scene -> {};

    public static final class ShadowScene extends Scene {
        Lighting2D lighting;
        final ArrayArcadeGrid grid = new ArrayArcadeGrid(40, 30, 16).fill(9, 0, 1, 8, EArcadeCell.SOLID);
        final PointLight2D light = new PointLight2D(200f, 200f);
        boolean air;
        // Run once after the glow in the air, the surface bound
        Runnable afterAir;
        // Made by the drawers of the tests, freed with the scene
        Material occluderMaterial;
        SquareLight squareLight;
        RectangleRenderer eraser;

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
            if (afterAir != null) {
                Runnable once = afterAir;
                afterAir = null;
                once.run();
            }
            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            super.unload();
            if (occluderMaterial != null)
                occluderMaterial.release();
            if (squareLight != null && squareLight.material != null)
                squareLight.material.release();
            if (eraser != null)
                eraser.unload();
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

    // What is left of the light at this distance of the lit face, 1 for the first texel under it
    static float left(double distance, float depth) {
        float left = (float) Math.max(0, 1 - (distance - 1) / depth);
        return left * left;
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
        assertEquals(1f, light.at(144, 100), 1e-3f, "its face");
        for (int x = 144; x < 160; ++x)
            assertEquals(left(x - 143, 8f), light.at(x, 100), 1e-3f, "faded, never cut, x " + x);
        assertEquals(0f, light.at(155, 100), 1e-3f, "12 pixels into it");
        assertEquals(0f, light.at(170, 100), 1e-3f, "behind it: the wall ended before the fragment");

        // Its own depth wins over the one of the lighting
        scene.light.setShadowDepth(16f);
        runner.frames(1);
        light = new Light(scene.lighting);
        assertEquals(16f, scene.lighting.shadowDepthOf(scene.light));
        for (int x = 144; x < 160; ++x)
            assertEquals(left(x - 143, 16f), light.at(x, 100), 1e-3f, "the whole cell, x " + x);
        assertEquals(0f, light.at(170, 100), 1e-3f);
        runner.toEmptyScene();
    }

    // The search of the faces stops at the size of the image: a depth without end lights walls whole, nothing more
    @Test
    void aDepthWithoutEndLightsTheWholeWall(SceneRunner runner) {
        ShadowScene scene = start(runner, s -> s.lighting.setShadowDepth(1e12f));
        Light light = new Light(scene.lighting);
        assertEquals(1f, light.at(150, 100), 1e-3f);
        assertEquals(1f, light.at(159, 100), 1e-3f, "the end of the wall");
        assertEquals(0f, light.at(170, 100), 1e-3f, "behind it");
        runner.toEmptyScene();
    }

    @Test
    void theDepthIsMeasuredUnderTheFaceLit(SceneRunner runner) {
        ShadowScene scene = start(runner, s -> s.lighting.setShadowDepth(8f));
        Light light = new Light(scene.lighting);
        // A path at 45 degrees comes by the left face of the wall (x 144): 8 pixels deep whatever its length inside
        assertEquals(left(8, 8f), light.at(151, 49), 1e-3f, "8 pixels from the face, 11 along the path");
        assertEquals(0f, light.at(152, 48), 1e-3f, "9 pixels from the face");

        // A floor (y from 128 to 143) under a grazing light: the path enters its top face far before the fragment
        scene.grid.fill(9, 0, 1, 8, EArcadeCell.EMPTY).fill(2, 8, 10, 1, EArcadeCell.SOLID);
        scene.light.setSize(400f, 400f).setPosition(40f, 100f);
        runner.frames(1);
        light = new Light(scene.lighting);
        assertEquals(left(5, 8f), light.at(150, 132), 1e-3f, "5 pixels under the face");
        assertEquals(left(8, 8f), light.at(150, 135), 1e-3f, "8 pixels under the face, 23 along the path");
        assertEquals(0f, light.at(150, 136), 1e-3f, "9 pixels under the face");
        assertEquals(0f, light.at(150, 150), 1e-3f, "under the floor: never crossed");

        // A floor thinner than the depth still has light at its other side
        scene.lighting.setShadowDepth(32f);
        runner.frames(1);
        light = new Light(scene.lighting);
        assertEquals(left(16, 32f), light.at(150, 143), 1e-3f, "its last row");
        assertEquals(0f, light.at(150, 150), 1e-3f);
        runner.toEmptyScene();
    }

    @Test
    void theShadowCastOnAFaceDarkensItsBand(SceneRunner runner) {
        // A pillar (x from 144 to 159, y from 80 to 127) standing on a floor (y from 128 to 143), a grazing light
        ShadowScene scene = start(runner, s -> {
            s.grid.fill(9, 0, 1, 8, EArcadeCell.EMPTY).fill(2, 8, 10, 1, EArcadeCell.SOLID)
                    .fill(9, 5, 1, 3, EArcadeCell.SOLID);
            s.lighting.setShadowDepth(8f);
            s.light.setSize(400f, 400f).setPosition(40f, 100f);
        });
        Light light = new Light(scene.lighting);
        assertEquals(left(5, 8f), light.at(130, 132), 1e-3f, "the band of the floor before the pillar");
        // Under the pillar, the light of the floor before it goes on, by the corner: 7 along and 5 down
        assertEquals(left(Math.hypot(7, 5), 8f), light.at(150, 132), 1e-3f, "under the pillar, near its foot");
        assertEquals(left(Math.hypot(1, 5), 8f), light.at(144, 132), 1e-3f, "no cut at its foot");
        assertEquals(0f, light.at(155, 132), 1e-3f, "farther under the pillar");
        assertEquals(0f, light.at(170, 132), 1e-3f, "behind the pillar: its shadow on the band");
        assertEquals(0f, light.at(170, 120), 1e-3f, "and in the air above");
        assertEquals(left(3, 8f), light.at(146, 100), 1e-3f, "the band of the pillar");
        runner.toEmptyScene();
    }

    // A platform thinner than the depth, lit by its left end and from below: no rectangle, no dark column at its ends
    @Test
    void aThinPlatformHasNoStepInIt(SceneRunner runner) {
        // x from 128 to 175, y from 100 to 111
        ShadowScene scene = start(runner, s -> {
            s.grid.fill(9, 0, 1, 8, EArcadeCell.EMPTY);
            s.lighting.addOccluder(new Occluder2D(48f, 12f).setPosition(152f, 106f));
            s.lighting.setShadowDepth(16f);
            s.light.setSize(600f, 600f).setPosition(98f, 121f);
        });
        for (float x : new float[]{98f, 124f, 152f, 210f}) {
            scene.light.setPosition(x, 121f);
            runner.frames(1);
            Light light = new Light(scene.lighting);
            for (int column = 128; column < 176; ++column) {
                String where = "light at " + x + ", column " + column;
                // Less at its far end, that the light grazes
                assertTrue(light.at(column, 111) > 0.6f, "its lit face, " + where + ": " + light.at(column, 111));
                for (int row = 100; row < 111; ++row) {
                    float step = Math.abs(light.at(column, row) - light.at(column, row + 1));
                    assertTrue(step <= 0.13f, "down, row " + row + ", " + where + ": " + step);
                    if (column < 175) {
                        step = Math.abs(light.at(column, row) - light.at(column + 1, row));
                        assertTrue(step <= 0.13f, "along, row " + row + ", " + where + ": " + step);
                    }
                }
            }
        }
        runner.toEmptyScene();
    }

    @Test
    void aTurnedOccluderHasAnEvenBand(SceneRunner runner) {
        // A slab drawn by a drawer of the game, its top face from (120, 60) down to (280, 140): half a pixel by pixel
        IOcclusionDrawer slab = (lighting, batch, camera) -> {
            ShadowScene scene = (ShadowScene) runner.scene();
            if (scene.occluderMaterial == null) {
                scene.occluderMaterial = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.NONE);
                scene.occluderMaterial.retain();
            }
            int state = batch.state(scene.occluderMaterial, camera, ELightReception2D.NONE);
            if (state >= 0)
                batch.quad(state, 0, 0f, 120f, 60f, 0f, 0f, 280f, 140f, 1f, 0f, 280f, 200f, 1f, 1f, 120f, 120f, 0f, 1f,
                        0xFFFFFFFF);
        };
        ShadowScene scene = start(runner, s -> {
            s.grid.fill(9, 0, 1, 8, EArcadeCell.EMPTY);
            s.lighting.addOcclusionDrawer(slab);
            s.lighting.setShadowDepth(8f);
            s.light.setSize(600f, 600f).setPosition(100f, 20f);
        });
        Light light = new Light(scene.lighting);
        // Every column of the face, whether the path comes by the tread or by the riser of its step
        for (int x = 140; x <= 270; ++x) {
            int top = 60 + (x - 120) / 2;
            assertEquals(1f, light.at(x, top - 3), 1e-3f, "above the face, x " + x);
            // From the middle of the pixel to the slope; the steps of the slab move it by less than a pixel
            double distance = (top + 4.5 - (60 + (x + 0.5 - 120) / 2)) * 2 / Math.sqrt(5) + 0.5;
            assertEquals(left(distance, 8f), light.at(x, top + 4), 0.1f, "under the face, x " + x);
            assertEquals(0f, light.at(x, top + 12), 1e-3f, "12 pixels under it, x " + x);
            assertEquals(0f, light.at(x, top + 70), 1e-3f, "behind the slab, x " + x);
        }
        runner.toEmptyScene();
    }

    @Test
    void theBandOfAFaceRisingAboveTheLightIsEvenToo(SceneRunner runner) {
        // A slab whose top face rises from (120, 140) to (280, 60), lit from the left by a light lower than its far
        // end: the face is found upward, away from the light on that axis
        IOcclusionDrawer slab = (lighting, batch, camera) -> {
            ShadowScene scene = (ShadowScene) runner.scene();
            if (scene.occluderMaterial == null) {
                scene.occluderMaterial = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.NONE);
                scene.occluderMaterial.retain();
            }
            int state = batch.state(scene.occluderMaterial, camera, ELightReception2D.NONE);
            if (state >= 0)
                batch.quad(state, 0, 0f, 120f, 140f, 0f, 0f, 280f, 60f, 1f, 0f, 280f, 120f, 1f, 1f, 120f, 200f, 0f, 1f,
                        0xFFFFFFFF);
        };
        ShadowScene scene = start(runner, s -> {
            s.grid.fill(9, 0, 1, 8, EArcadeCell.EMPTY);
            s.lighting.addOcclusionDrawer(slab);
            s.lighting.setShadowDepth(8f);
            s.light.setSize(700f, 700f).setPosition(20f, 120f);
        });
        Light light = new Light(scene.lighting);
        for (int x = 140; x <= 270; ++x) {
            int top = 140 - (x - 120) / 2;
            assertEquals(1f, light.at(x, top - 3), 1e-3f, "above the face, x " + x);
            // From the middle of the pixel to the slope; the steps of the slab move it by less than a pixel
            double distance = (top + 4.5 - (140 - (x + 0.5 - 120) / 2)) * 2 / Math.sqrt(5) + 0.5;
            assertEquals(left(distance, 8f), light.at(x, top + 4), 0.1f, "under the face, x " + x);
            assertEquals(0f, light.at(x, top + 12), 1e-3f, "12 pixels under it, x " + x);
            // Its bottom face is turned away from the light
            assertEquals(0f, light.at(x, top + 56), 1e-3f, "4 pixels above its bottom face, x " + x);
            assertEquals(0f, light.at(x, top + 70), 1e-3f, "behind the slab, x " + x);
        }
        runner.toEmptyScene();
    }

    // The slab of the demo (90 x 14) turned in front of the light: a face in steps the light grazes has no stripe,
    // whatever the edge of the shadows
    @Test
    void aTurnedSlabHasNoStripe(SceneRunner runner) {
        float[] corners = new float[8];
        ShadowScene scene = start(runner, s -> {
            s.grid.fill(9, 0, 1, 8, EArcadeCell.EMPTY);
            s.lighting.addOcclusionDrawer(quad(runner, corners));
            s.lighting.setShadowDepth(16f);
            s.light.setSize(600f, 600f).setPosition(50f, 100f);
        });
        for (EShadowEdge2D edge : EShadowEdge2D.values()) {
            scene.light.setShadowEdge(edge);
            for (int zoom : new int[]{1, 2, 4})
                assertNoStripe(runner, scene, corners, zoom);
        }
        runner.toEmptyScene();
    }

    // An occluder drawn by its corners, read at each frame
    static IOcclusionDrawer quad(SceneRunner runner, float[] corners) {
        return (lighting, batch, camera) -> {
            ShadowScene scene = (ShadowScene) runner.scene();
            if (scene.occluderMaterial == null) {
                scene.occluderMaterial = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.NONE);
                scene.occluderMaterial.retain();
            }
            int state = batch.state(scene.occluderMaterial, camera, ELightReception2D.NONE);
            if (state >= 0)
                batch.quad(state, 0, 0f, corners[0], corners[1], 0f, 0f, corners[2], corners[3], 1f, 0f, corners[4],
                        corners[5], 1f, 1f, corners[6], corners[7], 0f, 1f, 0xFFFFFFFF);
        };
    }

    // The corners of a slab of 90 units, turned around (180, 100), between two distances of its middle line
    static void turn(float[] corners, double angle, double from, double to) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        for (int i = 0; i < 4; ++i) {
            double x = i == 0 || i == 3 ? -45 : 45;
            double y = i < 2 ? from : to;
            corners[i * 2] = (float) (180 + x * cos - y * sin);
            corners[i * 2 + 1] = (float) (100 + x * sin + y * cos);
        }
    }

    // The slab turned by 0 to 180 degrees, seen at this zoom
    private static void assertNoStripe(SceneRunner runner, ShadowScene scene, float[] corners, int zoom) {
        Camera2D camera = scene.camera2D();
        camera.setZoomLevel(zoom);
        camera.setViewCenter(180f, 100f);
        Vector2f pixel = new Vector2f();
        for (int half = 0; half <= 360; half += half < 30 ? 1 : 9) {
            double angle = Math.toRadians(half * 0.5);
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);
            turn(corners, angle, -7, 7);
            runner.frames(1);
            Light light = new Light(scene.lighting);
            // Along the slab, on lines under its two long faces, away from its ends: as shown (sRGB), no jump
            for (double across = -5; across <= 5; across += 2.5) {
                double before = -1;
                for (int i = -26 * zoom; i <= 38 * zoom; ++i) {
                    double along = i / (double) zoom;
                    camera.worldToScreen((float) (180 + along * cos - across * sin),
                            (float) (100 + along * sin + across * cos), pixel);
                    double shown = shown(light.at((int) Math.floor(pixel.x), (int) Math.floor(pixel.y)));
                    // The message made for a failure only: hundreds of thousands of pixels
                    if (before >= 0 && !(Math.abs(shown - before) < 0.14))
                        fail(scene.light.getShadowEdge() + ", zoom " + zoom
                                + ", at " + half * 0.5 + " degrees, " + across + " across, " + along + " along: "
                                + before + " then " + shown);
                    before = shown;
                }
            }
        }
    }

    @Test
    void theLooksOfTheMatter(SceneRunner runner) {
        // Behind the wall, another one with a gap between them (x from 176 to 191)
        ShadowScene scene = start(runner, s -> s.grid.fill(11, 0, 1, 8, EArcadeCell.SOLID));
        assertEquals(EOccluderLight2D.FADE, scene.lighting.getOccluderLight());
        Light dark = new Light(scene.lighting);

        scene.lighting.setShadowDepth(16f);
        runner.frames(1);
        Light faded = new Light(scene.lighting);
        assertEquals(left(4, 16f), faded.at(147, 100), 1e-3f);

        // Nothing enters, whatever the depth
        scene.lighting.setOccluderLight(EOccluderLight2D.DARK);
        runner.frames(1);
        Light still = new Light(scene.lighting);
        for (int y = 0; y < 200; ++y) {
            for (int x = 0; x < 200; ++x)
                assertEquals(dark.at(x, y), still.at(x, y), "as with the depth 0, " + x + ", " + y);
        }

        // Its own look wins over the one of the lighting
        scene.light.setOccluderLight(EOccluderLight2D.LIT);
        assertEquals(EOccluderLight2D.LIT, scene.lighting.occluderLightOf(scene.light));
        runner.frames(1);
        Light lit = new Light(scene.lighting);
        for (int y = 1; y < 128; ++y) {
            for (int x = 144; x < 160; ++x)
                assertEquals(1f, lit.at(x, y), "the wall, " + x + ", " + y);
            for (int x = 176; x < 192; ++x)
                assertEquals(0f, lit.at(x, y), "the wall behind it, " + x + ", " + y);
        }
        assertEquals(0f, lit.at(168, 100), "between the two");
        assertEquals(1f, lit.at(120, 100), "before the wall");

        // Walls that touch each other are one
        scene.grid.fill(10, 0, 1, 8, EArcadeCell.SOLID);
        runner.frames(1);
        lit = new Light(scene.lighting);
        for (int x = 144; x < 192; ++x)
            assertEquals(1f, lit.at(x, 100), "x " + x);
        assertEquals(0f, lit.at(195, 100), "behind the three");

        scene.light.setOccluderLight(null);
        assertEquals(EOccluderLight2D.DARK, scene.lighting.occluderLightOf(scene.light));
        runner.toEmptyScene();
    }

    // Two slabs with a gap of 4 units between them, turned by 0 to 180 degrees: each pixel of the one the light meets
    // first is full, what is behind it dark, the other slab too. Expected by the geometry: whether the way from the
    // light crosses a slab, away from the pixels where a step of the image decides
    @Test
    void theFirstOccluderIsLitWholeWhateverItsTurn(SceneRunner runner) {
        float[] first = new float[8];
        float[] second = new float[8];
        ShadowScene scene = start(runner, s -> {
            s.grid.fill(9, 0, 1, 8, EArcadeCell.EMPTY);
            s.lighting.addOcclusionDrawer(quad(runner, first)).addOcclusionDrawer(quad(runner, second));
            s.lighting.setOccluderLight(EOccluderLight2D.LIT);
            s.light.setSize(600f, 600f).setPosition(50f, 100f);
        });
        Camera2D camera = scene.camera2D();
        Vector2f world = new Vector2f();
        for (EShadowEdge2D edge : EShadowEdge2D.values()) {
            scene.light.setShadowEdge(edge);
            for (int zoom : new int[]{1, 2, 4}) {
                camera.setZoomLevel(zoom);
                camera.setViewCenter(180f, 100f);
                for (int half = 0; half <= 360; half += half < 30 ? 1 : 9) {
                    double angle = Math.toRadians(half * 0.5);
                    turn(first, angle, -16, -2);
                    turn(second, angle, 2, 16);
                    runner.frames(1);
                    Light light = new Light(scene.lighting);
                    double cos = Math.cos(angle);
                    double sin = Math.sin(angle);
                    double lightAlong = -130 * cos;
                    double lightAcross = 130 * sin;
                    // A smooth edge is spread over one pixel more
                    double unit = (edge == EShadowEdge2D.SMOOTH ? 2.0 : 1.0) / zoom;
                    int lit = 0;
                    for (int y = 0; y < light.height; ++y) {
                        for (int x = 0; x < light.width; ++x) {
                            camera.screenToWorld(x + 0.5f, y + 0.5f, world);
                            double along = (world.x - 180) * cos + (world.y - 100) * sin;
                            double across = -(world.x - 180) * sin + (world.y - 100) * cos;
                            if (Math.abs(along) > 60 || Math.abs(across) > 60 || onEdge(along, across + 9)
                                    || onEdge(along, across - 9))
                                continue;
                            // In a slab: hidden by the other one only
                            boolean inFirst = Math.abs(along) < 45 && Math.abs(across + 9) < 7;
                            boolean inSecond = Math.abs(along) < 45 && Math.abs(across - 9) < 7;
                            boolean hidden = !inFirst && crosses(lightAlong, lightAcross, along, across, -9, -unit)
                                    || !inSecond && crosses(lightAlong, lightAcross, along, across, 9, -unit);
                            boolean seen = (inFirst || !crosses(lightAlong, lightAcross, along, across, -9, unit))
                                    && (inSecond || !crosses(lightAlong, lightAcross, along, across, 9, unit));
                            // The message made for a failure only: millions of pixels
                            if ((hidden || seen) && light.at(x, y) != (hidden ? 0f : 1f))
                                fail(edge + ", zoom " + zoom + ", at " + half * 0.5 + " degrees, " + along + " along, "
                                        + across + " across: " + light.at(x, y) + (hidden ? ", hidden" : ", seen"));
                            if (seen && (inFirst || inSecond))
                                ++lit;
                        }
                    }
                    assertTrue(lit > 500 * zoom * zoom, "the slab is seen: " + lit);
                }
            }
        }
        runner.toEmptyScene();
    }

    // The center of a pixel on the edge of a slab of 90 x 14: the rounding of its corners decides whether it is in it
    private static boolean onEdge(double along, double across) {
        return Math.abs(Math.abs(along) - 45) < 0.01 || Math.abs(Math.abs(across) - 7) < 0.01;
    }

    // Whether a segment, in the axes of the slabs, crosses the one of 90 x 14 whose middle line is there, made larger
    // on each side
    private static boolean crosses(double x0, double y0, double x1, double y1, double middle, double larger) {
        double enter = 0;
        double leave = 1;
        double[] from = {x0, y0 - middle};
        double[] delta = {x1 - x0, y1 - y0};
        double[] half = {45 + larger, 7 + larger};
        for (int i = 0; i < 2; ++i) {
            if (Math.abs(delta[i]) < 1e-9) {
                if (Math.abs(from[i]) >= half[i])
                    return false;
                continue;
            }
            double a = (-half[i] - from[i]) / delta[i];
            double b = (half[i] - from[i]) / delta[i];
            enter = Math.max(enter, Math.min(a, b));
            leave = Math.min(leave, Math.max(a, b));
        }
        return enter < leave;
    }

    // A source with a size: the slab it lights is full for each of its points
    @Test
    void aSourceLightsTheFirstOccluderWholeToo(SceneRunner runner) {
        float[] corners = new float[8];
        ShadowScene scene = start(runner, s -> {
            s.grid.fill(9, 0, 1, 8, EArcadeCell.EMPTY);
            s.lighting.addOcclusionDrawer(quad(runner, corners)).setOccluderLight(EOccluderLight2D.LIT);
            s.light.setSize(600f, 600f).setSource(16f, 16f).setPosition(50f, 100f);
        });
        for (int half = 0; half <= 360; half += half < 30 ? 1 : 9) {
            double angle = Math.toRadians(half * 0.5);
            turn(corners, angle, -7, 7);
            runner.frames(1);
            Light light = new Light(scene.lighting);
            for (int y = 40; y < 160; ++y) {
                for (int x = 120; x < 240; ++x) {
                    double along = (x + 0.5 - 180) * Math.cos(angle) + (y + 0.5 - 100) * Math.sin(angle);
                    double across = -(x + 0.5 - 180) * Math.sin(angle) + (y + 0.5 - 100) * Math.cos(angle);
                    if (Math.abs(along) < 45 && Math.abs(across) < 7 && !onEdge(along, across)
                            && !(Math.abs(light.at(x, y) - 1f) <= 1e-6f))
                        fail("at " + half * 0.5 + " degrees, " + along + " along, " + across + " across: "
                                + light.at(x, y));
                }
            }
        }
        runner.toEmptyScene();
    }

    // The end of a turned slab, away from the light: its corner cut by its long face is not a step of the end, which would
    // turn it to the light (a few bright pixels in the dark, once zoomed)
    @Test
    void theEndOfATurnedSlabHasNoBrightPixel(SceneRunner runner) {
        float[] corners = new float[8];
        ShadowScene scene = start(runner, s -> {
            s.grid.fill(9, 0, 1, 8, EArcadeCell.EMPTY);
            s.lighting.addOcclusionDrawer(quad(runner, corners)).setShadowDepth(10f);
            s.light.setSize(600f, 600f).setSource(26f, 10f).setPosition(214f, 168f);
        });
        Camera2D camera = scene.camera2D();
        Vector2f world = new Vector2f();
        for (int zoom : new int[]{2, 4}) {
            camera.setZoomLevel(zoom);
            camera.setViewCenter(214f, 130f);
            // Turned more, the end looks at the light
            for (int half = 2; half <= 14; ++half) {
                double angle = Math.toRadians(half * 0.5);
                double cos = Math.cos(angle);
                double sin = Math.sin(angle);
                turn(corners, angle, -6, 6);
                runner.frames(1);
                Light light = new Light(scene.lighting);
                int read = 0;
                for (int y = 0; y < light.height; ++y) {
                    for (int x = 0; x < light.width; ++x) {
                        camera.screenToWorld(x + 0.5f, y + 0.5f, world);
                        double along = (world.x - 180) * cos + (world.y - 100) * sin;
                        double across = -(world.x - 180) * sin + (world.y - 100) * cos;
                        // Past the depth under the lit face, near the end
                        if (along < 40 || along > 44.9 || across < -5.9 || across > -4.5)
                            continue;
                        ++read;
                        assertTrue(shown(light.at(x, y)) < 0.1, "zoom " + zoom + ", at " + half * 0.5 + " degrees, "
                                + along + " along, " + across + " across: " + shown(light.at(x, y)));
                    }
                }
                assertTrue(read > 10, "pixels read: " + read);
            }
        }
        runner.toEmptyScene();
    }

    // A slope of pixel art (one pixel up every few pixels) shown at zoom 4: its steps of four texels are those of one
    // face, as at zoom 1
    @Test
    void aStairOfPixelArtHasNoStripeOnceZoomed(SceneRunner runner) {
        int[] run = {2};
        IOcclusionDrawer stair = (lighting, batch, camera) -> {
            ShadowScene scene = (ShadowScene) runner.scene();
            if (scene.occluderMaterial == null) {
                scene.occluderMaterial = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.NONE);
                scene.occluderMaterial.retain();
            }
            int state = batch.state(scene.occluderMaterial, camera, ELightReception2D.NONE);
            for (int x = 130; state >= 0 && x < 230; ++x) {
                int top = 100 + (x - 130) / run[0];
                batch.quad(state, 0, 0f, x, top, 0f, 0f, x + 1, top, 1f, 0f, x + 1, top + 24, 1f, 1f, x, top + 24, 0f,
                        1f, 0xFFFFFFFF);
            }
        };
        ShadowScene scene = start(runner, s -> {
            s.grid.fill(9, 0, 1, 8, EArcadeCell.EMPTY);
            s.lighting.addOcclusionDrawer(stair);
            s.lighting.setShadowDepth(16f);
            s.light.setSize(600f, 600f).setPosition(170f, 20f);
        });
        Camera2D camera = scene.camera2D();
        Vector2f pixel = new Vector2f();
        for (int zoom : new int[]{1, 4}) {
            camera.setZoomLevel(zoom);
            camera.setViewCenter(180f, 145f);
            for (int steps : new int[]{1, 2, 3, 5}) {
                run[0] = steps;
                runner.frames(1);
                Light light = new Light(scene.lighting);
                // The middle of the tread of each step, away from the ends, at these depths under it
                for (int under = 1; under <= 11; under += 5) {
                    double before = -1;
                    for (int x = 130 + 5 * steps; x < 215; x += steps) {
                        camera.worldToScreen(x + steps / 2 + 0.5f, 100 + (x - 130) / steps + under - 0.5f, pixel);
                        double shown = shown(light.at((int) Math.floor(pixel.x), (int) Math.floor(pixel.y)));
                        if (under == 1)
                            assertTrue(shown > 0.6, "its face is lit, zoom " + zoom + ", x " + x + ": " + shown);
                        if (before >= 0)
                            assertTrue(Math.abs(shown - before) < 0.1, "zoom " + zoom + ", a step every " + steps
                                    + " pixels, " + under + " under, x " + x + ": " + before + " then " + shown);
                        before = shown;
                    }
                }
            }
        }
        runner.toEmptyScene();
    }

    // The depth is given in pixels at zoom 1: the band grows with the world
    @Test
    void theBandGrowsWithTheZoom(SceneRunner runner) {
        ShadowScene scene = start(runner, s -> {
            s.lighting.setShadowDepth(8f);
            s.light.setSize(600f, 600f);
        });
        Camera2D camera = scene.camera2D();
        for (int zoom : new int[]{1, 2, 4}) {
            camera.setZoomLevel(zoom);
            camera.setViewCenter(150f, 100f);
            runner.frames(1);
            assertEquals(zoom, scene.lighting.occlusion().pixelsPerUnit(), 1e-6f);
            Light light = new Light(scene.lighting);
            Vector2f face = camera.worldToScreen(144f, 100.5f, new Vector2f());
            int left = Math.round(face.x);
            int row = (int) Math.floor(face.y);
            assertEquals(1f, light.at(left - 1, row), 1e-3f, "before the wall, zoom " + zoom);
            for (int i = 0; i < 16 * zoom; ++i)
                assertEquals(left(i + 1, 8f * zoom), light.at(left + i, row), 1e-3f, "zoom " + zoom + ", texel " + i);
            assertTrue(light.at(left + 8 * zoom - 1, row) > 0f, "lit to 8 pixels at zoom 1");
        }
        runner.toEmptyScene();
    }

    private static double shown(double linear) {
        return linear <= 0.0031308 ? 12.92 * linear : 1.055 * Math.pow(linear, 1 / 2.4) - 0.055;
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
        assertEquals("fade", data.getString("occluderLight"));
        assertEquals("hard", data.getString("shadowEdge"));
        assertTrue(shown.getMessage().contains("shadows on (fade, hard edge, 1 lights"), shown.getMessage());
        assertEquals(1, data.getInt("shadowLights"));
        assertEquals(1, data.getInt("occluderGrids"));
        assertEquals(8, data.getInt("occlusionCells"));
        assertEquals(8, data.getInt("occlusionRects"), "a column: the runs are merged along a row only");
        assertTrue(data.getJSONObject("occlusion").getBoolean("drawn"));
        assertTrue(data.getJSONObject("image").has("gpuMs"));
        assertTrue(data.getJSONObject("image").getDouble("placeMs") <= data.getJSONObject("image").getDouble("cpuMs"));

        assertTrue(runner.execute("light shadows off").isSuccess());
        runner.frames(1);
        assertFalse(scene.lighting.isShadowsEnabled());
        assertEquals(1f, new Light(scene.lighting).at(170, 100), 1e-3f, "lit as without shadows");
        assertTrue(runner.execute("light shadows on").isSuccess());
        assertEquals("smooth", runner.execute("light edge smooth").getData().getString("shadowEdge"));
        assertEquals(EShadowEdge2D.SMOOTH, scene.lighting.shadowEdgeOf(scene.light));
        assertEquals("hard", runner.execute("light edge hard").getData().getString("shadowEdge"));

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

    @Test
    void theGlowWaitingToBeSentKeepsItsShadowsWhenTheImageGrows(SceneRunner runner) {
        ShadowScene scene = start(runner, s -> {
            s.air = true;
            s.light.setAirIntensity(1f);
        });
        int width = scene.lighting.occlusion().texture().getWidth();
        // The glow is asked, then the image is drawn again larger, on another texture, before it is sent
        scene.afterAir = () -> {
            scene.lighting.add(new PointLight2D(3000f, 3000f).setShadows(true).setPosition(100f, 100f));
            scene.lighting.render();
        };
        for (String frame : new String[]{"the frame it grows", "the next frame"}) {
            CapturedImage image = runner.capture();
            assertTrue(scene.lighting.occlusion().texture().getWidth() > width, "a larger image");
            assertEquals(0xFF, image.rgb(120, 100) & 0xFF, "before the wall, " + frame);
            assertEquals(0, image.rgb(170, 100) & 0xFF, "behind the wall, " + frame);
        }
        runner.toEmptyScene();
    }

    @Test
    void aFreeOcclusionDrawingStopsTheLightUntilRemoved(SceneRunner runner) {
        // The wall of the grid replaced by the same column drawn by a drawer of the game, its own white material
        IOcclusionDrawer wall = (lighting, batch, camera) -> {
            ShadowScene scene = (ShadowScene) runner.scene();
            if (scene.occluderMaterial == null) {
                scene.occluderMaterial = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.NONE);
                scene.occluderMaterial.retain();
            }
            int state = batch.state(scene.occluderMaterial, camera, ELightReception2D.NONE);
            if (state >= 0)
                batch.quad(state, 0, 0f, 144f, 0f, 0f, 0f, 160f, 0f, 1f, 0f, 160f, 128f, 1f, 1f, 144f, 128f, 0f, 1f,
                        0xFFFFFFFF);
        };
        ShadowScene scene = start(runner, s -> {
            s.grid.fill(9, 0, 1, 8, EArcadeCell.EMPTY);
            s.lighting.addOcclusionDrawer(wall);
        });
        Light light = new Light(scene.lighting);
        assertEquals(1f, light.at(120, 100), 1e-3f, "before the wall drawn");
        assertEquals(0f, light.at(170, 100), 1e-3f, "behind it");

        assertTrue(scene.lighting.removeOcclusionDrawer(wall));
        runner.frames(1);
        assertEquals(1f, new Light(scene.lighting).at(170, 100), 1e-3f, "the drawer removed: nothing occludes");
        runner.toEmptyScene();
    }

    @Test
    void aLightOfAGameWithItsOwnMaterialIsShadowed(SceneRunner runner) {
        SquareLight square = new SquareLight(200f);
        ShadowScene scene = start(runner, s -> {
            s.lighting.remove(s.light);
            square.setShadows(true).setPosition(100f, 100f);
            s.lighting.add(square);
            s.squareLight = square;
        });
        Light light = new Light(scene.lighting);
        assertEquals(1f, light.at(120, 100), 1e-3f, "before the wall");
        assertEquals(0f, light.at(170, 100), 1e-3f, "behind the wall");
        assertEquals(1f, light.at(170, 190), 1e-3f, "below the wall");

        square.setShadows(false);
        runner.frames(1);
        assertEquals(1f, new Light(scene.lighting).at(170, 100), 1e-3f, "without shadows");
        runner.toEmptyScene();
    }

    @Test
    void aFreeOcclusionDrawingComesAfterTheGridsInASortedView(SceneRunner runner) {
        ShadowScene scene = start(runner, s -> {
            s.setDrawSortKey(DrawSortKeys.layerThenDepth());
            s.eraser = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
            s.eraser.setColorMode(new Color4f(0f, 0f, 0f, 1f));
            s.eraser.setBlendMode(EBlendMode.NONE);
            s.eraser.setSizePix(200f, 200f);
            s.eraser.setLayer(-1);
            s.lighting.addOcclusionDrawer((lighting, batch, camera) -> {
                s.eraser.setReferenceCamera(camera);
                s.eraser.display();
            });
        });
        assertEquals(1f, new Light(scene.lighting).at(170, 100), 1e-3f, "the wall erased by the drawing after it");
        runner.toEmptyScene();
    }

    // A light written as a game writes one: a square without falloff, its own material of the shader of the engine,
    // the occlusion image given by bindOcclusion and its shadow by shadowOf
    static final class SquareLight extends Light2D {
        private static final float[] CORNERS = {-1f, -1f, 1f, -1f, 1f, 1f, -1f, 1f};
        private final float half;
        private final Vector3f color = new Vector3f();
        private final Vector4f shadow = new Vector4f();
        private final Vector2f corner = new Vector2f();
        Material material;

        SquareLight(float size) {
            half = size * 0.5f;
        }

        @Override
        protected boolean bounds(float x, float y, Vector4f out) {
            out.set(x - half, y - half, x + half, y + half);
            return true;
        }

        @Override
        protected void draw(Lighting2D lighting, DrawBatch2D batch, Camera2D camera, float x, float y,
                            float intensity) {
            if (material == null) {
                material = new Material(EngineResources.LIGHT_2D).setMainTexture(EngineResources.WHITE_TEXTURE)
                        .setBlendMode(EBlendMode.ADDITIVE);
                material.retain();
            }
            int state = batch.state(lighting.bindOcclusion(material), camera, ELightReception2D.NONE);
            if (state < 0)
                return;
            linearColor(color).mul(intensity);
            boolean shadowed = lighting.shadowOf(this, x, y, shadow);
            batch.beginDraw(state);
            for (int i = 0; i < 4; ++i) {
                float cornerX = x + CORNERS[i * 2] * half;
                float cornerY = y + CORNERS[i * 2 + 1] * half;
                batch.put(cornerX, cornerY);
                batch.put(CORNERS[i * 2], CORNERS[i * 2 + 1]);
                batch.put(CORNERS[i * 2] < 0f ? 0f : 1f, CORNERS[i * 2 + 1] < 0f ? 0f : 1f);
                batch.put(0f, 1f, 0f, 1f);
                batch.put(color.x, color.y, color.z, 0f);
                if (shadowed)
                    lighting.occlusion().toOcclusion(cornerX, cornerY, corner);
                else
                    corner.set(0f, 0f);
                batch.put(corner.x, corner.y);
                batch.put(shadow.x, shadow.y, shadow.z, shadow.w);
                // Given by a point: no size
                batch.put(0f, 0f, 0f, 0f);
                batch.put(0f, 0f, 0f);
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
}
