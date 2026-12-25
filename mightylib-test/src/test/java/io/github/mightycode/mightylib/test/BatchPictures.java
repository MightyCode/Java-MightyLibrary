package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.renderer.RenderState;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.scenes.Scene;
import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;
import java.util.function.Consumer;
import java.util.function.IntBinaryOperator;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL30C.*;

// What the GL tests of the batch share: a texture of the test, the capture of a picture, the comparison of two
final class BatchPictures {
    private BatchPictures() {}

    // The same picture: no channel differs by more than 1 (the rounding of the vertices may differ between two ways)
    static final ImageTolerance SAME = ImageTolerance.STRICT.withChannelDifference(1);
    // A batched draw against the same draw alone: a few pixels of the edges may differ
    static final ImageTolerance BATCHED = SAME.withDifferentFraction(1 / 2000.0)
            .withReason("the vertices of a batched draw may be rounded otherwise than alone, at the edges");

    // N of the allocation tests of a GL draw (Allocations): a draw on the GL thread allocates now and then a few hundred
    // bytes to 2 KB that grow with nothing (seen with the interpreter alone too); with N = 200, the 600 bytes allowed
    // (1 byte by 3N operations) fell below that noise on the CI
    static final int DRAW_OPERATIONS = 1000;

    // A 2D texture of the test, different in every corner (a gradient and a grid): flips and rotations show
    static final class Pattern implements IRenderTextureBindable {
        static final int SIZE = 64;
        final int id;

        Pattern() {
            this((x, y) -> x * 4 << 24 | y * 4 << 16 | (x / 8 + y / 8) % 2 * 200 << 8 | 0xFF);
        }

        // The color of each texel (RGBA in an int)
        Pattern(IntBinaryOperator texels) {
            ByteBuffer pixels = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
            for (int y = 0; y < SIZE; ++y) {
                for (int x = 0; x < SIZE; ++x) {
                    int rgba = texels.applyAsInt(x, y);
                    pixels.put((byte) (rgba >>> 24)).put((byte) (rgba >> 16)).put((byte) (rgba >> 8)).put((byte) rgba);
                }
            }
            pixels.flip();

            id = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, id);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, SIZE, SIZE, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            RenderState.invalidateContextState();
        }

        @Override
        public void bindRenderTexture(int position) {
            GLContext.currentState().bindTexture(position, GL_TEXTURE_2D, id);
        }

        @Override public int getWidth() { return SIZE; }
        @Override public int getHeight() { return SIZE; }
        @Override public int getRenderTextureId() { return id; }

        void delete() {
            GLContext.current().group().forgetTexture(id);
            glDeleteTextures(id);
        }
    }

    // The draws in the scene of the runner, captured offscreen (SceneRunner.captureDrawing) and compared
    static final class Capture {
        private final SceneRunner runner;

        Capture(SceneRunner runner) {
            this.runner = runner;
        }

        CapturedDrawing draw(Runnable drawing) {
            return runner.captureDrawing(drawing);
        }

        // The bytes the action sent to buffers of the GPU (meshes and batch)
        long uploadedBy(Runnable action) {
            return runner.countersOf(action).getLong("bufferUploadBytesPerSecond");
        }

        // The picture drawn alone (mode OFF) is the picture of every batched mode
        void assertEveryModeDrawsTheSame(Runnable drawing) {
            Scene scene = runner.scene();
            Engine engine = Views.engine();
            engine.setBatch2DMode(EBatch2DMode.OFF);
            CapturedDrawing alone = draw(drawing);
            int drawn = alone.drawnPixels();
            assertTrue(drawn > 200, "Almost nothing drawn: " + drawn + " pixels");
            StringBuilder report = new StringBuilder("--Batch against alone (" + drawn + " pixels drawn)");
            for (EBatch2DMode mode : EBatch2DMode.values()) {
                if (mode == EBatch2DMode.OFF)
                    continue;

                engine.setBatch2DMode(mode);
                CapturedDrawing batched = draw(drawing);
                assertTrue(scene.batch2D().lastFrameDraws() > 0, mode + ": nothing batched");
                report.append(", ").append(mode).append(": ")
                        .append(assertSame(alone, batched, BATCHED, mode.toString()).describe());
            }
            System.out.println(report);
        }

        // Two pictures within the tolerance, their colors and their alpha; the comparison of the colors for a report
        ImageComparison assertSame(CapturedDrawing expected, CapturedDrawing actual, ImageTolerance tolerance,
                                   String what) {
            return actual.assertMatches(expected, tolerance, what);
        }
    }

    // Runs the test in the scene of the runner, the batch back to its default mode after it
    static void inScene(SceneRunner runner, Consumer<Scene> test) {
        runner.frames(1);
        Scene scene = runner.scene();
        Engine engine;
        try (Views.Scope ignored = Views.enter(scene)) {
            engine = Views.engine();
        }

        try {
            test.accept(scene);
        } finally {
            try (Views.Scope ignored = Views.enter(scene)) {
                engine.setBatch2DMode(EBatch2DMode.ORPHAN);
            }
        }
    }
}
