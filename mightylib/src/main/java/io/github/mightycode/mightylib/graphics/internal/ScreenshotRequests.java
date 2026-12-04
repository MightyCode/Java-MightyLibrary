package io.github.mightycode.mightylib.graphics.internal;

import io.github.mightycode.mightylib.main.Workers;
import org.lwjgl.BufferUtils;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.lwjgl.glfw.GLFW.glfwGetFramebufferSize;
import static org.lwjgl.opengl.GL11.*;

/**
 * The captures asked for one window (Screenshot), waiting for its next display: one per Window, cancelled with it.
 * Two steps: the pixels are read in memory on the main thread at the end of the display, before the buffers are
 * swapped, then each request gets them: a PNG file (encoded by the workers, a part of the image can be kept: region
 * in pixels of the window, origin at the top left as in the PNG), or the pixels themselves (test kit). Main thread.
 */
public final class ScreenshotRequests {
    /** The final image of a window: RGBA, rows from the top of the image. Read only. */
    public static final class Pixels {
        private final int width;
        private final int height;
        private final byte[] rgba;

        Pixels(int width, int height, byte[] rgba) {
            this.width = width;
            this.height = height;
            this.rgba = rgba;
        }

        public int width() { return width; }

        public int height() { return height; }

        // Shared with the other requests of the same display: read only
        public byte[] rgba() { return rgba; }
    }

    private static final class FileRequest {
        private final File file;
        // x, y, width, height, null for the whole image
        private final int[] region;
        // Size factor applied after the crop, 1 to keep the size
        private final float scale;
        private final CompletableFuture<File> result = new CompletableFuture<>();

        private FileRequest(File file, int[] region, float scale) {
            this.file = file;
            this.region = region;
            this.scale = scale;
        }
    }

    private final List<FileRequest> fileRequests = new ArrayList<>();
    private final List<CompletableFuture<Pixels>> pixelsRequests = new ArrayList<>();

    /**
     * A PNG of the next display of the window. region = {x, y, width, height} in pixels of the window (top left
     * origin), null for the whole image; it is clipped to the image, the future fails if nothing is left.
     * scale in ]0, 1] reduces the saved image (smooth), applied after the crop.
     */
    public CompletableFuture<File> requestFile(File file, int[] region, float scale) {
        if (scale <= 0f || scale > 1f)
            throw new IllegalArgumentException("Screenshot scale must be in ]0, 1] : " + scale);

        FileRequest request = new FileRequest(file, region == null ? null : region.clone(), scale);
        fileRequests.add(request);
        return request.result;
    }

    /** The final image of the window at the end of its next display, completed on the main thread by that display. */
    public CompletableFuture<Pixels> requestPixels() {
        CompletableFuture<Pixels> request = new CompletableFuture<>();
        pixelsRequests.add(request);
        return request;
    }

    /** The requests of pixels not completed yet fail (their caller gave up waiting); the files are kept. */
    public void cancelPixels() {
        IOException cancelled = new IOException("The request of the image of the window was cancelled");
        List<CompletableFuture<Pixels>> taken = new ArrayList<>(pixelsRequests);
        pixelsRequests.clear();
        for (CompletableFuture<Pixels> request : taken)
            request.completeExceptionally(cancelled);
    }

    /** The window is destroyed: what waited for its image fails instead of waiting forever. */
    public void cancelAll() {
        IOException closed = new IOException("The window was closed before the screenshot");
        List<FileRequest> files = new ArrayList<>(fileRequests);
        fileRequests.clear();
        for (FileRequest request : files)
            request.result.completeExceptionally(closed);
        List<CompletableFuture<Pixels>> pixels = new ArrayList<>(pixelsRequests);
        pixelsRequests.clear();
        for (CompletableFuture<Pixels> request : pixels)
            request.completeExceptionally(closed);
    }

    public boolean isRequested() {
        return !fileRequests.isEmpty() || !pixelsRequests.isEmpty();
    }

    /**
     * Main thread, the context of the window current, once the frame is drawn in the default framebuffer and before
     * the buffers are swapped: reads the image once if anything waits for it, and gives it to every request.
     */
    public void captureIfRequested(long windowHandle) {
        if (!isRequested())
            return;

        List<FileRequest> files = new ArrayList<>(fileRequests);
        fileRequests.clear();
        List<CompletableFuture<Pixels>> pixelsWaiting = new ArrayList<>(pixelsRequests);
        pixelsRequests.clear();

        Pixels pixels;
        try {
            pixels = readBackBuffer(windowHandle);
        } catch (IOException e) {
            for (FileRequest request : files)
                request.result.completeExceptionally(e);
            for (CompletableFuture<Pixels> request : pixelsWaiting)
                request.completeExceptionally(e);
            return;
        }

        for (CompletableFuture<Pixels> request : pixelsWaiting)
            request.complete(pixels);

        // Encoding a PNG is slow, it must not slow down the game
        if (!files.isEmpty())
            Workers.Execute(() -> writeFiles(pixels, files));
    }

    // The back buffer of the window (its context current), rows from the top
    private static Pixels readBackBuffer(long windowHandle) throws IOException {
        IntBuffer widthBuffer = BufferUtils.createIntBuffer(1);
        IntBuffer heightBuffer = BufferUtils.createIntBuffer(1);
        glfwGetFramebufferSize(windowHandle, widthBuffer, heightBuffer);
        int width = widthBuffer.get(0);
        int height = heightBuffer.get(0);

        // A minimized window has no image
        if (width <= 0 || height <= 0)
            throw new IOException("The window is minimized, it has no image");

        ByteBuffer read = BufferUtils.createByteBuffer(width * height * 4);
        glReadBuffer(GL_BACK);
        glPixelStorei(GL_PACK_ALIGNMENT, 1);
        glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, read);

        // OpenGL rows start from the bottom of the image
        byte[] rgba = new byte[width * height * 4];
        int row = width * 4;
        for (int y = 0; y < height; ++y) {
            read.position((height - 1 - y) * row);
            read.get(rgba, y * row, row);
        }

        return new Pixels(width, height, rgba);
    }

    // A worker: each file of the same image
    private static void writeFiles(Pixels pixels, List<FileRequest> files) {
        BufferedImage image = new BufferedImage(pixels.width, pixels.height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < pixels.height; ++y) {
            for (int x = 0; x < pixels.width; ++x) {
                int index = (x + y * pixels.width) * 4;
                int r = pixels.rgba[index] & 0xFF;
                int g = pixels.rgba[index + 1] & 0xFF;
                int b = pixels.rgba[index + 2] & 0xFF;

                image.setRGB(x, y, (r << 16) | (g << 8) | b);
            }
        }

        for (FileRequest request : files) {
            try {
                File parent = request.file.getAbsoluteFile().getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs())
                    throw new IOException("Can't create folder " + parent);

                ImageIO.write(scale(crop(image, request.region), request.scale), "png", request.file);
                request.result.complete(request.file);
            } catch (IOException | IllegalArgumentException e) {
                request.result.completeExceptionally(e);
            }
        }
    }

    private static BufferedImage scale(BufferedImage image, float scale) {
        if (scale >= 1f)
            return image;

        int width = Math.max(1, Math.round(image.getWidth() * scale));
        int height = Math.max(1, Math.round(image.getHeight() * scale));

        BufferedImage scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = scaled.createGraphics();
        graphics.drawImage(image.getScaledInstance(width, height, Image.SCALE_AREA_AVERAGING), 0, 0, null);
        graphics.dispose();

        return scaled;
    }

    private static BufferedImage crop(BufferedImage image, int[] region) {
        if (region == null)
            return image;

        int x = Math.max(0, region[0]);
        int y = Math.max(0, region[1]);
        int right = Math.min(image.getWidth(), region[0] + region[2]);
        int bottom = Math.min(image.getHeight(), region[1] + region[3]);

        if (right <= x || bottom <= y)
            throw new IllegalArgumentException("Screenshot region outside the image (" + image.getWidth() + "x"
                    + image.getHeight() + ")");

        return image.getSubimage(x, y, right - x, bottom - y);
    }
}
