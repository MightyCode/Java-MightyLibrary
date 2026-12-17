package io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormat;
import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.utils.Logger;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.opengl.GL15C.GL_ARRAY_BUFFER;
import static org.lwjgl.opengl.GL15C.GL_STREAM_DRAW;
import static org.lwjgl.opengl.GL15C.glBindBuffer;
import static org.lwjgl.opengl.GL15C.glBufferData;
import static org.lwjgl.opengl.GL15C.glBufferSubData;

/*
 * A range of the shared geometry drawn alone (SharedGeometry2D.drawAlone: the batch off, a depth test), in one context:
 * its instances in a buffer of its own, orphaned at each draw, its table by the table of the context, its vertex arrays
 * like those of the batch. The program of the caller is in use. Main thread, its context current.
 */
final class SharedAloneDrawer {
    private static final long INITIAL_BYTES = 4 * 1024;

    private final int instanceBuffer;
    private final FormatArrays arrays;
    private long capacity = INITIAL_BYTES;

    SharedAloneDrawer() {
        instanceBuffer = GenDeleteResources.GenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER, instanceBuffer);
        glBufferData(GL_ARRAY_BUFFER, capacity, GL_STREAM_DRAW);
        glBindBuffer(GL_ARRAY_BUFFER, 0);
        arrays = new FormatArrays(-1, -1, instanceBuffer);
        Logger.CheckOpenGLError("Create the buffer of the shared geometry drawn alone");
    }

    // count instances (from position to limit) of a range (its first vertex, its indices)
    void draw(SharedGeometryBuffers.Geometry geometry, int firstVertex, int firstIndex, int indexCount,
              ByteBuffer instances, int count) {
        long bytes = instances.remaining();
        glBindBuffer(GL_ARRAY_BUFFER, instanceBuffer);
        if (bytes > capacity)
            capacity = Math.max(bytes, capacity * 2);
        glBufferData(GL_ARRAY_BUFFER, capacity, GL_STREAM_DRAW);
        glBufferSubData(GL_ARRAY_BUFFER, 0, instances);
        glBindBuffer(GL_ARRAY_BUFFER, 0);
        Engine.current().stats().countBufferUpload(bytes);
        Engine.current().stats().countDrawCall();
        arrays.drawShared(geometry, firstVertex, firstIndex, indexCount, 0, count);
        arrays.unbind();
        if (Logger.isGLErrorCheck())
            Logger.CheckOpenGLError("Draw a range of the shared geometry alone");
    }

    // The vertex arrays of the formats of shared geometry among these made now: a draw later creates no GL object
    void prepare(List<BatchFormat> formats) {
        List<BatchFormat> shared = new ArrayList<>();
        for (BatchFormat format : formats) {
            if (format.hasSharedGeometry())
                shared.add(format);
        }
        arrays.prepare(shared);
    }

    // The vertex array of the format deleted (a format forgotten by the engine)
    void forget(BatchFormat format) {
        arrays.forget(format);
    }

    // The vertex arrays in their context when it is alive, the buffer now
    void delete(boolean contextAlive) {
        arrays.delete(contextAlive);
        GenDeleteResources.DeleteBuffers(instanceBuffer);
    }
}
