package io.github.mightycode.mightylib.graphics.utils;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.GLStateCache;
import io.github.mightycode.mightylib.main.Window;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import org.lwjgl.BufferUtils;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL30.GL_FRAMEBUFFER;
import static org.lwjgl.opengl.GL30.glBindFramebuffer;

/**
 * Capture of the rendered image of a window, at the end of its next display, before the buffers are swapped: a PNG
 * file written by the workers, the whole image or a part of it (region in pixels of the window, origin at the top
 * left as in the PNG). The requests belong to the window: they fail when it is destroyed before its next display.
 */
public final class Screenshot {
    private Screenshot() {}

    /** Main thread only: the whole image of the window. */
    public static CompletableFuture<File> request(File file, Window window) {
        return request(file, null, 1f, window);
    }

    /**
     * Main thread only. region = {x, y, width, height} in pixels of the window (top left origin), null for the
     * whole image; it is clipped to the image, the future fails if nothing is left.
     * scale in ]0, 1] reduces the saved image (smooth), applied after the crop.
     */
    public static CompletableFuture<File> request(File file, int[] region, float scale, Window window) {
        return MainAccess.window().screenshots(window).requestFile(file, region, scale);
    }

    /**
     * Main thread, the context of the window current: clears two pixels of its back buffer in known colors and reads
     * them back. False when the driver does not read the back buffer of this window (the pixels of a hidden window
     * may not belong to it). The back buffer is changed: the next display draws it again.
     */
    static boolean readsBackBuffer() {
        GLContext.FlushCurrentDraws(GLContext.CAUSE_FRAMEBUFFER);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        GLStateCache state = GLContext.currentState();
        state.capability(GLStateCache.FRAMEBUFFER_SRGB, false);

        int[][] colors = {{51, 102, 153}, {204, 153, 51}};
        for (int i = 0; i < colors.length; ++i) {
            state.scissor(i, 0, 1, 1);
            glClearColor(colors[i][0] / 255f, colors[i][1] / 255f, colors[i][2] / 255f, 1f);
            glClear(GL_COLOR_BUFFER_BIT);
        }
        state.disableScissor();

        ByteBuffer read = BufferUtils.createByteBuffer(2 * 4);
        glReadBuffer(GL_BACK);
        glPixelStorei(GL_PACK_ALIGNMENT, 1);
        glReadPixels(0, 0, 2, 1, GL_RGBA, GL_UNSIGNED_BYTE, read);

        for (int i = 0; i < colors.length; ++i) {
            for (int channel = 0; channel < 3; ++channel) {
                if (Math.abs((read.get(i * 4 + channel) & 0xFF) - colors[i][channel]) > 1)
                    return false;
            }
        }
        return true;
    }
}
