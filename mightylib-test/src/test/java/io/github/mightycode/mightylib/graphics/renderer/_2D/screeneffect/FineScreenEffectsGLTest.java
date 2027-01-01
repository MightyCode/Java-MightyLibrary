package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.renderer._2D.EFrameBufferFormat;
import io.github.mightycode.mightylib.graphics.renderer._2D.FrameBuffer;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.internal.ScreenEffectAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.surface.BasicBindableObject;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.test.Allocations;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.utils.EngineLog;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.Map;
import java.util.Random;
import java.util.function.IntFunction;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL11.*;

/*
 * The full screen effects on a surface of several pixels per virtual pixel (ESurfaceResolution.WINDOW), compared with the
 * same chain on the surface of the virtual size. On small surfaces made by the test, filled and read back pixel by pixel
 * (from the bottom left): the CI draws each pixel on the processor.
 */
@MightySceneTest(config = FineScreenEffectsGLTest.Config.class, sources = "src/test/sources/fine-effects")
class FineScreenEffectsGLTest {
    // In virtual pixels
    private static final int WIDTH = 48, HEIGHT = 32;
    private static final int[] SCALES = {2, 3};
    private static final float LEVEL = 1f / 255f;

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    public static final class BlankScene extends Scene {
        @Override
        public void display() {
            setVirtualScene();
            clear();
            setAndDisplayRealScene();
        }
    }

    // The colors of an image, as stored in its surface
    static final class Pixels {
        final int width;
        final int height;
        final float[] rgba;

        Pixels(int width, int height) {
            this.width = width;
            this.height = height;
            rgba = new float[4 * width * height];
        }

        float get(int x, int y, int channel) {
            return rgba[4 * (y * width + x) + channel];
        }

        Pixels set(int x, int y, float value) {
            for (int channel = 0; channel < 4; ++channel)
                rgba[4 * (y * width + x) + channel] = channel == 3 ? 1f : value;
            return this;
        }

        // Each pixel in scale x scale ones
        Pixels enlarged(int scale) {
            Pixels result = new Pixels(width * scale, height * scale);
            for (int y = 0; y < result.height; ++y) {
                for (int x = 0; x < result.width; ++x)
                    System.arraycopy(rgba, 4 * (y / scale * width + x / scale), result.rgba,
                            4 * (y * result.width + x), 4);
            }
            return result;
        }

        static Pixels noise(int width, int height) {
            Random random = new Random(42);
            Pixels result = new Pixels(width, height);
            for (int i = 0; i < result.rgba.length; ++i)
                result.rgba[i] = i % 4 == 3 ? 1f : random.nextInt(256) / 255f;
            return result;
        }

        static Pixels black(int width, int height) {
            Pixels result = new Pixels(width, height);
            for (int i = 3; i < result.rgba.length; i += 4)
                result.rgba[i] = 1f;
            return result;
        }
    }

    // A chain on a surface of the test, of scale pixels per virtual pixel
    static final class Chain implements AutoCloseable {
        final ScreenEffects2D effects;
        // Changed by a test: the same surface, of larger virtual pixels
        int scale;
        final FrameBuffer surface;
        // Draws in the surface before the effects, when a test gives it
        Runnable drawer = () -> {};
        private final SceneRunner runner;
        private final Scene scene;

        Chain(SceneRunner runner, int scale, EFrameBufferFormat format, ScreenEffect2D... added) {
            this.runner = runner;
            this.scale = scale;
            scene = runner.scene();
            try (Views.Scope ignored = Views.enter(scene)) {
                surface = new FrameBuffer(new BasicBindableObject(), WIDTH * scale, HEIGHT * scale, format, false);
                effects = ScreenEffectAccess.effects().create(scene, surface);
                for (ScreenEffect2D effect : added)
                    effects.add(effect);
            }
        }

        // The image after a frame of the chain, every program loaded
        Pixels draw(Pixels image) {
            assertEquals(surface.getWidth(), image.width);
            assertEquals(surface.getHeight(), image.height);
            // A frame asks for the programs of the effects, the next ones for those of the chain
            for (int i = 0; i < 3 && effects.lastPasses() == 0; ++i) {
                frame(image);
                runner.frames(2);
            }
            return frame(image);
        }

        Pixels frame(Pixels image) {
            try (Views.Scope ignored = Views.enter(scene)) {
                surface.bindRenderTexture(0);
                glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, image.width, image.height, GL_RGBA, GL_FLOAT, image.rgba);
                surface.bindFrameBuffer();
                GLContext.setViewport(0, 0, image.width, image.height, scale);
                try {
                    ScreenEffectAccess.effects().surfaceStarting(effects);
                    drawer.run();
                    ScreenEffectAccess.effects().surfaceEnding(effects);
                    assertEquals(scale, GLContext.current().viewportScale(), "given back");
                    return read(image.width, image.height);
                } finally {
                    surface.unbindFrameBuffer();
                }
            }
        }

        // As in a released game: the checks of the GL errors build their messages
        void assertNoAllocation() {
            try (Views.Scope ignored = Views.enter(scene)) {
                EngineLog log = Views.engine().log();
                boolean checked = log.isGLErrorCheck();
                log.setGLErrorCheck(false);
                surface.bindFrameBuffer();
                GLContext.setViewport(0, 0, surface.getWidth(), surface.getHeight(), scale);
                try {
                    Allocations.assertNoAllocationPerOperation(count -> {
                        for (int i = 0; i < count; ++i) {
                            ScreenEffectAccess.effects().surfaceStarting(effects);
                            ScreenEffectAccess.effects().surfaceEnding(effects);
                        }
                    }, 200);
                } finally {
                    surface.unbindFrameBuffer();
                    log.setGLErrorCheck(checked);
                }
            }
        }

        // The content of a work surface
        Pixels content(ScreenEffectSurface work) {
            try (Views.Scope ignored = Views.enter(scene)) {
                work.buffer().bindFrameBuffer();
                try {
                    return read(work.width(), work.height());
                } finally {
                    work.buffer().unbindFrameBuffer();
                }
            }
        }

        @Override
        public void close() {
            try (Views.Scope ignored = Views.enter(scene)) {
                ScreenEffectAccess.effects().release(effects);
                surface.unload();
            }
        }
    }

    // Of the target bound
    private static Pixels read(int width, int height) {
        Pixels result = new Pixels(width, height);
        glReadPixels(0, 0, width, height, GL_RGBA, GL_FLOAT, result.rgba);
        assertEquals(GL_NO_ERROR, glGetError());
        return result;
    }

    private static void start(SceneRunner runner) {
        runner.start(BlankScene::new).untilLoaded();
        runner.frames(2);
    }

    // The color of each pixel, but for those nearer than margin to an edge, is that of expected moved by moveX, moveY
    private static void assertMoved(Pixels expected, Pixels actual, int moveX, int moveY, int margin, float tolerance,
                                    String what) {
        for (int y = margin; y < actual.height - margin; ++y) {
            for (int x = margin; x < actual.width - margin; ++x) {
                for (int channel = 0; channel < 3; ++channel) {
                    float wanted = expected.get(x - moveX, y - moveY, channel);
                    if (Math.abs(wanted - actual.get(x, y, channel)) > tolerance)
                        fail(what + ": " + actual.get(x, y, channel) + " instead of " + wanted + " at " + x + "," + y);
                }
            }
        }
    }

    private static ShakeEffect2D shake(float x, float y) {
        ShakeEffect2D shake = new ShakeEffect2D();
        shake.parameter(ShakeEffect2D.OFFSET).set(x, y, 0f, 0f);
        return shake;
    }

    // What the effect gives on each scale is what it gives on the virtual surface, enlarged
    private static void assertSameEnlarged(SceneRunner runner, Supplier<ScreenEffect2D> effect) {
        Pixels image = Pixels.noise(WIDTH, HEIGHT);
        Pixels virtual;
        int passes;
        try (Chain chain = new Chain(runner, 1, EFrameBufferFormat.SRGB8_ALPHA8, effect.get())) {
            virtual = chain.draw(image);
            passes = chain.effects.lastPasses();
            assertTrue(passes > 0, "drawn");
        }
        for (int scale : SCALES) {
            try (Chain chain = new Chain(runner, scale, EFrameBufferFormat.SRGB8_ALPHA8, effect.get())) {
                assertMoved(virtual.enlarged(scale), chain.draw(image.enlarged(scale)), 0, 0, 0, 1.01f * LEVEL,
                        "scale " + scale);
                assertEquals(passes, chain.effects.lastPasses());
            }
        }
    }

    @Test
    void aBlurAndAWholeShakeAreInVirtualPixels(SceneRunner runner) {
        start(runner);
        assertSameEnlarged(runner, () -> new BlurEffect2D().setRadius(3.5f));
        assertSameEnlarged(runner, () -> shake(3f, -2f));
        runner.toEmptyScene();
    }

    @Test
    void aShakeIsRoundedToAPixelOfTheImage(SceneRunner runner) {
        start(runner);
        Pixels image = Pixels.noise(WIDTH * 2, HEIGHT * 2);
        try (Chain chain = new Chain(runner, 2, EFrameBufferFormat.SRGB8_ALPHA8, shake(0.5f, 0.5f))) {
            // Downwards: towards the first rows read back
            assertMoved(image, chain.draw(image), 1, -1, 1, 0.5f * LEVEL, "half a virtual pixel");
            chain.effects.effect(ShakeEffect2D.NAME).parameter(ShakeEffect2D.OFFSET).set(-0.7f, 0.2f, 0f, 0f);
            assertMoved(image, chain.frame(image), -1, 0, 1, 0.5f * LEVEL, "nearest pixel");
            chain.effects.effect(ShakeEffect2D.NAME).parameter(ShakeEffect2D.OFFSET).set(0.2f, -0.2f, 0f, 0f);
            chain.frame(image);
            assertEquals(0, chain.effects.lastPasses(), "less than half a pixel: skipped");
        }
        try (Chain chain = new Chain(runner, 1, EFrameBufferFormat.SRGB8_ALPHA8, shake(0.4f, 0f))) {
            chain.draw(Pixels.noise(WIDTH, HEIGHT));
            assertEquals(0, chain.effects.lastPasses(), "on the virtual surface, less than half a pixel");
        }
        runner.toEmptyScene();
    }

    // No step of a virtual pixel, no shimmer: a source moved by a pixel of the image gives the same blur, moved
    @Test
    void aBlurFollowsItsSourceByThePixelsOfTheImage(SceneRunner runner) {
        start(runner);
        for (int scale : SCALES) {
            Pixels image = Pixels.noise(WIDTH, HEIGHT).enlarged(scale);
            Pixels moved = new Pixels(image.width, image.height);
            for (int y = 0; y < image.height; ++y)
                System.arraycopy(image.rgba, 4 * y * image.width, moved.rgba, 4 * (y * image.width + 1),
                        4 * (image.width - 1));
            try (Chain chain = new Chain(runner, scale, EFrameBufferFormat.SRGB8_ALPHA8,
                    new BlurEffect2D().setRadius(3f))) {
                Pixels atRest = chain.draw(image);
                assertMoved(atRest, chain.frame(moved), 1, 0, 4 * scale, 1.01f * LEVEL, "scale " + scale);
            }
        }
        runner.toEmptyScene();
    }

    // ---- Images reduced to virtual pixels ----

    // The image at a quarter of its size, by reads between the pixels as a game writes them
    static final class QuarterEffect extends ScreenEffect2D {
        final ScreenEffectSurface quarter = surface(0.25f);

        QuarterEffect() {
            super("quarter", "kitQuarter");
        }

        @Override
        protected int passes() {
            return 2;
        }

        @Override
        protected void route(int pass, ScreenEffectRoute route) {
            if (pass == 0)
                route.write(quarter);
            else
                route.readInput();
        }

        @Override
        protected boolean linear() {
            return true;
        }
    }

    // Writes what its passes read into surfaces of the size of the view: see probeF.glsl
    static final class ProbeEffect extends ScreenEffect2D {
        final ScreenEffectSurface source = surface(1f, EFrameBufferFormat.RGBA16F);
        final ScreenEffectSurface images = surface(1f, EFrameBufferFormat.RGBA16F);
        final ScreenEffectSurface glow = surface(1f, EFrameBufferFormat.RGBA16F);
        boolean fine;

        ProbeEffect() {
            super("probe", "kitProbe");
        }

        @Override
        protected boolean readsGlow() {
            return true;
        }

        @Override
        protected int passes() {
            return 4;
        }

        @Override
        protected void route(int pass, ScreenEffectRoute route) {
            if (pass == 0)
                route.write(source);
            else if (pass == 1)
                route.read(source).addInput("kitGiven", 1).addGlow("kitGlow", 2).write(images);
            else if (pass == 2)
                route.read(images).addGlow("kitGlow", 2).write(glow);
            else
                route.readInput();
            if (fine)
                route.readFine();
        }

        @Override
        protected boolean linear() {
            return true;
        }
    }

    private static void assertNumbers(Pixels pixels, float a, float b, float c, float d, String what) {
        float[] got = new float[4];
        for (int channel = 0; channel < 4; ++channel)
            got[channel] = pixels.get(5, 7, channel);
        assertArrayEquals(new float[]{a, b, c, d}, got, 0.05f, what);
    }

    // A rectangle of this grey that glows, on the camera of the screen: the virtual size of the window is the whole
    // surface it is drawn in, whatever its size
    private static RectangleRenderer glowing(SceneRunner runner, float grey, float glow) {
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            RectangleRenderer light = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
            light.setReferenceCamera(runner.scene().screenCamera2D());
            light.setColorMode(new Color4f(grey, grey, grey, 1f));
            light.material().setGlow(glow);
            return light;
        }
    }

    @Test
    void aWorkSurfaceHoldsWhatItHoldsOnTheVirtualSurface(SceneRunner runner) {
        start(runner);
        Pixels image = Pixels.noise(WIDTH, HEIGHT);
        QuarterEffect effect = new QuarterEffect();
        Pixels expected;
        try (Chain chain = new Chain(runner, 1, EFrameBufferFormat.SRGB8_ALPHA8, effect)) {
            chain.draw(image);
            expected = chain.content(effect.quarter);
            assertEquals(WIDTH / 4, expected.width);
            assertEquals(3, chain.effects.lastPasses(), "its passes and the copy back");
            assertEquals(2, chain.effects.surfaceCount());
        }
        for (int scale : SCALES) {
            try (Chain chain = new Chain(runner, scale, EFrameBufferFormat.SRGB8_ALPHA8, effect)) {
                Pixels fine = image.enlarged(scale);
                assertMoved(fine, chain.draw(fine), 0, 0, 0, 0.5f * LEVEL, "the last pass reads the fine image");
                assertMoved(expected, chain.content(effect.quarter), 0, 0, 0, 1.01f * LEVEL, "scale " + scale);
                assertEquals(4, chain.effects.lastPasses(), "the reduction too");
                assertEquals(3, chain.effects.surfaceCount());
            }
        }
        runner.toEmptyScene();
    }

    private static double sum(Pixels pixels) {
        double sum = 0;
        for (int i = 0; i < pixels.rgba.length; i += 4)
            sum += pixels.rgba[i];
        return sum;
    }

    // A square of white pixels of the image on black, from this pixel on
    private static Pixels square(int scale, int x, int y, int side) {
        Pixels image = Pixels.black(WIDTH * scale, HEIGHT * scale);
        for (int i = 0; i < side * side; ++i)
            image.set(x + i % side, y + i / side, 1f);
        return image;
    }

    @Test
    void aMovingPixelGivesAsMuchLightToAWorkSurface(SceneRunner runner) {
        start(runner);
        for (int scale : SCALES) {
            QuarterEffect effect = new QuarterEffect();
            try (Chain chain = new Chain(runner, scale, EFrameBufferFormat.RGBA16F, effect)) {
                // A pixel of the image, then a virtual pixel
                for (int side : new int[]{1, scale}) {
                    double expected = (double) side * side / (scale * scale) / 16;
                    for (int step = 0; step < 4 * scale; ++step) {
                        chain.draw(square(scale, 20 * scale + step, 12 * scale + step, side));
                        assertEquals(expected, sum(chain.content(effect.quarter)), expected * 1e-2,
                                "scale " + scale + ", side " + side + ", step " + step);
                    }
                }
            }
        }
        runner.toEmptyScene();
    }

    @Test
    void thePassesReadTheReducedImagesUnlessTheyAskForTheFineOnes(SceneRunner runner) {
        start(runner);
        Vector2i size = runner.scene().context().getWindow().getInfo().getVirtualSizeRef();
        // Half a virtual pixel more than the left half of the surface
        RectangleRenderer light = glowing(runner, 1f, 2f);
        light.setSizePix(size.x * 24.5f / WIDTH, size.y);
        ProbeEffect effect = new ProbeEffect();
        for (int scale : new int[]{1, 2}) {
            try (Chain chain = new Chain(runner, scale, EFrameBufferFormat.SRGB8_ALPHA8, effect)) {
                chain.drawer = light::display;
                effect.fine = false;
                chain.draw(Pixels.black(WIDTH * scale, HEIGHT * scale));
                assertTrue(chain.effects.lastGlow());
                assertNumbers(chain.content(effect.source), WIDTH, HEIGHT, WIDTH, HEIGHT, "its source");
                assertNumbers(chain.content(effect.images), WIDTH, HEIGHT, WIDTH, HEIGHT, "the image given and the glow");
                // Its four passes and the copy back; the image and the glow reduced once each
                assertEquals(scale == 1 ? 5 : 7, chain.effects.lastPasses());
                assertEquals(scale == 1 ? 5 : 7, chain.effects.surfaceCount());
                Pixels glow = chain.content(effect.glow);
                assertEquals(2f, glow.get(23, 10, 0), 0.01f, "in the light");
                if (scale == 2)
                    assertEquals(1f, glow.get(24, 10, 0), 0.01f, "the mean of a virtual pixel half in the light");
                assertEquals(0f, glow.get(25, 10, 0), 0.01f, "out of the light");

                effect.fine = true;
                chain.frame(Pixels.black(WIDTH * scale, HEIGHT * scale));
                assertNumbers(chain.content(effect.source), WIDTH * scale, HEIGHT * scale, WIDTH, HEIGHT,
                        "its fine source, mlTexelSize a virtual pixel");
                assertNumbers(chain.content(effect.images), WIDTH * scale, HEIGHT * scale, WIDTH * scale, HEIGHT * scale,
                        "the fine images");
                assertEquals(5, chain.effects.lastPasses(), "nothing reduced");
            }
        }
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            light.unload();
        }
        runner.toEmptyScene();
    }

    @Test
    void theReducedImagesFollowTheScaleWithoutLeakNorAllocation(SceneRunner runner) {
        Map<String, Integer> empty = runner.leakSnapshot();
        start(runner);
        QuarterEffect effect = new QuarterEffect();
        try (Chain chain = new Chain(runner, 2, EFrameBufferFormat.SRGB8_ALPHA8, effect)) {
            Pixels image = Pixels.noise(WIDTH * 2, HEIGHT * 2);
            Pixels first = chain.draw(image);
            Pixels quarter = chain.content(effect.quarter);
            Map<String, Integer> before = runner.leakSnapshot();
            for (int scale : new int[]{1, 4, 2}) {
                chain.scale = scale;
                assertMoved(first, chain.frame(image), 0, 0, 0, 0.5f * LEVEL, "scale " + scale);
                assertEquals(WIDTH * 2 / scale / 4, effect.quarter.width());
                assertEquals(scale == 1 ? 3 : 4, chain.effects.lastPasses());
            }
            assertMoved(quarter, chain.content(effect.quarter), 0, 0, 0, 0f, "as before");
            assertEquals(before, runner.leakSnapshot());
            chain.assertNoAllocation();
        }
        runner.toEmptyScene();
        runner.assertNoLeak(empty);
    }

    // ---- Bloom ----

    // The halo of the red channel: what the bloom adds to the image
    private static double[] halo(Pixels image, Pixels drawn) {
        double[] halo = new double[image.width * image.height];
        for (int i = 0; i < halo.length; ++i)
            halo[i] = drawn.rgba[4 * i] - image.rgba[4 * i];
        return halo;
    }

    // The sum of the halo, then its center in pixels of the image
    private static double[] sumAndCenter(double[] halo, int width) {
        double sum = 0, x = 0, y = 0;
        for (int i = 0; i < halo.length; ++i) {
            sum += halo[i];
            x += halo[i] * (i % width + 0.5);
            y += halo[i] * (i / width + 0.5);
        }
        return new double[]{sum, x / sum, y / sum};
    }

    // At rest, each virtual pixel has in the mean the halo it has on the virtual surface. In floats: what is measured is
    // the bloom, not the steps of the surface
    @Test
    void theHaloAtRestIsThatOfTheVirtualSurface(SceneRunner runner) {
        start(runner);
        Pixels image = Pixels.black(WIDTH, HEIGHT);
        for (int i = 0; i < 24; ++i)
            image.set(20 + i % 6, 13 + i / 6, 1f);
        // Under the threshold, then a lone pixel
        image.set(10, 10, 0.1f).set(35, 20, 1f);
        BloomEffect2D bloom = new BloomEffect2D().setSpread(3f).setStrength(1f);
        double[] expected;
        try (Chain chain = new Chain(runner, 1, EFrameBufferFormat.RGBA16F, bloom)) {
            expected = halo(image, chain.draw(image));
            assertEquals(7, chain.effects.lastPasses());
            assertEquals(4, chain.effects.surfaceCount(), "three levels and the surface of the chain");
        }
        for (int scale : SCALES) {
            try (Chain chain = new Chain(runner, scale, EFrameBufferFormat.RGBA16F, bloom)) {
                Pixels fine = image.enlarged(scale);
                double[] halo = halo(fine, chain.draw(fine));
                assertEquals(8, chain.effects.lastPasses(), "the cut too");
                assertEquals(5, chain.effects.surfaceCount());
                double most = 0;
                for (int i = 0; i < expected.length; ++i) {
                    double mean = 0;
                    for (int j = 0; j < scale * scale; ++j)
                        mean += halo[(i / WIDTH * scale + j / scale) * fine.width + i % WIDTH * scale + j % scale];
                    most = Math.max(most, Math.abs(mean / (scale * scale) - expected[i]));
                }
                assertTrue(most <= LEVEL, "scale " + scale + ": a halo of " + most / LEVEL + " levels more or less");
            }
        }
        runner.toEmptyScene();
    }

    // A virtual pixel moved by a pixel of the image at a time, over two virtual pixels
    private static void assertHaloFollows(Chain chain, IntFunction<Pixels> imageAt, String what) {
        int scale = chain.scale;
        double[] first = null;
        for (int step = 0; step <= 2 * scale; ++step) {
            Pixels image = imageAt.apply(step);
            double[] got = sumAndCenter(halo(image, chain.draw(image)), image.width);
            if (first == null)
                first = got;
            String where = what + ", scale " + scale + ", step " + step;
            assertTrue(got[0] > 0, where + ": a halo");
            assertEquals(first[0], got[0], first[0] * 0.02, where + ": as much light");
            assertEquals(first[1] + step, got[1], 0.25, where + ": its center, x");
            assertEquals(first[2] + step, got[2], 0.25, where + ": its center, y");
        }
    }

    @Test
    void theHaloOfAMovingPixelFollowsItWithoutFlickering(SceneRunner runner) {
        start(runner);
        for (int scale : SCALES) {
            BloomEffect2D bloom = new BloomEffect2D().setSpread(2f).setStrength(4f);
            try (Chain chain = new Chain(runner, scale, EFrameBufferFormat.RGBA16F, bloom)) {
                assertHaloFollows(chain, step -> square(scale, 24 * scale + step, 16 * scale + step, scale), "bright");
            }
        }
        runner.toEmptyScene();
    }

    // At a threshold of 1: what the draw gives, alone
    @Test
    void theHaloOfAMovingGlowFollowsItWithoutFlickering(SceneRunner runner) {
        start(runner);
        Vector2i size = runner.scene().context().getWindow().getInfo().getVirtualSizeRef();
        // Dark: what is measured is its halo, not its color
        RectangleRenderer light = glowing(runner, 0.1f, 100f);
        for (int scale : SCALES) {
            // A virtual pixel of the surface of the test, in the camera of the screen
            light.setSizePix((float) size.x / WIDTH, (float) size.y / HEIGHT);
            BloomEffect2D bloom = new BloomEffect2D().setThreshold(1f).setSpread(2f).setStrength(4f);
            try (Chain chain = new Chain(runner, scale, EFrameBufferFormat.RGBA16F, bloom)) {
                int[] at = new int[1];
                chain.drawer = () -> {
                    // Upwards on the surface read from the bottom left. A hair inside its pixels
                    light.setPosition(new Vector2f((24 * scale + at[0] + 0.01f) * size.x / (WIDTH * scale),
                            size.y - (17 * scale + at[0] - 0.01f) * size.y / (HEIGHT * scale)));
                    light.display();
                };
                assertHaloFollows(chain, step -> {
                    at[0] = step;
                    return Pixels.black(WIDTH * scale, HEIGHT * scale);
                }, "glowing");
                assertTrue(chain.effects.lastGlow());
            }
        }
        try (Views.Scope ignored = Views.enter(runner.scene())) {
            light.unload();
        }
        runner.toEmptyScene();
    }
}
