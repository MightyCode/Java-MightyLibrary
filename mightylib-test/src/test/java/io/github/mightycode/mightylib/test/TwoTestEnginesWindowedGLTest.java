package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.scenes.Scene;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// Two test engines with windows on the thread of the test, the engine kept by the scene tests open meanwhile: each call
// draws in the context of its engine, the context of the resting engine is current between the calls, each capture
// shows the scene of its engine
@MightySceneTest(config = SceneRunnerTest.Config.class)
class TwoTestEnginesWindowedGLTest {
    private static final int KEPT = 0x336699;
    private static final int A = 0xCC3311;
    private static final int B = 0x22AA44;

    // Cleared to its color
    private static final class ColorScene extends Scene {
        private final int color;

        ColorScene(int color) {
            this.color = color;
        }

        @Override
        public void display() {
            setClearColor((color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF, 1f);
            clear();
        }
    }

    // The window of the OpenGL context current on the thread
    private static long currentWindow() {
        return GLContext.current().getWindowHandle();
    }

    private static long mainWindow(TestEngine engine) {
        return engine.engine().contexts().requireMainWindow().getWindow().getInfo().getWindowId();
    }

    private static void assertCaptured(int expected, SceneRunner runner, String engine) {
        int actual = runner.capture().rgb(1, 1);
        for (int shift = 0; shift <= 16; shift += 8) {
            if (Math.abs(((expected >> shift) & 0xFF) - ((actual >> shift) & 0xFF)) > 1)
                fail(engine + ": " + Integer.toHexString(actual) + " instead of " + Integer.toHexString(expected));
        }
    }

    @Test
    void eachCallDrawsInTheContextOfItsEngine(SceneRunner kept) {
        kept.start(() -> new ColorScene(KEPT)).untilLoaded();
        long keptWindow = mainWindow(kept.engine());

        try (TestEngine a = MightyTest.withWindow(new SceneRunnerTest.Config().get()).start();
             TestEngine b = MightyTest.withWindow(new SceneRunnerTest.Config().get()).start()) {
            // B rests: its engine and its context between the calls
            assertSame(b.engine(), Engine.current());
            assertEquals(mainWindow(b), currentWindow());

            a.scenes().start(() -> new ColorScene(A)).untilLoaded();
            assertSame(b.engine(), Engine.current());
            assertEquals(mainWindow(b), currentWindow(), "the context of the resting engine after a call of A");
            b.scenes().start(() -> new ColorScene(B)).untilLoaded();

            a.step();
            b.step();
            assertCaptured(A, a.scenes(), "A");
            assertCaptured(B, b.scenes(), "B");
            assertEquals(mainWindow(b), currentWindow());

            // Code of the test under A: its context
            assertEquals(mainWindow(a), (long) a.supply(TwoTestEnginesWindowedGLTest::currentWindow));
            assertEquals(mainWindow(b), currentWindow());

            // The kept engine, under A and B, still draws its own scene
            assertCaptured(KEPT, kept, "kept");
            assertEquals(mainWindow(b), currentWindow());
        }

        // Both closed: the kept engine rests again, its context current
        assertFalse(kept.engine().isClosed());
        assertSame(kept.engine().engine(), Engine.current());
        assertEquals(keptWindow, currentWindow());
        assertCaptured(KEPT, kept, "kept after the others");
    }
}
