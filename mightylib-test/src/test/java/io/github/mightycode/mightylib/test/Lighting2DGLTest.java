package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.Light2DComponent;
import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.FrameBuffer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawSortKeys;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchStateTable;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Light2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.internal.LightModes;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Occluder2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.surface.BasicBindableObject;
import io.github.mightycode.mightylib.graphics.surface.TextureParameters;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The 2D lighting read back in the final image (the window has the virtual size: a pixel of the capture is a virtual
 * pixel): four bands drawn in the color COLOR, each with its reception, under the ambient and the lights of the test.
 * Band 0 (left): INHERIT on the world camera; 1: FULL; 2: AMBIENT; 3: NONE; 4 (right): INHERIT on the screen
 * camera. The lowest quarter of the view shows the cleared background.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class Lighting2DGLTest {
    static final Color4f COLOR = new Color4f(0.4f, 0.6f, 0.8f, 1f);
    static final Color4f BACKGROUND = new Color4f(0.6f, 0.5f, 0.4f, 1f);
    static final int BANDS = 5;

    // What the test sets up after the lighting is enabled
    static Consumer<LitScene> setup = scene -> {};
    static ERenderColorSpace colorSpace = ERenderColorSpace.INHERIT;

    public static final class LitScene extends Scene {
        Lighting2D lighting;
        final RectangleRenderer[] bands = new RectangleRenderer[BANDS];
        int width;
        int height;
        int imageDrawings;
        boolean twice;
        boolean renderFirst;
        // Run with the surface bound, before the bands
        Consumer<LitScene> onSurface = scene -> {};
        // Run after the glow in the air: the HUD of a game
        Consumer<LitScene> hud = scene -> {};
        // Made by the drawers of the tests, freed with the scene
        RectangleRenderer eraser;
        boolean air;
        Color4f clearColor = BACKGROUND;

        @Override
        public void launch(String[] args) {
            setColorSpace(colorSpace);
            Vector2i size = context().getWindow().getInfo().getVirtualSizeRef();
            width = size.x;
            height = size.y;
            lighting = enableLighting2D();
            lighting.addImageDrawer((l, batch, camera) -> ++imageDrawings);
            for (int i = 0; i < BANDS; ++i) {
                RectangleRenderer band = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
                band.setColorMode(new Color4f(COLOR.x, COLOR.y, COLOR.z, 1f));
                if (i == 4)
                    band.setReferenceCamera(screenCamera2D());
                band.setLightReception(i == 1 ? ELightReception2D.FULL : i == 2 ? ELightReception2D.AMBIENT
                        : i == 3 ? ELightReception2D.NONE : ELightReception2D.INHERIT);
                // Bands side by side, the lowest quarter of the view left for the background
                band.setSizePix(width / (float) BANDS - 4f, height * 0.75f);
                band.setPosition(new Vector2f(i * width / (float) BANDS, 0f));
                bands[i] = band;
            }
            setup.accept(this);
        }

        @Override
        public void display() {
            setClearColor(clearColor);
            if (renderFirst)
                lighting.render();
            setVirtualScene();
            clear();
            if (twice)
                setVirtualScene();
            onSurface.accept(this);
            for (RectangleRenderer band : bands)
                band.display();
            if (air)
                lighting.drawAir();
            hud.accept(this);
            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            super.unload();
            for (RectangleRenderer band : bands)
                band.unload();
            if (eraser != null)
                eraser.unload();
        }
    }

    private static float ToLinear(float value) {
        return value <= 0.04045f ? value / 12.92f : (float) Math.pow((value + 0.055f) / 1.055f, 2.4f);
    }

    private static float ToSRGB(float value) {
        value = Math.max(value, 0f);
        return value <= 0.0031308f ? value * 12.92f : 1.055f * (float) Math.pow(value, 1.0 / 2.4) - 0.055f;
    }

    // The color lit by a light (linear) on each channel, read back in 8 bits
    private static int[] lit(Color4f color, float lightR, float lightG, float lightB) {
        return new int[]{
                Math.round(Math.min(1f, ToSRGB(ToLinear(color.x) * lightR)) * 255f),
                Math.round(Math.min(1f, ToSRGB(ToLinear(color.y) * lightG)) * 255f),
                Math.round(Math.min(1f, ToSRGB(ToLinear(color.z) * lightB)) * 255f)};
    }

    private static int[] lit(Color4f color, float light) {
        return lit(color, light, light, light);
    }

    private static void assertRgb(int[] expected, int actual, String where) {
        int[] got = {(actual >> 16) & 0xFF, (actual >> 8) & 0xFF, actual & 0xFF};
        for (int i = 0; i < 3; ++i) {
            if (Math.abs(expected[i] - got[i]) > 2)
                fail(where + ": " + got[0] + "," + got[1] + "," + got[2] + " instead of " + expected[0] + ","
                        + expected[1] + "," + expected[2]);
        }
    }

    // The middle of a band, and of the background below the bands
    private static int band(CapturedImage image, LitScene scene, int index) {
        return image.rgb(index * scene.width / BANDS + scene.width / (2 * BANDS), scene.height / 3);
    }

    private static int background(CapturedImage image, LitScene scene) {
        return image.rgb(scene.width / 2, scene.height - 4);
    }

    private static LitScene start(SceneRunner runner, Consumer<LitScene> setUp) {
        setup = setUp;
        try {
            runner.start(LitScene::new).untilLoaded();
            runner.frames(2);
            return (LitScene) runner.scene();
        } finally {
            setup = scene -> {};
        }
    }

    // A light over the whole view, without falloff: the same light on every pixel
    private static PointLight2D wholeView(LitScene scene, float intensity) {
        PointLight2D light = new PointLight2D(scene.width * 2f, scene.height * 2f);
        light.setFalloff(0f).setIntensity(intensity).setPosition(scene.width * 0.5f, scene.height * 0.5f);
        return light;
    }

    @Test
    void theAmbientAloneDarkensTheLitDrawsOnly(SceneRunner runner) {
        LitScene scene = start(runner, s -> s.lighting.setAmbient(new Color4f(0.5f, 0.5f, 0.5f, 1f)));
        CapturedImage image = runner.capture();
        float ambient = ToLinear(0.5f);
        assertRgb(lit(COLOR, ambient), band(image, scene, 0), "world camera");
        assertRgb(lit(COLOR, ambient), band(image, scene, 1), "FULL");
        assertRgb(lit(COLOR, ambient), band(image, scene, 2), "AMBIENT");
        assertRgb(lit(COLOR, 1f), band(image, scene, 3), "NONE: emissive");
        assertRgb(lit(COLOR, 1f), band(image, scene, 4), "screen camera: never darkened");
        assertRgb(lit(BACKGROUND, ambient), background(image, scene), "background lit like the world");
        runner.toEmptyScene();
    }

    @Test
    void aWhiteLightOfIntensityOneGivesTheColorBack(SceneRunner runner) {
        LitScene scene = start(runner, s -> {
            s.lighting.setAmbient(new Color4f(0f, 0f, 0f, 1f));
            s.lighting.add(wholeView(s, 1f));
        });
        CapturedImage image = runner.capture();
        assertEquals(1, scene.lighting.lastDrawnLights());
        assertRgb(lit(COLOR, 1f), band(image, scene, 0), "lit by the light");
        // AMBIENT ignores the lights: black ambient
        assertRgb(new int[]{0, 0, 0}, band(image, scene, 2), "AMBIENT under a light");
        runner.toEmptyScene();
    }

    @Test
    void twoLightsAddUpWithoutGoingOver255(SceneRunner runner) {
        LitScene scene = start(runner, s -> {
            s.lighting.setAmbient(new Color4f(0f, 0f, 0f, 1f));
            s.lighting.add(wholeView(s, 1f));
            s.lighting.add(wholeView(s, 1f));
        });
        CapturedImage image = runner.capture();
        int rgb = band(image, scene, 0);
        assertRgb(lit(COLOR, 2f), rgb, "two lights");
        assertTrue(((rgb >> 16) & 0xFF) > Math.round(COLOR.x * 255f), "brighter than the color");
        runner.toEmptyScene();
    }

    @Test
    void aLightOutOfTheViewIsNotDrawn(SceneRunner runner) {
        LitScene scene = start(runner, s -> {
            s.lighting.setAmbient(new Color4f(0f, 0f, 0f, 1f));
            s.lighting.add(new PointLight2D(4f, 4f).setPosition(-100f, -100f));
        });
        assertEquals(0, scene.lighting.lastDrawnLights());
        assertEquals(1, scene.lighting.lights().size());
        runner.toEmptyScene();
    }

    @Test
    void theSamePictureInGammaAndInLinear(SceneRunner runner) {
        Consumer<LitScene> setUp = s -> {
            s.lighting.setAmbient(new Color4f(0.3f, 0.3f, 0.3f, 1f));
            s.lighting.add(wholeView(s, 0.8f));
        };
        int[] pixels = new int[BANDS + 1];
        for (ERenderColorSpace space : new ERenderColorSpace[]{ERenderColorSpace.GAMMA, ERenderColorSpace.LINEAR}) {
            colorSpace = space;
            try {
                LitScene scene = start(runner, setUp);
                CapturedImage image = runner.capture();
                for (int i = 0; i < BANDS; ++i) {
                    int rgb = band(image, scene, i);
                    if (space == ERenderColorSpace.GAMMA)
                        pixels[i] = rgb;
                    else
                        assertRgb(new int[]{(pixels[i] >> 16) & 0xFF, (pixels[i] >> 8) & 0xFF, pixels[i] & 0xFF},
                                rgb, "band " + i + " in linear");
                }
                runner.toEmptyScene();
            } finally {
                colorSpace = ERenderColorSpace.INHERIT;
            }
        }
    }

    @Test
    void theBackgroundIsClearedAsItIsWhenAsked(SceneRunner runner) {
        LitScene scene = start(runner, s -> {
            s.lighting.setAmbient(new Color4f(0.2f, 0.2f, 0.2f, 1f));
            s.lighting.setClearLit(false);
        });
        CapturedImage image = runner.capture();
        assertRgb(lit(BACKGROUND, 1f), background(image, scene), "background raw");
        assertRgb(lit(COLOR, ToLinear(0.2f)), band(image, scene, 0), "the world still lit");
        runner.toEmptyScene();
    }

    @Test
    void theLitBackgroundStaysUnderEveryLayerOfASortedView(SceneRunner runner) {
        LitScene scene = start(runner, s -> {
            s.setDrawSortKey(DrawSortKeys.layerThenState());
            for (RectangleRenderer band : s.bands)
                band.setLayer(-1);
        });
        CapturedImage image = runner.capture();
        for (int i = 0; i < BANDS; ++i)
            assertRgb(lit(COLOR, 1f), band(image, scene, i), "band " + i + " of a layer below 0");
        assertRgb(lit(BACKGROUND, 1f), background(image, scene), "background");
        runner.toEmptyScene();
    }

    @Test
    void theGlowInTheAirIsOverTheWorldAndUnderTheHudOfASortedView(SceneRunner runner) {
        LitScene scene = start(runner, s -> {
            s.lighting.add(wholeView(s, 1f).setAirIntensity(0.2f));
            for (RectangleRenderer band : s.bands)
                band.setLayer(1);
        });
        int without = band(runner.capture(), scene, 0);
        scene.air = true;
        int glowing = band(runner.capture(), scene, 0);
        assertTrue((glowing & 0xFF) > (without & 0xFF) || ((glowing >> 16) & 0xFF) > ((without >> 16) & 0xFF) + 10,
                "brightened by the glow: " + Integer.toHexString(glowing));

        scene.setDrawSortKey(DrawSortKeys.layerThenDepth());
        assertEquals(glowing, band(runner.capture(), scene, 0), "the glow over a layer above 0");
        // Drawn again after the glow, of a layer below it: the HUD stays over it
        scene.hud = s -> s.bands[3].setLayer(-1).display();
        assertRgb(lit(COLOR, 1f), band(runner.capture(), scene, 3), "the HUD over the glow");
        runner.toEmptyScene();
    }

    @Test
    void theDebugViewsAreOverEveryLayerOfASortedView(SceneRunner runner) {
        LitScene scene = start(runner, s -> {
            float bandWidth = s.width / (float) BANDS;
            s.lighting.add(wholeView(s, 1f).setShadows(true));
            s.lighting.addOccluder(new Occluder2D(bandWidth, s.height).setPosition(bandWidth * 0.5f, s.height * 0.5f));
            s.lighting.setShowOcclusion(true);
            CutoutSet2D set = new CutoutSet2D(s.camera2D().getPixelsPerUnit());
            set.add(new CutoutZone2D(CutoutShapes.rectangle(100, 100))
                    .setPosition((int) (bandWidth * 3.5f), s.height / 3));
            s.enableCutout2D().setSet(set).setShowImage(true);
            for (RectangleRenderer band : s.bands)
                band.setLayer(1);
        });
        CapturedImage asked = runner.capture();
        int occluded = band(asked, scene, 0);
        int cut = band(asked, scene, 3);
        assertTrue(((occluded >> 16) & 0xFF) > 60 && ((occluded >> 16) & 0xFF) > (occluded & 0xFF),
                "red over the occluder: " + Integer.toHexString(occluded));
        assertTrue((cut & 0xFF) > Math.round(COLOR.z * 255f) + 5, "cyan over the zone: " + Integer.toHexString(cut));

        scene.setDrawSortKey(DrawSortKeys.layerThenDepth());
        CapturedImage sorted = runner.capture();
        assertEquals(occluded, band(sorted, scene, 0), "the occlusion image over a layer above 0");
        assertEquals(cut, band(sorted, scene, 3), "the cutout image over a layer above 0");
        runner.toEmptyScene();
    }

    @Test
    void aFreeDrawingComesAfterTheLightsInASortedView(SceneRunner runner) {
        LitScene scene = start(runner, s -> {
            s.setDrawSortKey(DrawSortKeys.layerThenDepth());
            s.lighting.setAmbient(new Color4f(0f, 0f, 0f, 1f));
            s.lighting.add(wholeView(s, 1f));
            s.eraser = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
            s.eraser.setColorMode(new Color4f(0f, 0f, 0f, 1f));
            s.eraser.setBlendMode(EBlendMode.NONE);
            s.eraser.setSizePix(s.width / (float) BANDS, s.height);
            s.eraser.setLayer(-1);
            s.lighting.addImageDrawer((l, batch, camera) -> {
                s.eraser.setReferenceCamera(camera);
                s.eraser.display();
            });
        });
        CapturedImage image = runner.capture();
        assertRgb(new int[]{0, 0, 0}, band(image, scene, 0), "the light erased by the drawing after it");
        assertRgb(lit(COLOR, 1f), band(image, scene, 1), "beside the drawing");
        runner.toEmptyScene();
    }

    @Test
    void theImageIsDrawnOncePerFrame(SceneRunner runner) {
        LitScene scene = start(runner, s -> s.twice = true);
        int before = scene.imageDrawings;
        runner.frames(3);
        assertEquals(before + 3, scene.imageDrawings, "a second setVirtualScene in the frame draws nothing");

        // On demand: drawn again at once (as from the display of the scene)
        try (Views.Scope ignored = Views.enter(scene)) {
            GLContext.setViewport(1, 2, 30, 40);
            scene.lighting.render();
            GLContext context = GLContext.current();
            assertArrayEquals(new int[]{1, 2, 30, 40}, new int[]{context.viewportX(), context.viewportY(),
                    context.viewportWidth(), context.viewportHeight()}, "the viewport bound before given back");
        }
        assertEquals(before + 4, scene.imageDrawings);

        // Drawn by the scene before its surface: not again in the frame
        scene.twice = false;
        scene.renderFirst = true;
        runner.frames(3);
        assertEquals(before + 7, scene.imageDrawings, "render() at the start of the frame draws it for the frame");
        runner.toEmptyScene();
    }

    @Test
    void theGlowInTheAirBrightensTheBackgroundAfterDrawAirOnly(SceneRunner runner) {
        LitScene scene = start(runner, s -> {
            s.clearColor = new Color4f(0f, 0f, 0f, 1f);
            s.lighting.add(wholeView(s, 1f).setAirIntensity(0.5f));
        });
        assertEquals(0, background(runner.capture(), scene) & 0xFFFFFF, "black lit stays black");

        scene.air = true;
        runner.frames(1);
        int rgb = background(runner.capture(), scene);
        assertTrue(((rgb >> 16) & 0xFF) > 50, "brightened by the glow: " + Integer.toHexString(rgb));
        assertEquals(1, scene.lighting.lastAirLights());
        runner.toEmptyScene();
    }

    @Test
    void aDrawWithoutRendererReceivesTheLightAsAsked(SceneRunner runner) {
        LitScene scene = start(runner, s -> {});
        Material material = new Material(EngineResources.COLOR_SHAPE_2D);
        material.retain();
        int[] modes = new int[3];
        scene.onSurface = s -> {
            DrawBatch2D batch = s.batch2D();
            modes[0] = BatchStateTable.lightOf(batch.state(material, s.camera2D()));
            modes[1] = BatchStateTable.lightOf(batch.state(material, s.camera2D(), ELightReception2D.NONE));
            modes[2] = BatchStateTable.lightOf(batch.state(material, s.screenCamera2D()));
        };
        runner.frames(2);
        assertArrayEquals(new int[]{LightModes.FULL, LightModes.NONE, LightModes.NONE}, modes,
                "inherited: lit by the camera of the lighting; NONE asked; another camera");
        runner.toEmptyScene();
        material.release();
    }

    // The draws into another framebuffer bound over the surface, or with the lighting off, are never lit
    @Test
    void aDrawOutOfTheSurfaceOrWithTheLightingOffIsNotLit(SceneRunner runner) {
        LitScene scene = start(runner, s -> {});
        Material material = new Material(EngineResources.COLOR_SHAPE_2D);
        material.retain();
        FrameBuffer other = new FrameBuffer(new BasicBindableObject()
                .setQualityTexture(TextureParameters.PIXEL_ART_PARAMETERS), 4, 4);
        int[] modes = new int[3];
        scene.onSurface = s -> {
            DrawBatch2D batch = s.batch2D();
            modes[0] = BatchStateTable.lightOf(batch.state(material, s.camera2D()));
            other.bindFrameBuffer();
            modes[1] = BatchStateTable.lightOf(batch.state(material, s.camera2D(), ELightReception2D.FULL));
            other.unbindFrameBuffer();
            s.lighting.setEnabled(false);
            modes[2] = BatchStateTable.lightOf(batch.state(material, s.camera2D(), ELightReception2D.FULL));
            s.lighting.setEnabled(true);
        };
        runner.frames(2);
        assertArrayEquals(new int[]{LightModes.FULL, LightModes.NONE, LightModes.NONE}, modes,
                "on the surface; in another framebuffer; lighting off");
        runner.toEmptyScene();
        other.unload();
        material.release();
    }

    @Test
    void aLightOfTheAirOnlyFollowsItsAnchor(SceneRunner runner) {
        float[] x = {10f};
        LitScene scene = start(runner, s -> {
            s.air = true;
            PointLight2D light = new PointLight2D(8f, 8f);
            light.setIntensity(0f).setAirIntensity(1f).setAnchor((l, out) -> out.set(x[0], 20f));
            s.lighting.add(light);
        });
        Light2D light = scene.lighting.lights().get(0);
        assertEquals(10f, light.getDrawnPosition().x(), 1e-6f);
        x[0] = 30f;
        runner.frames(1);
        assertEquals(30f, light.getDrawnPosition().x(), 1e-6f, "placed again at each drawing of the image");
        assertEquals(0, scene.lighting.lastDrawnLights(), "no light given to the image");
        assertEquals(1, scene.lighting.lastAirLights());
        runner.toEmptyScene();
    }

    @Test
    void theDitherMovesTheDarkGradientByOneStepAtMost(SceneRunner runner) {
        LitScene scene = start(runner, s -> {
            s.lighting.setAmbient(new Color4f(0f, 0f, 0f, 1f));
            PointLight2D light = new PointLight2D(s.width * 1.5f, s.width * 1.5f);
            s.lighting.add(light.setIntensity(0.2f).setPosition(0f, s.height / 3f));
        });
        CapturedImage plain = runner.capture();
        scene.lighting.setDither(true);
        runner.frames(1);
        CapturedImage dithered = runner.capture();

        int differing = 0;
        int y = scene.height / 3;
        for (int x = 0; x < scene.width / BANDS - 4; ++x) {
            int a = plain.rgb(x, y);
            int b = dithered.rgb(x, y);
            for (int shift = 0; shift <= 16; shift += 8)
                assertTrue(Math.abs(((a >> shift) & 0xFF) - ((b >> shift) & 0xFF)) <= 1, "pixel " + x);
            if (a != b)
                ++differing;
        }
        assertTrue(differing > 0, "the dither changes some pixels");
        runner.toEmptyScene();
    }

    @Test
    void theLightOfAnEntityIsInTheLightingWhileTheEntityIsInTheWorld(SceneRunner runner) {
        LitScene scene = start(runner, s -> {});
        try (Views.Scope ignored = Views.enter(scene)) {
            EntityWorld world = new EntityWorld();
            Entity early = new Entity("early");
            Light2DComponent waiting = early.add(new Light2DComponent(new PointLight2D()));
            world.add(early);
            assertNull(waiting.light().getLighting(), "no lighting yet: it waits");

            world.setLighting2D(scene.lighting);
            assertSame(scene.lighting, waiting.light().getLighting(), "moved to the lighting given");
            Entity late = new Entity("late");
            Light2DComponent carried = late.add(new Light2DComponent(new PointLight2D()));
            world.add(late);
            assertTrue(scene.lighting.lights().contains(carried.light()), "added with its entity");

            world.remove(late);
            assertFalse(scene.lighting.lights().contains(carried.light()), "removed with its entity");
            world.setLighting2D(null);
            assertNull(waiting.light().getLighting());
            assertTrue(scene.lighting.lights().isEmpty());
            world.clear();
        }
        runner.toEmptyScene();
    }

    @Test
    void theCommandLightReadsAndChangesTheLighting(SceneRunner runner) {
        LitScene scene = start(runner, s -> s.lighting.add(wholeView(s, 1f)));
        CommandResult shown = runner.execute("light");
        assertTrue(shown.isSuccess(), shown.getMessage());
        assertTrue(shown.getMessage().startsWith("Lighting on, image " + scene.width + " x " + scene.height),
                shown.getMessage());
        assertEquals(1, shown.getData().getInt("lights"));
        assertEquals(1, shown.getData().getInt("drawnLights"));

        assertTrue(runner.execute("light ambient 0.25 0.5 1").isSuccess());
        assertEquals(0.5f, scene.lighting.getAmbient().y, 1e-6f);
        assertTrue(runner.execute("light dither on").isSuccess());
        assertTrue(scene.lighting.isDither());
        CommandResult off = runner.execute("light off");
        assertFalse(off.getData().getBoolean("enabled"));
        assertFalse(scene.lighting.isEnabled());
        runner.frames(1);
        assertRgb(lit(COLOR, 1f), band(runner.capture(), scene, 1), "off: FULL unlit");
        assertTrue(runner.execute("light on").isSuccess());
        assertTrue(scene.lighting.isEnabled());

        // The stats count the drawings of the image
        JSONObject lights2D = runner.execute("stats").getData().getJSONObject("lights2D");
        assertTrue(lights2D.has("imageCpuMs"));
        assertTrue(lights2D.getDouble("placeCpuMs") <= lights2D.getDouble("imageCpuMs"), "a part of the image");
        runner.toEmptyScene();
    }

    @Test
    void theLightingIsGoneWithTheScene(SceneRunner runner) {
        Map<String, Integer> before = runner.leakSnapshot();
        LitScene scene = start(runner, s -> s.lighting.add(wholeView(s, 1f)));
        PointLight2D light = (PointLight2D) scene.lighting.lights().get(0);
        runner.toEmptyScene();
        assertNull(light.getLighting(), "its lights left it");
        assertThrows(IllegalStateException.class, () -> scene.lighting.add(new PointLight2D()), "released");
        assertThrows(IllegalStateException.class, () -> scene.lighting.addImageDrawer((l, batch, camera) -> {}));
        runner.assertNoLeak(before);
    }
}
