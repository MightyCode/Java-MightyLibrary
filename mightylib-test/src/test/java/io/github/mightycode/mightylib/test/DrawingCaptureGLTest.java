package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.GLStateCache;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL30C.*;

// SceneRunner.captureDrawing: a known drawing at its pixels, top at the top, alpha defined, the GL state given back
@MightySceneTest(config = SceneRunnerTest.Config.class)
class DrawingCaptureGLTest {
    static final int MARK = 0xCC9933;
    // The mark, from the top left of the drawing
    static final int X = 10, Y = 4, WIDTH = 20, HEIGHT = 6;

    // Clears the mark in a scissor (origin at the bottom of the bound framebuffer), its own clear color
    public static final class MarkScene extends Scene {
        void mark(int framebufferHeight) {
            setScissor(X, framebufferHeight - Y - HEIGHT, WIDTH, HEIGHT);
            setClearColor(0xCC, 0x99, 0x33, 1f);
            clear();
            clearScissor();
        }
    }

    private static void assertColor(int expected, int actual, String where) {
        for (int shift = 0; shift <= 16; shift += 8) {
            if (Math.abs(((expected >> shift) & 0xFF) - ((actual >> shift) & 0xFF)) > 1)
                fail(where + ": " + Integer.toHexString(actual) + " instead of " + Integer.toHexString(expected));
        }
    }

    private static MarkScene start(SceneRunner runner) {
        runner.start(MarkScene::new).untilLoaded();
        return assertInstanceOf(MarkScene.class, runner.scene());
    }

    @Test
    void theMarkIsAtItsPixelsTopAtTheTop(SceneRunner runner) {
        MarkScene scene = start(runner);
        Vector2i size = scene.context().getWindow().getInfo().getVirtualSizeCopy();

        CapturedDrawing drawing = runner.captureDrawing(() -> scene.mark(size.y));
        assertEquals(size.x, drawing.width());
        assertEquals(size.y, drawing.height());
        assertEquals(CapturedDrawing.DEFAULT_BACKGROUND, drawing.background());

        for (int y = 0; y < Y + HEIGHT + 2; ++y) {
            for (int x = 0; x < X + WIDTH + 2; ++x) {
                boolean in = x >= X && x < X + WIDTH && y >= Y && y < Y + HEIGHT;
                assertColor(in ? MARK : CapturedDrawing.DEFAULT_BACKGROUND, drawing.image().rgb(x, y), x + "," + y);
                assertEquals(0xFFFFFF, drawing.alpha().rgb(x, y), "opaque at " + x + "," + y);
            }
        }
        assertEquals(WIDTH * HEIGHT, drawing.drawnPixels());
        assertColor(CapturedDrawing.DEFAULT_BACKGROUND, drawing.image().rgb(size.x - 1, size.y - 1), "bottom right");

        // The same drawing again: the same picture, nothing else drawn
        runner.captureDrawing(() -> scene.mark(size.y)).assertMatches(drawing, ImageTolerance.STRICT, "again");
    }

    // A draw in each color space of the scene: the same color, the one written (a linear draw is encoded back by the
    // framebuffer of the capture, sRGB like the one of a view), and the color of the screen
    @Test
    void aLinearDrawIsCapturedAsOnTheScreen(SceneRunner runner) {
        MarkScene scene = start(runner);
        RectangleRenderer rectangle;
        try (Views.Scope ignored = Views.enter(scene)) {
            rectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
            rectangle.setColorMode(new Color4f(0xCC / 255f, 0x99 / 255f, 0x33 / 255f, 1f));
            rectangle.setSizePix(50, 40);
            rectangle.setPosition(new Vector2f(100, 100));
        }
        try {
            for (ERenderColorSpace colorSpace : new ERenderColorSpace[]{ERenderColorSpace.GAMMA,
                    ERenderColorSpace.LINEAR}) {
                try (Views.Scope ignored = Views.enter(scene)) {
                    scene.setColorSpace(colorSpace);
                    CapturedDrawing drawing = runner.captureDrawing(rectangle::display);
                    assertColor(MARK, drawing.image().rgb(120, 115), colorSpace + " captured");
                }
            }
        } finally {
            try (Views.Scope ignored = Views.enter(scene)) {
                scene.setColorSpace(ERenderColorSpace.INHERIT);
                rectangle.unload();
            }
        }
    }

    @Test
    void theBackgroundIsTheOneGiven(SceneRunner runner) {
        start(runner);
        CapturedDrawing empty = runner.captureDrawing(0x102030, () -> { });
        assertEquals(0, empty.drawnPixels());
        assertColor(0x102030, empty.image().rgb(0, 0), "top left");
        assertEquals(0xFFFFFF, empty.alpha().rgb(0, 0));
    }

    @Test
    void theStateOfOpenGLIsGivenBack(SceneRunner runner) {
        MarkScene scene = start(runner);
        Vector2i size = scene.context().getWindow().getInfo().getVirtualSizeCopy();
        int framebuffer = glGetInteger(GL_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        glGetIntegerv(GL_VIEWPORT, viewport);
        float[] clearColor = new float[4];
        glGetFloatv(GL_COLOR_CLEAR_VALUE, clearColor);
        int viewportWidth = GLContext.current().viewportWidth();

        runner.captureDrawing(() -> scene.mark(size.y));

        assertEquals(framebuffer, glGetInteger(GL_FRAMEBUFFER_BINDING), "framebuffer");
        int[] after = new int[4];
        glGetIntegerv(GL_VIEWPORT, after);
        assertArrayEquals(viewport, after, "viewport");
        assertEquals(viewportWidth, GLContext.current().viewportWidth(), "viewport of the context");
        float[] clearAfter = new float[4];
        glGetFloatv(GL_COLOR_CLEAR_VALUE, clearAfter);
        assertArrayEquals(clearColor, clearAfter, "clear color");
        GLStateCache state = GLContext.currentState();
        assertEquals(state.isEnabled(GLStateCache.SCISSOR_TEST), glIsEnabled(GL_SCISSOR_TEST), "scissor");
        assertEquals(state.isEnabled(GLStateCache.FRAMEBUFFER_SRGB), glIsEnabled(GL_FRAMEBUFFER_SRGB), "sRGB");
        assertEquals(state.isDepthMaskWritable(), glGetBoolean(GL_DEPTH_WRITEMASK), "depth mask");
        assertEquals(GL_NO_ERROR, glGetError());

        // The window still shows the scene (its clear color), frames go on
        runner.frames(2);
        assertNotNull(runner.capture());
    }

    @Test
    void aDrawingThatThrowsGivesTheStateBack(SceneRunner runner) {
        start(runner);
        int framebuffer = glGetInteger(GL_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        glGetIntegerv(GL_VIEWPORT, viewport);

        assertThrows(IllegalStateException.class, () -> runner.captureDrawing(() -> {
            throw new IllegalStateException("failed drawing");
        }));

        assertEquals(framebuffer, glGetInteger(GL_FRAMEBUFFER_BINDING));
        int[] after = new int[4];
        glGetIntegerv(GL_VIEWPORT, after);
        assertArrayEquals(viewport, after);
    }

    // The draws asked to the batch before the drawing throws end with the capture: none waits for the next target
    @Test
    void theDrawsOfADrawingThatThrowsEndWithIt(SceneRunner runner) {
        MarkScene scene = start(runner);
        RectangleRenderer rectangle;
        try (Views.Scope ignored = Views.enter(scene)) {
            rectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
            rectangle.setColorMode(new Color4f(1f, 0.5f, 0.2f, 1f));
            rectangle.setSizePix(50, 40);
            rectangle.setPosition(new Vector2f(100, 100));
        }
        try {
            // The batch shader is sent with the time of the frames
            runner.frames(5);
            assertTrue(scene.batch2D().isEnabled(), "the kit draws in the 2D batch");
            assertEquals(0, scene.batch2D().lastFrameDraws(), "the scene draws nothing by itself");

            assertThrows(IllegalStateException.class, () -> runner.captureDrawing(() -> {
                rectangle.display();
                throw new IllegalStateException("failed drawing");
            }));
            assertEquals(1, scene.batch2D().lastFrameDraws(), "the waiting draw ended with the capture");
            assertEquals(0, runner.captureDrawing(() -> { }).drawnPixels(), "nothing left for the next drawing");
        } finally {
            rectangle.unload();
        }
    }
}
