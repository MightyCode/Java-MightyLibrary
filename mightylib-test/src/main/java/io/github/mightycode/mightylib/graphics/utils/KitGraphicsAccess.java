package io.github.mightycode.mightylib.graphics.utils;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.main.Window;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import org.apiguardian.api.API;
import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;

import static org.apiguardian.api.API.Status.INTERNAL;
import static org.lwjgl.opengl.GL30C.*;

/**
 * Bridge of the test kit to the package-private capture of the windows (Screenshot) and to the GL objects of an
 * offscreen drawing. Not for the games.
 */
@API(status = INTERNAL)
public final class KitGraphicsAccess {
    private KitGraphicsAccess() {}

    /** The final image of a window: RGBA, rows from the top. */
    public static final class WindowImage {
        private final int width;
        private final int height;
        private final byte[] rgba;

        private WindowImage(int width, int height, byte[] rgba) {
            this.width = width;
            this.height = height;
            this.rgba = rgba;
        }

        public int width() {
            return width;
        }

        public int height() {
            return height;
        }

        // Shared with the other requests of the same display: read only
        public byte[] rgba() {
            return rgba;
        }
    }

    // Main thread: completed by the next display of the window, before its buffers are swapped
    public static CompletableFuture<WindowImage> requestImage(Window window) {
        return MainAccess.window().screenshots(window).requestPixels()
                .thenApply(pixels -> new WindowImage(pixels.width(), pixels.height(), pixels.rgba()));
    }

    // Main thread: the requests of images of the window still waiting fail and are forgotten
    public static void cancelImageRequests(Window window) {
        MainAccess.window().screenshots(window).cancelPixels();
    }

    // Main thread: false when the driver does not read the back buffer of this window back (hidden window)
    public static boolean readsBackBuffer(Window window) {
        GLContext previous = GLContext.currentOrNull();
        window.bindWindow();
        try {
            return Screenshot.readsBackBuffer();
        } finally {
            if (previous != null && !previous.isDestroyed())
                previous.makeCurrent();
        }
    }

    /**
     * Main thread: the drawing done in a framebuffer of this size (sRGB color like the one of a view, so that a linear
     * draw is encoded as on the screen; depth and stencil), cleared to the
     * opaque color first, read back by glReadPixels (RGBA, rows from the bottom). The draws asked before go where
     * they were asked for; the bound framebuffer, the viewport and the clear color are given back, the objects
     * deleted, even if the drawing throws.
     */
    public static ByteBuffer drawOffscreen(int width, int height, float red, float green, float blue,
                                           Runnable drawing) {
        if (width <= 0 || height <= 0)
            throw new IllegalArgumentException("Drawing of size " + width + "x" + height);

        GLContext context = GLContext.current();
        GLContext.FlushCurrentDraws(GLContext.CAUSE_FRAMEBUFFER);
        int previousFramebuffer = glGetInteger(GL_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        glGetIntegerv(GL_VIEWPORT, viewport);
        float[] clearColor = new float[4];
        glGetFloatv(GL_COLOR_CLEAR_VALUE, clearColor);

        int texture = GenDeleteResources.GenTexture();
        int depth = GenDeleteResources.GenRenderBuffers();
        int framebuffer = GenDeleteResources.GenFramebuffers();
        try {
            GLContext.currentState().bindTexture(GL_TEXTURE_2D, texture);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_SRGB8_ALPHA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            glBindRenderbuffer(GL_RENDERBUFFER, depth);
            glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH24_STENCIL8, width, height);
            glBindRenderbuffer(GL_RENDERBUFFER, 0);

            glBindFramebuffer(GL_FRAMEBUFFER, framebuffer);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
            glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_STENCIL_ATTACHMENT, GL_RENDERBUFFER, depth);
            int status = glCheckFramebufferStatus(GL_FRAMEBUFFER);
            if (status != GL_FRAMEBUFFER_COMPLETE)
                throw new IllegalStateException("Framebuffer of the drawing not complete: 0x" + Integer.toHexString(status));

            GLContext.setViewport(0, 0, width, height);
            glClearColor(red, green, blue, 1f);
            GLContext.ClearColorAndDepth();
            drawing.run();
            GLContext.FlushCurrentDraws(GLContext.CAUSE_FRAMEBUFFER);

            ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
            glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
            return pixels;
        } finally {
            glBindFramebuffer(GL_FRAMEBUFFER, previousFramebuffer);
            GLContext.setViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            glClearColor(clearColor[0], clearColor[1], clearColor[2], clearColor[3]);
            context.deleteFramebuffer(framebuffer);
            context.deleteRenderbuffer(depth);
            GenDeleteResources.DeleteTexture(texture);
        }
    }
}
