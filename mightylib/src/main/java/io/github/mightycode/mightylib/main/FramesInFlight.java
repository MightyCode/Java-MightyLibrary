package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.Arrays;

import static org.lwjgl.opengl.GL32.GL_SYNC_FLUSH_COMMANDS_BIT;
import static org.lwjgl.opengl.GL32.GL_SYNC_GPU_COMMANDS_COMPLETE;
import static org.lwjgl.opengl.GL32.GL_TIMEOUT_EXPIRED;
import static org.lwjgl.opengl.GL32.GL_WAIT_FAILED;
import static org.lwjgl.opengl.GL32.glClientWaitSync;
import static org.lwjgl.opengl.GL32.glDeleteSync;
import static org.lwjgl.opengl.GL32.glFenceSync;

// The frames the GPU has not finished are bounded: a fence after the swap of each frame, and the fence of MAX_FRAMES
// frames ago waited for before the next one. Without it, a loop that does not wait for the screen (no vsync, the hidden
// windows of the test kit stepping back to back) queues frames in the driver faster than the GPU draws them, each one
// holding its buffers (the orphaned vertex buffers of the 2D batch): gigabytes on an integrated GPU, whose memory is the
// system RAM. With vsync the driver already waits in the swap, and the fence is signaled when it is waited for.
final class FramesInFlight {
    static final int MAX_FRAMES = 2;
    // One wait is cut in steps (the commands flushed by the first), until the GPU is done
    private static final long WAIT_NANOS = 100_000_000L;

    private final long[] fences = new long[MAX_FRAMES];
    private GLContext context;
    private int next;

    // After the buffers of a frame are swapped, with the main context of the engine current
    void frameSwapped(GLContext current) {
        if (current != context) {
            // A new main context (the window made again): the fences of the old one are deleted in it while it exists,
            // they went with its share group otherwise
            if (context != null && !context.isDestroyed()) {
                context.makeCurrent();
                deleteAll();
                current.makeCurrent();
            }
            Arrays.fill(fences, 0L);
            context = current;
            next = 0;
        }

        long oldest = fences[next];
        if (oldest != 0L) {
            waitFor(oldest);
            glDeleteSync(oldest);
        }
        fences[next] = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        if (Logger.isGLErrorCheck())
            Logger.CheckOpenGLError("Fence of a frame");
        next = (next + 1) % MAX_FRAMES;
    }

    private static void waitFor(long fence) {
        int status;
        do {
            status = glClientWaitSync(fence, GL_SYNC_FLUSH_COMMANDS_BIT, WAIT_NANOS);
        } while (status == GL_TIMEOUT_EXPIRED);

        if (status == GL_WAIT_FAILED)
            Logger.CheckOpenGLError("Wait for the fence of a frame");
    }

    // At the release of the engine, with its main context current
    void release() {
        deleteAll();
        context = null;
        next = 0;
    }

    // In the context of the fences (current)
    private void deleteAll() {
        for (int i = 0; i < fences.length; i++) {
            if (fences[i] != 0L)
                glDeleteSync(fences[i]);
            fences[i] = 0L;
        }
    }

    // Fences not deleted yet (frames the GPU may still be drawing)
    int pending() {
        int count = 0;
        for (long fence : fences) {
            if (fence != 0L)
                ++count;
        }
        return count;
    }
}
