package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.renderer._2D.EFrameBufferFormat;
import io.github.mightycode.mightylib.graphics.renderer._2D.FrameBuffer;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.internal.ScreenEffectAccess;
import io.github.mightycode.mightylib.graphics.surface.BasicBindableObject;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.Random;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL11.*;

/*
 * The full screen effects on a surface of several pixels per virtual pixel (ESurfaceResolution.WINDOW), compared with the
 * same chain on the surface of the virtual size. On small surfaces made by the test, filled and read back pixel by pixel
 * (from the bottom left): the CI draws each pixel on the processor.
 */
@MightySceneTest(config = FineScreenEffectsGLTest.Config.class)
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
        final int scale;
        final FrameBuffer surface;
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
                    ScreenEffectAccess.effects().surfaceEnding(effects);
                    assertEquals(scale, GLContext.current().viewportScale(), "given back");
                    return read(image.width, image.height);
                } finally {
                    surface.unbindFrameBuffer();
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
}
