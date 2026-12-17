package io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.utils.Logger;

import java.nio.IntBuffer;

import static org.lwjgl.opengl.GL11C.glGetInteger;
import static org.lwjgl.opengl.GL15C.GL_STREAM_DRAW;
import static org.lwjgl.opengl.GL15C.glBindBuffer;
import static org.lwjgl.opengl.GL15C.glBufferData;
import static org.lwjgl.opengl.GL15C.glBufferSubData;
import static org.lwjgl.opengl.GL30C.GL_RGBA32UI;
import static org.lwjgl.opengl.GL31C.GL_MAX_TEXTURE_BUFFER_SIZE;
import static org.lwjgl.opengl.GL31C.GL_TEXTURE_BUFFER;
import static org.lwjgl.opengl.GL31C.glTexBuffer;

/*
 * The table of the draws of a flush (DrawBatch2D.beginShared) in one context: a buffer texture GL_RGBA32UI (4 ints
 * per texel, floats by their bits) on the unit DrawBatch2D.TABLE_UNIT, read by usamplerBuffer and texelFetch. Sent
 * at each flush that has a table, in every mode by orphaning (glBufferData without data, then glBufferSubData): GL 3.3
 * has no glTexBufferRange, a texture of a part of the ring buffer would need an offset in every shader. Main thread, its
 * context current.
 */
final class BatchTableBuffer {
    private static final long INITIAL_BYTES = 64 * 1024;

    private final int buffer;
    private final int texture;
    private final int maxTexels;
    private long capacity = INITIAL_BYTES;

    BatchTableBuffer() {
        buffer = GenDeleteResources.GenBuffers();
        glBindBuffer(GL_TEXTURE_BUFFER, buffer);
        glBufferData(GL_TEXTURE_BUFFER, capacity, GL_STREAM_DRAW);
        glBindBuffer(GL_TEXTURE_BUFFER, 0);
        texture = GenDeleteResources.GenTexture();
        GLContext.currentState().bindTexture(GL_TEXTURE_BUFFER, texture);
        glTexBuffer(GL_TEXTURE_BUFFER, GL_RGBA32UI, buffer);
        maxTexels = glGetInteger(GL_MAX_TEXTURE_BUFFER_SIZE);
        Logger.CheckOpenGLError("Create the table of the 2D batch");
    }

    // Texels a buffer texture of this GL holds (at least 65 536)
    int maxTexels() {
        return maxTexels;
    }

    // The values of the table (from position to limit, 4 per texel) sent, the texture bound on its unit
    void upload(IntBuffer values) {
        long bytes = (long) values.remaining() * Integer.BYTES;
        glBindBuffer(GL_TEXTURE_BUFFER, buffer);
        if (bytes > capacity)
            capacity = Math.max(bytes, capacity * 2);
        glBufferData(GL_TEXTURE_BUFFER, capacity, GL_STREAM_DRAW);
        glBufferSubData(GL_TEXTURE_BUFFER, 0, values);
        glBindBuffer(GL_TEXTURE_BUFFER, 0);
        bind();
        Engine.current().stats().countBufferUpload(bytes);
        if (Logger.isGLErrorCheck())
            Logger.CheckOpenGLError("Upload of the table of a 2D batch");
    }

    // The texture of the table on DrawBatch2D.TABLE_UNIT
    void bind() {
        GLContext.currentState().bindTexture(DrawBatch2D.TABLE_UNIT, GL_TEXTURE_BUFFER, texture);
    }

    long capacity() {
        return capacity;
    }

    // The texture and the buffer (shared objects), a context of the share group current
    void delete() {
        GenDeleteResources.DeleteTexture(texture);
        GenDeleteResources.DeleteBuffers(buffer);
    }
}
