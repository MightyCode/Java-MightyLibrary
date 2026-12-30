package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.entities.AmbientLightZone2DComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawSortKeys;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.AmbientLightZone2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Occluder2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL11.GL_FLOAT;
import static org.lwjgl.opengl.GL11.GL_RGB;
import static org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11.glGetTexImage;

/*
 * The zones of ambient light read back: in the light image (linear, in floats), and in the picture of a white ground
 * drawn over the whole view, whose pixels are then the light they receive, in sRGB. A camera at 16 pixels per unit at
 * the origin, a view of 320 x 180 pixels (20 x 11.25 units).
 */
@MightySceneTest(config = Lighting2DAmbientZoneGLTest.Config.class)
class Lighting2DAmbientZoneGLTest {
    static final int WIDTH = 320;
    static final int HEIGHT = 180;
    static final float PIXELS_PER_UNIT = 16f;

    static Consumer<ZoneScene> setup = scene -> {};
    static ERenderColorSpace colorSpace = ERenderColorSpace.INHERIT;

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new SceneRunnerTest.Config().get().setWindowSize(WIDTH, HEIGHT).setVirtualSize(WIDTH, HEIGHT);
        }
    }

    public static final class ZoneScene extends Scene {
        Lighting2D lighting;
        // White, over the whole world the tests see
        RectangleRenderer ground;
        // The ground through the camera of the screen, instead of the one of the world
        RectangleRenderer hud;
        boolean onScreen;
        // A quad drawn over the ground in black, unlit (four corners in world units), null for none
        float[] mark;
        Material black;
        // The rectangle of the engine, drawn over the ground in black, unlit, when true
        RectangleRenderer box;
        boolean boxShown;
        // Between the ground and the end of the frame
        Runnable afterGround = () -> {};

        @Override
        public void launch(String[] args) {
            setColorSpace(colorSpace);
            camera2D().setPixelsPerUnit(PIXELS_PER_UNIT);
            lighting = enableLighting2D();
            ground = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
            ground.setColorMode(new Color4f(1f, 1f, 1f, 1f));
            ground.setSizePix(200f * PIXELS_PER_UNIT, 200f * PIXELS_PER_UNIT);
            ground.setPosition(new Vector2f(-100f, -100f));
            hud = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
            hud.setColorMode(new Color4f(1f, 1f, 1f, 1f));
            hud.setReferenceCamera(screenCamera2D());
            hud.setSizePix(WIDTH, HEIGHT);
            hud.setPosition(new Vector2f(0f, 0f));
            black = new Material(EngineResources.COLOR_SHAPE_2D).setBlendMode(EBlendMode.NONE);
            black.retain();
            box = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
            box.setColorMode(new Color4f(0f, 0f, 0f, 1f));
            box.setLightReception(ELightReception2D.NONE);
            setup.accept(this);
        }

        AmbientLightZone2D zone(float left, float top, float width, float height) {
            AmbientLightZone2D zone = new AmbientLightZone2D(width, height)
                    .setPosition(left + width / 2, top + height / 2);
            lighting.addAmbientZone(zone);
            return zone;
        }

        @Override
        public void display() {
            setVirtualScene();
            clear();
            (onScreen ? hud : ground).display();
            afterGround.run();
            if (boxShown)
                box.display();
            if (mark != null) {
                DrawBatch2D batch = batch2D();
                int state = batch.state(black, camera2D(), ELightReception2D.NONE);
                if (state >= 0)
                    batch.quad(state, 0, 0f, mark[0], mark[1], 0f, 0f, mark[2], mark[3], 1f, 0f, mark[4], mark[5],
                            1f, 1f, mark[6], mark[7], 0f, 1f, 0x000000FF);
            }
            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            super.unload();
            ground.unload();
            hud.unload();
            box.unload();
            black.release();
        }
    }

    private static ZoneScene start(SceneRunner runner, Consumer<ZoneScene> setUp) {
        setup = setUp;
        try {
            runner.start(ZoneScene::new).untilLoaded();
            runner.frames(2);
            return (ZoneScene) runner.scene();
        } finally {
            setup = scene -> {};
        }
    }

    // The red of the light image as it is now, by the pixel of the view
    private static final class LightPixels {
        private final FloatBuffer texels = BufferUtils.createFloatBuffer(WIDTH * HEIGHT * 3);

        LightPixels(Lighting2D lighting) {
            lighting.getImage().bindRenderTexture(0);
            glGetTexImage(GL_TEXTURE_2D, 0, GL_RGB, GL_FLOAT, texels);
        }

        float at(int x, int y) {
            return texels.get(((HEIGHT - 1 - y) * WIDTH + x) * 3);
        }
    }

    private static LightPixels light(SceneRunner runner, ZoneScene scene) {
        runner.frames(1);
        return new LightPixels(scene.lighting);
    }

    private static int red(CapturedImage image, int x, int y) {
        return (image.rgb(x, y) >> 16) & 0xFF;
    }

    private static Color4f grey(float level) {
        return new Color4f(level, level, level, 1f);
    }

    private static float toLinear(float value) {
        return value <= 0.04045f ? value / 12.92f : (float) Math.pow((value + 0.055f) / 1.055f, 2.4f);
    }

    private static float toSRGB(float value) {
        return value <= 0.0031308f ? value * 12.92f : 1.055f * (float) Math.pow(value, 1.0 / 2.4) - 0.055f;
    }

    @Test
    void aBlackZoneOverTheAmbientSharpAtThePixel(SceneRunner runner) {
        // Pixels 32 to 95, 16 to 63
        ZoneScene scene = start(runner, s -> {
            s.lighting.setAmbient(grey(0.5f));
            s.zone(2f, 1f, 4f, 3f);
        });
        assertEquals(1, scene.lighting.lastDrawnAmbientZones());
        LightPixels light = light(runner, scene);
        CapturedImage image = runner.capture();
        for (int y = 0; y < HEIGHT; ++y) {
            for (int x = 0; x < WIDTH; ++x) {
                boolean inside = x >= 32 && x < 96 && y >= 16 && y < 64;
                assertEquals(inside ? 0f : toLinear(0.5f), light.at(x, y), 1e-3f, x + ", " + y);
                assertEquals(inside ? 0 : 128, red(image, x, y), 1, "the ground at " + x + ", " + y);
            }
        }
        runner.toEmptyScene();
    }

    @Test
    void aVeryDarkZoneIsTheSameAsTheAmbient(SceneRunner runner) {
        ZoneScene scene = start(runner, s -> s.zone(2f, 1f, 4f, 3f).setColor(grey(0.05f)));
        LightPixels zone = light(runner, scene);
        int picture = red(runner.capture(), 40, 30);
        scene.lighting.ambientZones().get(0).setEnabled(false);
        scene.lighting.setAmbient(grey(0.05f));
        LightPixels ambient = light(runner, scene);
        assertEquals(ambient.at(40, 30), zone.at(40, 30), 5e-6f);
        assertEquals(toLinear(0.05f), zone.at(40, 30), 5e-6f, "not rounded to a color of 8 bits");
        assertEquals(red(runner.capture(), 40, 30), picture);
        runner.toEmptyScene();
    }

    @Test
    void theLightsAreAddedInTheZone(SceneRunner runner) {
        for (boolean sorted : new boolean[]{false, true}) {
            ZoneScene scene = start(runner, s -> {
                if (sorted)
                    s.setDrawSortKey(DrawSortKeys.layerThenState());
                s.lighting.setAmbient(grey(0.5f));
                s.zone(2f, 1f, 4f, 3f).setColor(grey(0.2f));
                // The pixels 64 to 127, 16 to 79
                s.lighting.add(new PointLight2D(4f, 4f).setFalloff(0f).setIntensity(0.3f).setPosition(6f, 3f));
            });
            LightPixels light = light(runner, scene);
            String where = sorted ? "sorted: " : "not sorted: ";
            assertEquals(toLinear(0.2f), light.at(40, 30), 1e-3f, where + "the zone alone");
            assertEquals(toLinear(0.2f) + 0.3f, light.at(80, 30), 1e-3f, where + "the light in the zone");
            assertEquals(toLinear(0.5f) + 0.3f, light.at(110, 30), 1e-3f, where + "the light out of it");
            assertEquals(toLinear(0.5f), light.at(200, 30), 1e-3f, where + "the ambient");
            runner.toEmptyScene();
        }
    }

    @Test
    void theShadowsOfALightInTheZone(SceneRunner runner) {
        // The light over the whole view, from the left of the zone; behind the occluder, the zone or the ambient alone
        ZoneScene scene = start(runner, s -> {
            s.lighting.setAmbient(grey(0.5f));
            s.zone(2f, 1f, 8f, 8f).setColor(grey(0.2f));
            s.lighting.addOccluder(new Occluder2D(1f, 4f).setPosition(6.5f, 5f));
            s.lighting.add(new PointLight2D(40f, 40f).setFalloff(0f).setIntensity(0.3f).setShadows(true)
                    .setPosition(4f, 5f));
        });
        LightPixels light = light(runner, scene);
        assertEquals(1, scene.lighting.lastShadowLights());
        assertEquals(toLinear(0.2f) + 0.3f, light.at(80, 80), 2e-3f, "lit in the zone");
        assertEquals(toLinear(0.2f), light.at(140, 80), 2e-3f, "in the shadow, in the zone");
        assertEquals(toLinear(0.5f), light.at(200, 80), 2e-3f, "in the shadow, out of the zone");
        assertEquals(toLinear(0.5f) + 0.3f, light.at(16, 80), 2e-3f, "lit out of the zone");
        runner.toEmptyScene();
    }

    // The image drawn again in the middle of a frame: what was asked before reads the ambient light it was asked with
    @Test
    void drawnAgainAfterADrawOfTheAmbientLight(SceneRunner runner) {
        AmbientLightZone2D[] zone = new AmbientLightZone2D[1];
        ZoneScene scene = start(runner, s -> {
            s.lighting.setAmbient(grey(0.5f));
            zone[0] = s.zone(2f, 1f, 4f, 3f).setColor(grey(0.2f));
            s.ground.setLightReception(ELightReception2D.AMBIENT);
            // Over the right half of the zone
            s.box.setColorMode(new Color4f(1f, 1f, 1f, 1f));
            s.box.setLightReception(ELightReception2D.AMBIENT);
            s.box.setSizePix(32f, 48f);
            s.box.setPosition(new Vector2f(4f, 1f));
            s.boxShown = true;
        });
        for (boolean off : new boolean[]{false, true}) {
            scene.afterGround = () -> {
                zone[0].setColor(grey(0.8f)).setEnabled(!off);
                scene.lighting.render();
                zone[0].setColor(grey(0.2f)).setEnabled(true);
            };
            runner.frames(1);
            CapturedImage image = runner.capture();
            String where = off ? "the zone off: " : "another color: ";
            assertEquals(51, red(image, 40, 30), 1, where + "the ground, asked before");
            assertEquals(off ? 128 : 204, red(image, 80, 30), 1, where + "the rectangle, asked after");
            assertEquals(128, red(image, 200, 30), 1, where + "out of the zone");
        }
        scene.afterGround = () -> {};
        runner.toEmptyScene();
    }

    // Each reception, batched and drawn alone, in both color modes: the zone, the zone with a light, the ambient
    @Test
    void theReceptions(SceneRunner runner) {
        for (ERenderColorSpace space : new ERenderColorSpace[]{ERenderColorSpace.GAMMA, ERenderColorSpace.LINEAR}) {
            colorSpace = space;
            ZoneScene scene;
            try {
                scene = start(runner, s -> {
                    s.lighting.setAmbient(grey(0.5f));
                    s.zone(2f, 1f, 4f, 3f).setColor(grey(0.2f));
                    s.lighting.add(new PointLight2D(4f, 4f).setFalloff(0f).setIntensity(0.3f).setPosition(6f, 3f));
                });
            } finally {
                colorSpace = ERenderColorSpace.INHERIT;
            }
            int lit = Math.round(toSRGB(toLinear(0.2f) + 0.3f) * 255);
            for (EBatch2DMode mode : new EBatch2DMode[]{EBatch2DMode.ORPHAN, EBatch2DMode.OFF}) {
                try {
                    Views.engine().setBatch2DMode(mode);
                    String where = space + ", batch " + mode + ": ";
                    scene.ground.setLightReception(ELightReception2D.FULL);
                    assertPixels(runner, where + "FULL", 51, lit, 128);
                    scene.ground.setLightReception(ELightReception2D.INHERIT);
                    assertPixels(runner, where + "INHERIT", 51, lit, 128);
                    scene.ground.setLightReception(ELightReception2D.AMBIENT);
                    assertPixels(runner, where + "AMBIENT, the light ignored", 51, 51, 128);
                    scene.ground.setLightReception(ELightReception2D.NONE);
                    assertPixels(runner, where + "NONE", 255, 255, 255);

                    scene.onScreen = true;
                    assertPixels(runner, where + "INHERIT on the screen camera", 255, 255, 255);
                    scene.hud.setLightReception(ELightReception2D.AMBIENT);
                    assertPixels(runner, where + "AMBIENT on the screen camera", 51, 51, 128);
                    scene.hud.setLightReception(ELightReception2D.INHERIT);
                    scene.onScreen = false;

                    scene.ground.setLightReception(ELightReception2D.AMBIENT);
                    scene.lighting.setEnabled(false);
                    assertPixels(runner, where + "the lighting off", 255, 255, 255);
                    scene.lighting.setEnabled(true);

                    // Without a zone, the ambient of the view again
                    scene.lighting.ambientZones().get(0).setEnabled(false);
                    assertPixels(runner, where + "AMBIENT, the zone off", 128, 128, 128);
                    scene.lighting.ambientZones().get(0).setEnabled(true);
                } finally {
                    Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                }
            }
            runner.toEmptyScene();
        }
    }

    // In the zone, in the zone and the light, out of both
    private static void assertPixels(SceneRunner runner, String where, int zone, int lit, int ambient) {
        runner.frames(1);
        CapturedImage image = runner.capture();
        assertEquals(zone, red(image, 40, 30), 1, where + ", in the zone");
        assertEquals(lit, red(image, 80, 30), 1, where + ", in the zone and the light");
        assertEquals(ambient, red(image, 200, 30), 1, where + ", out of both");
    }

    // The zone darkens the pixels of the same rectangle drawn in the world, whatever the zoom, the place and the turn
    // of the camera and of the zone
    @Test
    void thePixelsOfTheSameRectangleDrawn(SceneRunner runner) {
        AmbientLightZone2D zone = new AmbientLightZone2D(4.3f, 2.1f).setPosition(8.13f, 5.27f);
        ZoneScene scene = start(runner, s -> s.lighting.addAmbientZone(zone));
        Camera2D camera = scene.camera2D();
        camera.setPixelSnap(EPixelSnap.OFF);
        for (float zoom : new float[]{1f, 1.5f, 2f, 4f}) {
            for (float turn : new float[]{0f, 0.3f}) {
                for (int degrees : new int[]{0, 20}) {
                    camera.setZoomLevel(zoom);
                    camera.setRotation(turn);
                    // The world turns around its origin: the zone near the middle of the view, off the pixels
                    double x = 8.13 * Math.cos(turn) - 5.27 * Math.sin(turn);
                    double y = 8.13 * Math.sin(turn) + 5.27 * Math.cos(turn);
                    camera.setPos((float) (x - camera.getViewWidth() / 2 + 0.017),
                            (float) (y - camera.getViewHeight() / 2 + 0.023));
                    zone.setRotation((float) Math.toRadians(degrees));
                    String where = "zoom " + zoom + ", camera turned by " + turn + ", zone by " + degrees;

                    zone.setEnabled(true);
                    scene.mark = null;
                    runner.frames(1);
                    CapturedImage dark = runner.capture();
                    zone.setEnabled(false);
                    scene.mark = corners(zone, degrees);
                    runner.frames(1);
                    CapturedImage drawn = runner.capture();
                    int wrong = 0;
                    int inside = 0;
                    for (int py = 0; py < HEIGHT; ++py) {
                        for (int px = 0; px < WIDTH; ++px) {
                            wrong += red(dark, px, py) != red(drawn, px, py) ? 1 : 0;
                            inside += red(drawn, px, py) == 0 ? 1 : 0;
                        }
                    }
                    assertTrue(inside > 1500 * zoom, where + ": in the view, " + inside);
                    assertEquals(0, wrong, where);
                    if (degrees != 0)
                        continue;

                    // The same box by a renderer of the engine
                    scene.mark = null;
                    scene.box.setSizePix(4.3f * PIXELS_PER_UNIT, 2.1f * PIXELS_PER_UNIT);
                    scene.box.setPosition(new Vector2f(8.13f - 2.15f, 5.27f - 1.05f));
                    scene.boxShown = true;
                    runner.frames(1);
                    CapturedImage rectangle = runner.capture();
                    scene.boxShown = false;
                    for (int py = 0; py < HEIGHT; ++py) {
                        for (int px = 0; px < WIDTH; ++px)
                            wrong += red(dark, px, py) != red(rectangle, px, py) ? 1 : 0;
                    }
                    assertEquals(0, wrong, where + ", a RectangleRenderer");
                }
            }
        }
        runner.toEmptyScene();
    }

    private static float[] corners(AmbientLightZone2D zone, double degrees) {
        float cos = degrees == 0 ? 1f : (float) Math.cos((float) Math.toRadians(degrees));
        float sin = degrees == 0 ? 0f : (float) Math.sin((float) Math.toRadians(degrees));
        float[] corners = new float[8];
        for (int i = 0; i < 4; ++i) {
            float x = i == 0 || i == 3 ? -zone.getWidth() / 2 : zone.getWidth() / 2;
            float y = i < 2 ? -zone.getHeight() / 2 : zone.getHeight() / 2;
            corners[i * 2] = zone.getPosition().x() + (x * cos - y * sin);
            corners[i * 2 + 1] = zone.getPosition().y() + (x * sin + y * cos);
        }
        return corners;
    }

    @Test
    void theLargestOrderThenTheLastAddedIsSeen(SceneRunner runner) {
        theLargestOrderThenTheLastAddedIsSeen(runner, false);
        theLargestOrderThenTheLastAddedIsSeen(runner, true);
    }

    private static void theLargestOrderThenTheLastAddedIsSeen(SceneRunner runner, boolean sorted) {
        AmbientLightZone2D[] zones = new AmbientLightZone2D[3];
        ZoneScene scene = start(runner, s -> {
            if (sorted)
                s.setDrawSortKey(DrawSortKeys.layerThenState());
            zones[0] = s.zone(1f, 1f, 6f, 6f).setColor(grey(0.2f));
            zones[1] = s.zone(3f, 1f, 6f, 6f).setColor(grey(0.4f));
            zones[2] = s.zone(5f, 1f, 6f, 6f).setColor(grey(0.6f)).setOrder(-1);
        });
        // The pixel 90 is in the three, 60 in the first two, 130 in the last two
        LightPixels light = light(runner, scene);
        assertEquals(toLinear(0.4f), light.at(90, 50), 1e-3f, "the last added of the order 0");
        assertEquals(toLinear(0.4f), light.at(60, 50), 1e-3f);
        assertEquals(toLinear(0.4f), light.at(130, 50), 1e-3f, "over the order -1");
        assertEquals(toLinear(0.6f), light.at(160, 50), 1e-3f);

        zones[0].setOrder(1);
        light = light(runner, scene);
        assertEquals(toLinear(0.2f), light.at(90, 50), 1e-3f, "its order now the largest");
        zones[2].setOrder(2);
        assertEquals(toLinear(0.6f), light(runner, scene).at(90, 50), 1e-3f);
        runner.toEmptyScene();
    }

    // ---- Fades ----

    // The share of the zone t of the way across a fade
    private static float part(float t, boolean darker) {
        t = Math.max(0f, Math.min(1f, t));
        return darker ? 1 - (1 - t) * (1 - t) : t * t;
    }

    private static float mix(float under, float zone, float part) {
        return under * (1 - part) + zone * part;
    }

    @Test
    void oneEdgeFadesInwardTheOthersAreSharp(SceneRunner runner) {
        AmbientLightZone2D[] zone = new AmbientLightZone2D[1];
        // The pixels 32 to 223, 16 to 111; its right edge fades over the pixels 160 to 223
        ZoneScene scene = start(runner, s -> zone[0] = s.zone(2f, 1f, 12f, 6f).setEdgeFade(0f, 0f, 4f, 0f));
        for (boolean darker : new boolean[]{true, false}) {
            float ambient = darker ? 1f : 0f;
            float inside = darker ? 0f : 1f;
            scene.lighting.setAmbient(grey(ambient));
            zone[0].setColor(grey(inside));
            LightPixels light = light(runner, scene);
            CapturedImage image = runner.capture();
            String where = darker ? "darker, " : "brighter, ";
            for (int y = 0; y < HEIGHT; ++y) {
                for (int x = 0; x < WIDTH; ++x) {
                    boolean in = x >= 32 && x < 224 && y >= 16 && y < 112;
                    float expected = in ? mix(ambient, inside, part((224 - x - 0.5f) / 64f, darker)) : ambient;
                    assertEquals(expected, light.at(x, y), 2e-3f, where + x + ", " + y);
                }
            }
            // Even on the screen: near the straight line between both colors, and never back
            for (int x = 160; x < 224; ++x) {
                float straight = mix(ambient, inside, (224 - x - 0.5f) / 64f) * 255;
                assertEquals(straight, red(image, x, 60), 0.06f * 255, where + "on the screen at " + x);
                int step = red(image, x, 60) - red(image, x - 1, 60);
                assertTrue(darker ? step >= 0 : step <= 0, where + "always the same way at " + x);
            }
        }

        // The same fade for a draw of the ambient light alone
        CapturedImage before = runner.capture();
        scene.lighting.add(new PointLight2D(80f, 80f).setFalloff(0f).setIntensity(1f));
        scene.ground.setLightReception(ELightReception2D.AMBIENT);
        runner.frames(1);
        CapturedImage alone = runner.capture();
        for (int x = 20; x < 240; ++x)
            assertEquals(red(before, x, 60), red(alone, x, 60), 1, "AMBIENT at " + x);
        runner.toEmptyScene();
    }

    @Test
    void theFadesOfACornerMultiplyAndTheWidthFollowsTheZoom(SceneRunner runner) {
        AmbientLightZone2D[] zone = new AmbientLightZone2D[1];
        ZoneScene scene = start(runner, s -> zone[0] = s.zone(1f, 1f, 8f, 4f).setEdgeFade(2f, 1f, 0f, 0f));
        for (int zoom = 1; zoom <= 2; ++zoom) {
            scene.camera2D().setZoomLevel(zoom);
            scene.camera2D().setPos(0f, 0f);
            float unit = PIXELS_PER_UNIT * zoom;
            LightPixels light = light(runner, scene);
            for (int y = 0; y < HEIGHT; ++y) {
                for (int x = 0; x < WIDTH; ++x) {
                    float left = (x + 0.5f) / unit - 1;
                    float top = (y + 0.5f) / unit - 1;
                    boolean in = left > 0 && left < 8 && top > 0 && top < 4;
                    float expected = in ? 1 - part(left / 2, true) * part(top, true) : 1f;
                    assertEquals(expected, light.at(x, y), 2e-3f, "zoom " + zoom + ", " + x + ", " + y);
                }
            }
        }

        // Narrower than its fades: it never reaches its color
        scene.camera2D().setZoomLevel(1f);
        scene.camera2D().setPos(0f, 0f);
        zone[0].setEdgeFade(8f, 0f, 8f, 0f);
        assertEquals(1 - part(0.5f, true) * part(0.5f, true), light(runner, scene).at(16 + 64, 40), 1e-2f);
        runner.toEmptyScene();
    }

    @Test
    void aTurnedZoneFadesOnItsOwnSides(SceneRunner runner) {
        // Turned by a quarter: its left edge is at the top of the view (x goes to y). The pixels 112 to 175, 32 to 159
        ZoneScene scene = start(runner, s -> s.zone(5f, 4f, 8f, 4f).setEdgeFade(4f, 0f, 0f, 0f)
                .setRotation((float) Math.PI / 2));
        LightPixels light = light(runner, scene);
        for (int y = 34; y < 158; ++y)
            assertEquals(1 - part((y + 0.5f - 32) / 64f, true), light.at(144, y), 3e-3f, "at " + y);
        assertEquals(1f, light.at(144, 30), 1e-3f);
        assertEquals(1f, light.at(109, 100), 1e-3f, "sharp on its other sides");
        assertEquals(0f, light.at(114, 150), 1e-3f);
        assertEquals(1f, light.at(178, 150), 1e-3f);
        runner.toEmptyScene();
    }

    @Test
    void aZoneFadesToTheOneUnderIt(SceneRunner runner) {
        ZoneScene scene = start(runner, s -> {
            s.zone(1f, 1f, 16f, 8f).setColor(grey(0.4f));
            s.zone(5f, 1f, 8f, 8f).setOrder(1).setEdgeFade(4f, 0f, 0f, 0f);
        });
        LightPixels light = light(runner, scene);
        for (int x = 80; x < 144; ++x)
            assertEquals(mix(toLinear(0.4f), 0f, part((x + 0.5f - 80) / 64f, true)), light.at(x, 60), 2e-3f,
                    "at " + x);
        runner.toEmptyScene();
    }

    // Brighter than the zone under it, darker than the ambient light of the view: even against what it fades to
    @Test
    void aZoneBrighterThanTheOneUnderItFadesEvenlyWhateverTheAmbient(SceneRunner runner) {
        ZoneScene scene = start(runner, s -> {
            s.zone(1f, 1f, 16f, 8f);
            s.zone(5f, 1f, 8f, 8f).setColor(grey(0.5f)).setOrder(1).setEdgeFade(4f, 0f, 0f, 0f)
                    .setRotation((float) Math.PI);
        });
        // Turned by a half: its left edge is on the right of the view, the fade over the pixels 144 to 207
        for (float ambient : new float[]{1f, 0.7f, 0.1f}) {
            scene.lighting.setAmbient(grey(ambient));
            LightPixels light = light(runner, scene);
            for (int x = 144; x < 207; ++x)
                assertEquals(toLinear(0.5f) * part((208 - x - 0.5f) / 64f, false), light.at(x, 60), 2e-3f,
                        "ambient " + ambient + ", at " + x);
        }
        runner.toEmptyScene();
    }

    // ---- Life ----

    @Test
    void theSecondImageIsMadeAtTheFirstVisibleZoneOnly(SceneRunner runner) {
        AmbientLightZone2D[] zones = new AmbientLightZone2D[3];
        ZoneScene scene = start(runner, s -> {
            zones[0] = s.zone(2f, 1f, 4f, 3f).setEnabled(false);
            zones[1] = s.zone(100f, 1f, 4f, 3f);
            zones[2] = s.zone(2f, 1f, 0f, 3f);
        });
        assertEquals(0, scene.lighting.lastDrawnAmbientZones(), "off, out of the view, and without width");
        Map<String, Integer> none = runner.leakSnapshot();
        zones[1].setPosition(4f, 4f);
        runner.frames(2);
        assertEquals(1, scene.lighting.lastDrawnAmbientZones());
        Map<String, Integer> visible = runner.leakSnapshot();
        assertNotEquals(none, visible, "an image more");

        zones[0].setEnabled(true);
        runner.frames(2);
        assertEquals(2, scene.lighting.lastDrawnAmbientZones());
        assertEquals(visible, runner.leakSnapshot(), "one image for every zone");
        runner.toEmptyScene();
    }

    @Test
    void anAnchorPlacesItOncePerImage(SceneRunner runner) {
        int[] reads = {0};
        ZoneScene scene = start(runner, s -> s.zone(0f, 0f, 2f, 2f).setAnchor((zone, out) -> {
            ++reads[0];
            out.set(5f, 5f);
        }));
        reads[0] = 0;
        LightPixels light = light(runner, scene);
        assertEquals(1, reads[0], "once for both images");
        assertEquals(0f, light.at(80, 80), 1e-3f);
        assertEquals(1f, light.at(8, 8), 1e-3f);
        runner.toEmptyScene();
    }

    @Test
    void theCommandGivesTheZones(SceneRunner runner) {
        start(runner, s -> s.zone(2f, 1f, 4f, 3f).setColor(new Color4f(0f, 0f, 0.25f, 1f)).setOrder(2)
                .setEdgeFade(0f, 0f, 1.5f, 0f));
        CommandResult result = runner.execute("light");
        assertTrue(result.isSuccess(), result.getMessage());
        assertTrue(result.getMessage().contains("1 ambient zones (1 drawn)"), result.getMessage());
        JSONObject data = (JSONObject) result.getData();
        assertEquals(1, data.getInt("drawnAmbientZones"));
        JSONObject zone = data.getJSONArray("ambientZones").getJSONObject(0);
        assertEquals(4, zone.getDouble("x"), 1e-6);
        assertEquals(2.5, zone.getDouble("y"), 1e-6);
        assertEquals(4, zone.getDouble("width"), 1e-6);
        assertEquals(0.25, zone.getJSONArray("color").getDouble(2), 1e-6);
        assertEquals(2, zone.getInt("order"));
        assertEquals(1.5, zone.getJSONArray("edgeFade").getDouble(2), 1e-6);
        assertTrue(zone.getBoolean("enabled"));

        runner.execute("light ambient 0.5 0.5 0.5");
        assertEquals(0.25f, ((ZoneScene) runner.scene()).lighting.ambientZones().get(0).getColor().z,
                "the ambient light of the view only");
        runner.toEmptyScene();
    }

    @Test
    void theZoneOfAnEntityIsInTheLightingOfItsWorld(SceneRunner runner) {
        ZoneScene scene = start(runner, s -> {});
        try (Views.Scope ignored = Views.enter(scene)) {
            EntityWorld world = new EntityWorld();
            Entity early = new Entity("early").setBox(5f, 5f, 2f, 2f);
            AmbientLightZone2D waiting = early.add(new AmbientLightZone2DComponent()).zone();
            world.add(early);
            assertNull(waiting.getLighting(), "no lighting yet: it waits");

            world.setLighting2D(scene.lighting);
            assertSame(scene.lighting, waiting.getLighting());
            LightPixels light = light(runner, scene);
            assertEquals(0f, light.at(96, 96), 1e-3f, "the box of the entity");
            assertEquals(1f, light.at(72, 72), 1e-3f);

            Entity late = new Entity("late");
            AmbientLightZone2D carried = late.add(new AmbientLightZone2DComponent()).zone();
            world.add(late);
            assertTrue(scene.lighting.ambientZones().contains(carried), "added with its entity");
            world.remove(late);
            assertFalse(scene.lighting.ambientZones().contains(carried), "removed with its entity");
            world.setLighting2D(null);
            assertNull(waiting.getLighting());
            assertTrue(scene.lighting.ambientZones().isEmpty());
            world.clear();
        }
        runner.toEmptyScene();
    }

    @Test
    void theZonesAreGoneWithTheScene(SceneRunner runner) {
        Map<String, Integer> before = runner.leakSnapshot();
        ZoneScene scene = start(runner, s -> s.zone(2f, 1f, 4f, 3f));
        AmbientLightZone2D zone = scene.lighting.ambientZones().get(0);
        assertSame(scene.lighting, zone.getLighting());
        runner.toEmptyScene();
        assertNull(zone.getLighting(), "its zones left it");
        assertThrows(IllegalStateException.class, () -> scene.lighting.addAmbientZone(zone), "released");
        runner.assertNoLeak(before);
    }
}
