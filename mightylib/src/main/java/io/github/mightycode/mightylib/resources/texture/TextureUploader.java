package io.github.mightycode.mightylib.resources.texture;

import io.github.mightycode.mightylib.graphics.GLResources;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.GLShareGroup;
import io.github.mightycode.mightylib.graphics.internal.GraphicsAccess;
import io.github.mightycode.mightylib.graphics.internal.IGLGroupState;
import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER;
import static org.lwjgl.opengl.GL30.GL_MAP_INVALIDATE_BUFFER_BIT;
import static org.lwjgl.opengl.GL30.GL_MAP_WRITE_BIT;
import static org.lwjgl.opengl.GL30.glMapBufferRange;

/**
 * Sends rows of pixels to the bound texture, directly or through pixel buffer objects (PBO), and measures the speed of
 * the strips of the big textures. One per engine (the share group of its windows): its mode, its pixel buffers and
 * its counters belong to that engine. Main thread only. The PBOs are created when needed and freed by releaseBuffers
 * once nothing is left to send, or with the windows of the engine.
 */
public final class TextureUploader {
    enum Variant {
        // glTexSubImage2D reads the memory of the program
        DIRECT,
        // glBufferData copies the pixels in the PBO, glTexSubImage2D reads the PBO
        PBO_DATA,
        // The PBO is mapped and filled by a copy, then glTexSubImage2D reads it
        PBO_MAPPED
    }

    // Variant used by ETextureUpload.PBO
    private static final Variant PBO_VARIANT = Variant.PBO_DATA;

    // Two buffers in turn: the driver may still read one while the next strip is written in the other
    private static final int PBO_COUNT = 2;

    private ETextureUpload mode = ETextureUpload.DIRECT;

    private final int[] pbos = new int[PBO_COUNT];
    private int pboCreated = 0;
    private int nextPbo = 0;

    // Strips sent since the mode was set, bytes, and time spent in the calls (not including the transfer still running)
    private long strips, bytes, nanos;

    // Measured upload speed of the strips, starts with a cautious guess
    private double bytesPerMillisecond = 1024 * 1024;

    TextureUploader() {}

    // Kept by the share group: the pixel buffers are deleted with it
    private static final class GroupState implements IGLGroupState {
        final TextureUploader uploader = new TextureUploader();

        @Override
        public void groupEnding() {
            uploader.releaseBuffers();
        }
    }

    // The uploader of a share group, created at its first use
    static TextureUploader ofGroup(GLShareGroup group) {
        return group.state(GroupState.class, GroupState::new).uploader;
    }

    // The uploader of the share group of the context current on this thread
    static TextureUploader current() {
        return ofGroup(GLContext.current().group());
    }

    // The same, null without a current context on this thread
    static TextureUploader currentOrNull() {
        GLContext context = GLContext.currentOrNull();
        return context == null ? null : ofGroup(context.group());
    }

    /**
     * The uploader of the engine of these GL resources (the share group of its windows), null while the engine has no
     * window. Main thread.
     */
    public static TextureUploader of(GLResources glResources) {
        GLShareGroup group = GraphicsAccess.glResources().shareGroup(glResources);
        return group == null ? null : ofGroup(group);
    }

    /** The way the big textures are sent from now on (null = DIRECT); the counters start again. */
    public void setMode(ETextureUpload newMode) {
        mode = newMode == null ? ETextureUpload.DIRECT : newMode;
        strips = bytes = nanos = 0;
    }

    public ETextureUpload getMode() {
        return mode;
    }

    /** The mode, the strips sent since it was set, their size, the time in the calls and the pixel buffers alive. */
    public JSONObject describe() {
        JSONObject json = new JSONObject();
        json.put("mode", mode.name());
        json.put("strips", strips);
        json.put("megabytes", Math.round(bytes / 1048576.0 * 10) / 10.0);
        json.put("millisecondsInCalls", Math.round(nanos / 1e6 * 10) / 10.0);
        json.put("pixelBuffers", pboCreated);
        return json;
    }

    // The bytes of a strip sent in so many milliseconds, by the speed measured
    double bytesPerMillisecond() {
        return bytesPerMillisecond;
    }

    // Smoothed, a single slow strip must not shrink the next ones too much
    void measured(long stripBytes, double stripMilliseconds) {
        bytesPerMillisecond = bytesPerMillisecond * 0.7 + (stripBytes / stripMilliseconds) * 0.3;
    }

    // Rows of the bound texture, from row y, width pixels wide, the pixels are the remaining bytes of the buffer
    void uploadRows(int target, int y, int width, int rows, ByteBuffer pixels) {
        long start = System.nanoTime();
        int size = pixels.remaining();

        upload(mode == ETextureUpload.PBO ? PBO_VARIANT : Variant.DIRECT, target, y, width, rows, pixels);

        nanos += System.nanoTime() - start;
        bytes += size;
        ++strips;
    }

    void upload(Variant variant, int target, int y, int width, int rows, ByteBuffer pixels) {
        if (variant == Variant.DIRECT) {
            glTexSubImage2D(target, 0, 0, y, width, rows, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
            Logger.CheckOpenGLError("Send texture rows");
            return;
        }

        createBuffers();
        int pbo = pbos[nextPbo];
        nextPbo = (nextPbo + 1) % PBO_COUNT;
        int size = pixels.remaining();

        glBindBuffer(GL_PIXEL_UNPACK_BUFFER, pbo);
        try {
            // Replaces the storage: the strip before is not waited for if the driver still reads it
            if (variant == Variant.PBO_MAPPED) {
                glBufferData(GL_PIXEL_UNPACK_BUFFER, size, GL_STREAM_DRAW);
                ByteBuffer mapped = glMapBufferRange(GL_PIXEL_UNPACK_BUFFER, 0, size,
                        GL_MAP_WRITE_BIT | GL_MAP_INVALIDATE_BUFFER_BIT);
                if (mapped == null) {
                    glBufferData(GL_PIXEL_UNPACK_BUFFER, pixels, GL_STREAM_DRAW);
                } else {
                    MemoryUtil.memCopy(MemoryUtil.memAddress(pixels), MemoryUtil.memAddress(mapped), size);
                    glUnmapBuffer(GL_PIXEL_UNPACK_BUFFER);
                }
            } else {
                glBufferData(GL_PIXEL_UNPACK_BUFFER, pixels, GL_STREAM_DRAW);
            }

            // With a buffer bound, the last argument is an offset in it
            glTexSubImage2D(target, 0, 0, y, width, rows, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
            Logger.CheckOpenGLError("Send texture rows through a PBO");
        } finally {
            // A bound buffer would change the meaning of every later texture call
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
        }
    }

    private void createBuffers() {
        while (pboCreated < PBO_COUNT)
            pbos[pboCreated++] = GenDeleteResources.GenPixelBuffer();
    }

    /** Nothing left to send: the pixel buffers are not kept (created again by the next strip). Main thread. */
    public void releaseBuffers() {
        while (pboCreated > 0)
            GenDeleteResources.DeletePixelBuffer(pbos[--pboCreated]);

        nextPbo = 0;
    }
}
